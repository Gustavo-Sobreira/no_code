package br.uerj.multiagentes.strategy;

import br.uerj.multiagentes.git.CommandResult;
import br.uerj.multiagentes.git.CommandRunner;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class GitHistoryReader {
    private static final String FIELD_SEPARATOR = "\u001f";
    private static final String EMPTY_TREE = "4b825dc642cb6eb9a060e54bf8d69288fbee4904";

    private final CommandRunner commandRunner;

    public GitHistoryReader(CommandRunner commandRunner) {
        this.commandRunner = commandRunner;
    }

    public List<String> tags(Path repositoryPath) throws IOException, InterruptedException {
        return lines(required(repositoryPath, "tag", "--list"));
    }

    public RevisionMetadata metadata(
            Path repositoryPath,
            String revision,
            String version,
            String normalizedVersion) throws IOException, InterruptedException {
        String format = String.join(FIELD_SEPARATOR,
                "%H", "%h", "%an", "%ae", "%aI", "%cI");
        String output = required(
                repositoryPath,
                "show", "-s", "--format=" + format, revision + "^{commit}");
        String[] fields = output.split(FIELD_SEPARATOR, -1);
        if (fields.length != 6) {
            throw new IOException("Unexpected Git metadata output for " + revision);
        }
        return new RevisionMetadata(
                version,
                normalizedVersion,
                fields[0],
                fields[1],
                fields[2],
                fields[3],
                fields[4],
                fields[5],
                branch(repositoryPath));
    }

    public List<String> changedFiles(
            Path repositoryPath,
            String fromRevision,
            String toRevision) throws IOException, InterruptedException {
        if (fromRevision == null || fromRevision.isBlank()) {
            return lines(required(
                    repositoryPath,
                    "diff", "--name-only", EMPTY_TREE, toRevision));
        }
        return lines(required(
                repositoryPath,
                "diff", "--name-only", fromRevision + ".." + toRevision));
    }

    public List<String> commitChangedFiles(Path repositoryPath, String commit)
            throws IOException, InterruptedException {
        return lines(required(
                repositoryPath,
                "diff-tree", "--root", "--no-commit-id", "--name-only", "-r", commit));
    }

    public List<String> commits(
            Path repositoryPath,
            String range) throws IOException, InterruptedException {
        String output = required(
                repositoryPath,
                "log", "--reverse", "--format=%H", "--date-order", range);
        return lines(output);
    }

    public boolean fileExists(Path repositoryPath, String revision, String file)
            throws IOException, InterruptedException {
        CommandResult result = run(repositoryPath, "cat-file", "-e", revision + ":" + file);
        return result.successful();
    }

    private String branch(Path repositoryPath) throws IOException, InterruptedException {
        CommandResult result = run(
                repositoryPath,
                "symbolic-ref", "--short", "refs/remotes/origin/HEAD");
        return result.successful() ? result.output().replaceFirst("^origin/", "") : "";
    }

    private String required(Path repositoryPath, String... arguments)
            throws IOException, InterruptedException {
        CommandResult result = run(repositoryPath, arguments);
        if (!result.successful()) {
            throw new IOException("Git command failed: " + result.output());
        }
        return result.output();
    }

    private CommandResult run(Path repositoryPath, String... arguments)
            throws IOException, InterruptedException {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.add("-C");
        command.add(repositoryPath.toString());
        command.addAll(Arrays.asList(arguments));
        return commandRunner.run(command);
    }

    private List<String> lines(String output) {
        if (output == null || output.isBlank()) {
            return List.of();
        }
        return output.lines().map(String::trim).filter(line -> !line.isBlank()).toList();
    }
}
