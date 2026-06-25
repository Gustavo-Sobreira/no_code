package br.uerj.multiagentes.llm;

import br.uerj.multiagentes.contracts.message.LlmSynthesisResult;

public record LlmExecutionResult(
        boolean ok,
        LlmSynthesisResult result,
        String reason) {
}
