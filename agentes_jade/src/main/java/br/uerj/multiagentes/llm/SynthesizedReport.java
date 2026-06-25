package br.uerj.multiagentes.llm;

import java.util.List;
import org.bson.Document;

public record SynthesizedReport(
        List<String> inputAssessments,
        String report,
        List<Document> evidenceSummary,
        List<String> limitations,
        List<String> unsupportedClaims) {
}
