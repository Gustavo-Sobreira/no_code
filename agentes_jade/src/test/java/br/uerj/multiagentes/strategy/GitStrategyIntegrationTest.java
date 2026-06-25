package br.uerj.multiagentes.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.uerj.multiagentes.contracts.enums.AnalysisGranularity;
import br.uerj.multiagentes.contracts.enums.VersioningStrategy;
import br.uerj.multiagentes.contracts.message.StartGitStrategyCommand;
import br.uerj.multiagentes.git.ProcessCommandRunner;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GitStrategyIntegrationTest {
    @TempDir
    Path tempDirectory;

    @Test
    void selectsTagsAndMaterializesOnlyVersionDiffFiles() throws Exception {
        Path repository = createRepository();
        writeCommit(repository, "stable.txt", "stable", "initial");
        git(repository, "tag", "v1.0.0");
        writeCommit(repository, "feature.txt", "feature", "feature");
        git(repository, "tag", "v2.0.0");

        GitHistoryReader reader = new GitHistoryReader(new ProcessCommandRunner());
        GitStrategySelectionService selector =
                new GitStrategySelectionService(reader, new VersionSelectionService());
        StrategySelection selection = selector.select(command(
                repository, VersioningStrategy.MAJOR, 2, AnalysisGranularity.VERSION, 30));

        assertEquals(2, selection.revisions().size());
        assertEquals(List.of("stable.txt"), selection.revisions().get(0).changedFiles());
        assertEquals(List.of("feature.txt"), selection.revisions().get(1).changedFiles());

        TemporaryRepositoryMaterializer materializer =
                new TemporaryRepositoryMaterializer(tempDirectory.resolve("repos_temp"), reader);
        var materialized = materializer.materialize(
                "run-1",
                "https://github.com/owner/project.git",
                repository,
                selection.revisions().get(1),
                1);

        Path temporaryRepository = Path.of(materialized.contract().temporaryRepositoryPath());
        assertTrue(Files.exists(temporaryRepository.resolve("feature.txt")));
        assertTrue(Files.exists(temporaryRepository.resolve("repo_metadata.json")));
        assertFalse(Files.exists(temporaryRepository.resolve("stable.txt")));
        assertTrue(temporaryRepository.getFileName().toString()
                .matches("\\d{14}_[0-9a-f]{7,}_[A-Za-z0-9._-]+"));
    }

    @Test
    void limitsCommitGranularityToThirtyCommitsInLatestMinor() throws Exception {
        Path repository = createRepository();
        writeCommit(repository, "base.txt", "base", "base");
        git(repository, "tag", "v1.0.0");
        for (int index = 1; index <= 35; index++) {
            writeCommit(repository, "changes/change-" + index + ".txt", "change-" + index, "change " + index);
        }
        git(repository, "tag", "v1.1.0");

        GitHistoryReader reader = new GitHistoryReader(new ProcessCommandRunner());
        GitStrategySelectionService selector =
                new GitStrategySelectionService(reader, new VersionSelectionService());
        StrategySelection selection = selector.select(command(
                repository, VersioningStrategy.MINOR, 1, AnalysisGranularity.COMMIT, 30));

        assertTrue(selection.truncated());
        assertEquals(30, selection.revisions().size());
        List<String> dates = selection.revisions().stream()
                .map(revision -> revision.metadata().committerDate())
                .toList();
        assertEquals(dates.stream().sorted().toList(), dates);
    }

    private StartGitStrategyCommand command(
            Path repository,
            VersioningStrategy strategy,
            int count,
            AnalysisGranularity granularity,
            int maxCommits) {
        return new StartGitStrategyCommand(
                "run-1",
                "https://github.com/owner/project.git",
                repository.toString(),
                strategy,
                count,
                granularity,
                maxCommits);
    }

    private Path createRepository() throws Exception {
        Path repository = tempDirectory.resolve("repository-" + System.nanoTime());
        Files.createDirectories(repository);
        git(repository, "init");
        git(repository, "config", "user.name", "Codex Test");
        git(repository, "config", "user.email", "codex@example.com");
        return repository;
    }

    private void writeCommit(
            Path repository,
            String relativePath,
            String content,
            String message) throws Exception {
        Path file = repository.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        git(repository, "add", relativePath);
        git(repository, "commit", "-m", message);
    }

    private void git(Path repository, String... arguments) throws Exception {
        java.util.ArrayList<String> command = new java.util.ArrayList<>();
        command.add("git");
        command.add("-C");
        command.add(repository.toString());
        command.addAll(List.of(arguments));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes());
        if (process.waitFor() != 0) {
            throw new IOException(output);
        }
    }
}
