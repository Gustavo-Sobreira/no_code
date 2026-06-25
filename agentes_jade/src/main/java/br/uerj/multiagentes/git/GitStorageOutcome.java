package br.uerj.multiagentes.git;

public record GitStorageOutcome(
        String repositoryPath,
        String storageAction,
        String defaultBranch,
        String headCommitSha) {
}
