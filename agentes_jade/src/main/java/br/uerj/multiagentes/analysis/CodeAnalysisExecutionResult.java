package br.uerj.multiagentes.analysis;

import br.uerj.multiagentes.contracts.message.CodeAnalysisResult;

public record CodeAnalysisExecutionResult(
        boolean ok,
        CodeAnalysisResult result,
        String reason) {
}
