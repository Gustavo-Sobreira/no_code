package br.uerj.multiagentes.llm;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;

class StrictReportValidatorTest {
    private static final String SECTIONS = """
            Evolution Summary
            Version Interval Analysis
            Metric Evolution By Version
            Key Findings
            Senior Risk Analysis
            Senior Code Analysis
            Risks and Hypotheses
            Evidence Limitations
            Prioritized Practical Recommendations
            Final Technical Conclusion
            """;

    @Test
    void rejectsNumbersThatAreNotPresentInInputJson() {
        Document input = new Document("selected_metrics", List.of("bugs"))
                .append("value", 2);

        assertEquals(
                "ERROR: INSUFFICIENT DATA",
                new StrictReportValidator().validate(SECTIONS + "\n99", input));
    }

    @Test
    void acceptsStrictOutputGroundedInInputJson() {
        Document input = new Document("selected_metrics", List.of("bugs"))
                .append("value", 2);

        assertEquals(
                SECTIONS + "\n2",
                new StrictReportValidator().validate(SECTIONS + "\n2", input));
    }
}
