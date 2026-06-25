package br.uerj.multiagentes.strategy;

import br.uerj.multiagentes.contracts.message.TemporaryRepository;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bson.Document;

public final class TemporaryRepositoryMaterializer {
    private static final DateTimeFormatter DIRECTORY_TIME =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final Path temporaryRoot;
    private final GitHistoryReader historyReader;

    public TemporaryRepositoryMaterializer(Path temporaryRoot, GitHistoryReader historyReader) {
        this.temporaryRoot = temporaryRoot.toAbsolutePath().normalize();
        this.historyReader = historyReader;
    }

    public MaterializedRepository materialize(
            String runId,
            String repositoryUrl,
            Path baseRepositoryPath,
            SelectedRevision revision,
            int versionOrder) throws IOException, InterruptedException {
        RevisionMetadata metadata = revision.metadata();
        String directoryName = directoryName(metadata);
        Path destination = temporaryRoot.resolve(directoryName).normalize();
        if (!destination.startsWith(temporaryRoot)) {
            throw new IOException("Temporary repository path escapes configured root");
        }
        if (Files.exists(destination)) {
            throw new IOException("Temporary repository already exists: " + destination);
        }
        Files.createDirectories(destination);

        List<String> existingFiles = new ArrayList<>();
        for (String file : revision.changedFiles()) {
            if (safeRelativePath(file) != null
                    && historyReader.fileExists(baseRepositoryPath, metadata.commitSha(), file)) {
                existingFiles.add(file);
            }
        }
        if (!existingFiles.isEmpty()) {
            extractArchive(baseRepositoryPath, destination, metadata.commitSha(), existingFiles);
        }

        Path metadataFile = destination.resolve("repo_metadata.json");
        Document metadataDocument = new Document()
                .append("run_id", runId)
                .append("repository_url", repositoryUrl)
                .append("version", metadata.version())
                .append("commit_sha", metadata.commitSha())
                .append("short_sha", metadata.shortSha())
                .append("author_name", metadata.authorName())
                .append("author_email", metadata.authorEmail())
                .append("author_date", metadata.authorDate())
                .append("committer_date", metadata.committerDate())
                .append("version_order", versionOrder)
                .append("branch", metadata.branch())
                .append("changed_files", revision.changedFiles());
        Files.writeString(
                metadataFile,
                new GsonBuilder().setPrettyPrinting().create().toJson(metadataDocument),
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE_NEW);

        String temporaryRepositoryId = UUID.randomUUID().toString();
        TemporaryRepository contract = new TemporaryRepository(
                temporaryRepositoryId,
                destination.toString(),
                metadata.version(),
                metadata.commitSha(),
                metadata.shortSha(),
                metadata.authorDate(),
                metadata.committerDate(),
                versionOrder,
                revision.changedFiles());
        return new MaterializedRepository(contract, metadataFile.toString());
    }

    private void extractArchive(
            Path repositoryPath,
            Path destination,
            String revision,
            List<String> files) throws IOException, InterruptedException {
        List<String> archiveCommand = new ArrayList<>(List.of(
                "git", "-C", repositoryPath.toString(), "archive", "--format=tar", revision, "--"));
        archiveCommand.addAll(files);
        List<String> extractCommand = List.of("tar", "-x", "-C", destination.toString());
        List<Process> processes = ProcessBuilder.startPipeline(List.of(
                new ProcessBuilder(archiveCommand).redirectError(ProcessBuilder.Redirect.PIPE),
                new ProcessBuilder(extractCommand).redirectError(ProcessBuilder.Redirect.PIPE)));
        for (Process process : processes) {
            int exitCode = process.waitFor();
            if (exitCode != 0) {
                String error = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
                throw new IOException("Could not materialize temporary repository: " + error.trim());
            }
        }
    }

    private String directoryName(RevisionMetadata metadata) {
        String timestamp = OffsetDateTime.parse(metadata.committerDate())
                .withOffsetSameInstant(ZoneOffset.UTC)
                .format(DIRECTORY_TIME);
        String version = metadata.version().replaceAll("[^A-Za-z0-9._-]", "_");
        return timestamp + "_" + metadata.shortSha() + "_" + version;
    }

    private Path safeRelativePath(String file) {
        Path path = Path.of(file).normalize();
        return path.isAbsolute() || path.startsWith("..") ? null : path;
    }

    public record MaterializedRepository(
            TemporaryRepository contract,
            String metadataFile) {
    }
}
