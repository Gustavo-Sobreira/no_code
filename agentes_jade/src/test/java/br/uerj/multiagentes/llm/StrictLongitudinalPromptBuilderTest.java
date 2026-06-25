package br.uerj.multiagentes.llm;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;

class StrictLongitudinalPromptBuilderTest {
    @Test
    void embedsStrictRulesAndPersistedJson() {
        Document input = new Document()
                .append("selected_metrics", List.of("bugs"))
                .append("comparison_results", List.of(
                        new Document("from_version", "4.4.14")
                                .append("to_version", "5.4.112")));

        String prompt = new StrictLongitudinalPromptBuilder().build(input);

        assertTrue(prompt.contains("Use ONLY the provided JSON data"));
        assertTrue(prompt.contains("ERROR: INSUFFICIENT DATA"));
        assertTrue(prompt.contains("4.4.14"));
        assertTrue(prompt.contains("5.4.112"));
    }
}
