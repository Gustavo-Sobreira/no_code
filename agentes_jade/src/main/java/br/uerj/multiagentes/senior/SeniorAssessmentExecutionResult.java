package br.uerj.multiagentes.senior;

import br.uerj.multiagentes.contracts.message.SeniorAnalysisResult;

public record SeniorAssessmentExecutionResult(
        boolean ok,
        SeniorAnalysisResult result,
        String reason) {
}
