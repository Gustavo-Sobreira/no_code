package br.uerj.multiagentes.git;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class GitRepositoryStorageService {
    private final GitRepositoryPathResolver pathResolver;
    private final CommandRunner commandRunner;

    public GitRepositoryStorageService(
            GitRepositoryPathResolver pathResolver,
            CommandRunner commandRunner) {
        this.pathResolver = pathResolver;
        this.commandRunner = commandRunner;
    }

    public GitStorageOutcome store(String repositoryUrl) throws IOException, InterruptedException {
        Path repositoryPath = pathResolver.resolve(repositoryUrl);
        Files.createDirectories(repositoryPath.getParent());

        String storageAction;
        CommandResult storageResult;
        if (Files.isDirectory(repositoryPath.resolve(".git"))) {
            storageAction = "fetch";
            storageResult = commandRunner.run(List.of(
                    "git", "-C", repositoryPath.toString(),
                    "fetch", "--all", "--tags", "--prune"));
        } else {
            if (Files.exists(repositoryPath)) {
                throw new IOException("repository path exists but is not a Git repository: " + repositoryPath);
            }
            storageAction = "clone";
            storageResult = commandRunner.run(List.of(
                    "git", "clone", repositoryUrl, repositoryPath.toString()));
        }

        if (!storageResult.successful()) {
            throw new IOException("git " + storageAction + " failed: " + storageResult.output());
        }

        String headCommitSha = requiredOutput(repositoryPath, "rev-parse", "HEAD");
        String defaultBranch = defaultBranch(repositoryPath);
        return new GitStorageOutcome(
                repositoryPath.toString(),
                storageAction,
                defaultBranch,
                headCommitSha);
    }

    private String defaultBranch(Path repositoryPath) throws IOException, InterruptedException {
        CommandResult symbolicHead = commandRunner.run(List.of(
                "git", "-C", repositoryPath.toString(),
                "symbolic-ref", "--short", "refs/remotes/origin/HEAD"));
        if (symbolicHead.successful() && !symbolicHead.output().isBlank()) {
            return symbolicHead.output().replaceFirst("^origin/", "");
        }

        CommandResult localBranch = commandRunner.run(List.of(
                "git", "-C", repositoryPath.toString(),
                "branch", "--show-current"));
        return localBranch.successful() ? localBranch.output() : "";
    }

    private String requiredOutput(Path repositoryPath, String... arguments)
            throws IOException, InterruptedException {
        List<String> command = new java.util.ArrayList<>();
        command.add("git");
        command.add("-C");
        command.add(repositoryPath.toString());
        command.addAll(List.of(arguments));
        CommandResult result = commandRunner.run(command);
        if (!result.successful() || result.output().isBlank()) {
            throw new IOException("Git metadata command failed: " + String.join(" ", command));
        }
        return result.output();
    }
}
