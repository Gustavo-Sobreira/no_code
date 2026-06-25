package br.uerj.multiagentes.agentes;

import br.uerj.multiagentes.contracts.enums.MessageOntology;
import br.uerj.multiagentes.senior.RiskAssessmentEngine;
import br.uerj.multiagentes.senior.SeniorAssessmentEngine;

public final class SeniorRiskAgent extends AbstractSeniorAgent {
    @Override
    protected String serviceName() {
        return "senior_risk_agent";
    }

    @Override
    protected String assessmentType() {
        return "risk";
    }

    @Override
    protected String startOntology() {
        return MessageOntology.START_SENIOR_RISK_ANALYSIS.name();
    }

    @Override
    protected String doneOntology() {
        return MessageOntology.SENIOR_RISK_DONE.name();
    }

    @Override
    protected String failedOntology() {
        return MessageOntology.SENIOR_RISK_FAILED.name();
    }

    @Override
    protected SeniorAssessmentEngine assessmentEngine() {
        return new RiskAssessmentEngine();
    }
}
