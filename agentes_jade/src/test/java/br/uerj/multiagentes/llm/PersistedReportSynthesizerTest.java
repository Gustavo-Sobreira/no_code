package br.uerj.multiagentes.llm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;

class PersistedReportSynthesizerTest {
    private final PersistedReportSynthesizer synthesizer = new PersistedReportSynthesizer();

    @Test
    void combinesBothAssessmentsUsingOnlyCitedEvidence() {
        Document sharedEvidence = new Document()
                .append("collection", "comparison_results")
                .append("field", "metrics.coverage.delta")
                .append("value", -5);
        Document risk = assessment(
                "risk-id",
                "risk",
                finding(
                        "Reliability risk increased",
                        "high",
                        "Persisted bugs increased.",
                        new Document()
                                .append("collection", "comparison_results")
                                .append("field", "metrics.bugs.delta")
                                .append("value", 3)));
        Document code = assessment(
                "code-id",
                "code",
                finding(
                        "Test coverage decreased",
                        "medium",
                        "Persisted coverage decreased.",
                        sharedEvidence));

        SynthesizedReport report = synthesizer.synthesize(
                List.of(risk, code),
                List.of(new Document("tests", new Document("executed", false))),
                List.of(new Document("overall_classification", "MIXED")));

        assertEquals(List.of("risk-id", "code-id"), report.inputAssessments());
        assertEquals(2, report.evidenceSummary().size());
        assertTrue(report.report().contains("Reliability risk increased"));
        assertTrue(report.report().contains("Test coverage decreased"));
        assertTrue(report.limitations().contains(
                "Only modified files were analyzed in temporary repositories."));
        assertTrue(report.unsupportedClaims().isEmpty());
    }

    @Test
    void rejectsSynthesisWithoutBothSeniorAssessments() {
        Document risk = assessment(
                "risk-id",
                "risk",
                finding(
                        "Risk",
                        "medium",
                        "Supported.",
                        new Document()
                                .append("collection", "comparison_results")
                                .append("field", "metrics.bugs.delta")
                                .append("value", 1)));

        assertThrows(
                IllegalArgumentException.class,
                () -> synthesizer.synthesize(List.of(risk), List.of(), List.of()));
    }

    private Document assessment(
            String assessmentId,
            String type,
            Document finding) {
        return new Document()
                .append("assessment_id", assessmentId)
                .append("assessment_type", type)
                .append("findings", List.of(finding));
    }

    private Document finding(
            String title,
            String severity,
            String interpretation,
            Document evidence) {
        return new Document()
                .append("title", title)
                .append("severity", severity)
                .append("interpretation", interpretation)
                .append("evidence", List.of(evidence));
    }
}
