package br.uerj.multiagentes.agentes;

import br.uerj.multiagentes.contracts.enums.MessageOntology;
import br.uerj.multiagentes.senior.CodeAssessmentEngine;
import br.uerj.multiagentes.senior.SeniorAssessmentEngine;

public final class SeniorCodeAgent extends AbstractSeniorAgent {
    @Override
    protected String serviceName() {
        return "senior_code_agent";
    }

    @Override
    protected String assessmentType() {
        return "code";
    }

    @Override
    protected String startOntology() {
        return MessageOntology.START_SENIOR_CODE_ANALYSIS.name();
    }

    @Override
    protected String doneOntology() {
        return MessageOntology.SENIOR_CODE_DONE.name();
    }

    @Override
    protected String failedOntology() {
        return MessageOntology.SENIOR_CODE_FAILED.name();
    }

    @Override
    protected SeniorAssessmentEngine assessmentEngine() {
        return new CodeAssessmentEngine();
    }
}
