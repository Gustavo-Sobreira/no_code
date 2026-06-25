package br.uerj.multiagentes.senior;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;

class RiskAssessmentEngineTest {
    private final RiskAssessmentEngine engine = new RiskAssessmentEngine();

    @Test
    void createsOnlyEvidenceBackedRiskFindings() {
        Document comparison = new Document("metrics", new Document()
                .append("vulnerabilities", metric(3, "B_PIOROU"))
                .append("bugs", metric(-2, "A_MELHOROU"))
                .append("tests", new Document(
                        "errors", metric(1, "B_PIOROU"))));

        List<AssessmentFinding> findings =
                engine.assess(List.of(), List.of(comparison), List.of());

        assertEquals(2, findings.size());
        assertEquals("Vulnerability count increased", findings.get(0).title());
        assertTrue(findings.stream().allMatch(finding -> !finding.evidence().isEmpty()));
        assertTrue(findings.stream()
                .flatMap(finding -> finding.evidence().stream())
                .allMatch(evidence -> "comparison_results".equals(evidence.collection())));
    }

    @Test
    void doesNotCreateFindingForImprovedOrAbsentMetrics() {
        Document comparison = new Document("metrics", new Document()
                .append("vulnerabilities", metric(-1, "A_MELHOROU")));

        assertTrue(engine.assess(List.of(), List.of(comparison), List.of()).isEmpty());
    }

    private Document metric(Number delta, String classification) {
        return new Document("delta", delta)
                .append("classification", classification);
    }
}
