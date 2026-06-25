package br.uerj.multiagentes.llm;

import org.bson.Document;

public final class DeterministicLongitudinalReportGenerator implements LongitudinalReportGenerator {
    private final PersistedReportSynthesizer synthesizer;

    public DeterministicLongitudinalReportGenerator(PersistedReportSynthesizer synthesizer) {
        this.synthesizer = synthesizer;
    }

    @Override
    public String generate(String prompt, Document input) {
        return synthesizer.strictReport(input);
    }
}
