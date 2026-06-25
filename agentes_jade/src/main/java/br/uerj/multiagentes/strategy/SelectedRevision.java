package br.uerj.multiagentes.strategy;

import java.util.List;

public record SelectedRevision(
        RevisionMetadata metadata,
        List<String> changedFiles) {
}
