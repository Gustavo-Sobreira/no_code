package br.uerj.multiagentes.senior;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;

class CodeAssessmentEngineTest {
    private final CodeAssessmentEngine engine = new CodeAssessmentEngine();

    @Test
    void citesComparisonAndTemporaryRepositoryEvidence() {
        Document comparison = new Document("metrics", new Document()
                .append("complexity", metric(8, "B_PIOROU"))
                .append("coverage", metric(-5, "B_PIOROU")));
        Document repository = new Document(
                "changed_files",
                Collections.nCopies(25, "src/File.java"));

        List<AssessmentFinding> findings =
                engine.assess(List.of(), List.of(comparison), List.of(repository));

        assertEquals(3, findings.size());
        assertTrue(findings.stream().allMatch(finding -> !finding.evidence().isEmpty()));
        assertTrue(findings.stream()
                .flatMap(finding -> finding.evidence().stream())
                .anyMatch(evidence -> "temporary_repositories".equals(evidence.collection())
                        && Integer.valueOf(25).equals(evidence.value())));
    }

    private Document metric(Number delta, String classification) {
        return new Document("delta", delta)
                .append("classification", classification);
    }
}
