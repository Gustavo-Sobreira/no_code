package br.uerj.multiagentes.coordinator;

import br.uerj.multiagentes.contracts.message.SeniorAnalysisRequest;

public record SeniorAnalysisDispatch(
        SeniorAnalysisRequest riskRequest,
        SeniorAnalysisRequest codeRequest) {
}
