package br.uerj.multiagentes.strategy;

public record RevisionMetadata(
        String version,
        String normalizedVersion,
        String commitSha,
        String shortSha,
        String authorName,
        String authorEmail,
        String authorDate,
        String committerDate,
        String branch) {
}
