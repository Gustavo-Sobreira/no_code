package br.uerj.multiagentes.strategy;

import java.util.List;

public record StrategySelection(
        List<SelectedRevision> revisions,
        boolean truncated) {
}
