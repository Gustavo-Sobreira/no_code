package br.uerj.multiagentes.strategy;

import br.uerj.multiagentes.contracts.message.GitStrategyResult;

public record GitStrategyExecutionResult(
        boolean ok,
        GitStrategyResult result,
        String reason) {
}
