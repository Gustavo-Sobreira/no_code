package br.uerj.multiagentes.comparison;

import br.uerj.multiagentes.contracts.message.ComparisonResult;

public record ComparisonExecutionResult(
        boolean ok,
        ComparisonResult result,
        String reason) {
}
