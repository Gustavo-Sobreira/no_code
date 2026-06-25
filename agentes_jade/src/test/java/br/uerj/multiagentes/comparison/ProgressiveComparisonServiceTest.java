package br.uerj.multiagentes.comparison;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.uerj.multiagentes.contracts.enums.MetricDirection;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.junit.jupiter.api.Test;

class ProgressiveComparisonServiceTest {
    private final ProgressiveComparisonService service = new ProgressiveComparisonService();

    @Test
    void ordersOldestToNewestAndComparesProgressively() {
        Document newest = result(
                "repo-3", "v6.1.1", "sha-3", "2024-01-01T00:00:00Z", 2,
                7, 80, 12, 1);
        Document oldest = result(
                "repo-1", "v4.4.14", "sha-1", "2026-03-01T00:00:00Z", 0,
                10, 60, 8, 2);
        Document middle = result(
                "repo-2", "v5.4.112", "sha-2", "2025-02-01T00:00:00Z", 1,
                8, 70, 10, 1);

        List<ProgressiveComparison> comparisons = service.compare(
                List.of(newest, oldest, middle),
                directions());

        assertEquals(2, comparisons.size());
        assertEquals("v4.4.14", comparisons.get(0).from().getString("version"));
        assertEquals("v5.4.112", comparisons.get(0).to().getString("version"));
        assertEquals("v6.1.1", comparisons.get(1).to().getString("version"));
    }

    @Test
    void appliesLowerAndHigherDirectionPolicies() {
        List<ProgressiveComparison> comparisons = service.compare(
                List.of(
                        result("one", "v1", "sha-1", "2026-01-01T00:00:00Z", 0, 10, 80, 5, 2),
                        result("two", "v2", "sha-2", "2026-02-01T00:00:00Z", 1, 8, 70, 6, 2)),
                directions());

        ProgressiveComparison comparison = comparisons.get(0);
        assertEquals("A_MELHOROU", comparison.metrics().get("bugs").classification());
        assertEquals("B_PIOROU", comparison.metrics().get("coverage").classification());
        assertEquals("A_MELHOROU", comparison.metrics().get("tests.successes").classification());
        assertEquals("NEUTRAL", comparison.metrics().get("tests.errors").classification());
        assertEquals("MIXED", comparison.overallClassification());
        assertEquals(-2L, comparison.metrics().get("bugs").delta());
    }

    private Map<String, MetricDirection> directions() {
        return Map.of(
                "bugs", MetricDirection.LOWER_IS_BETTER,
                "coverage", MetricDirection.HIGHER_IS_BETTER,
                "tests.successes", MetricDirection.HIGHER_IS_BETTER,
                "tests.errors", MetricDirection.LOWER_IS_BETTER);
    }

    private Document result(
            String repositoryId,
            String version,
            String commitSha,
            String committerDate,
            int versionOrder,
            int bugs,
            int coverage,
            int successes,
            int errors) {
        return new Document("temporary_repository_id", repositoryId)
                .append("version", version)
                .append("commit_sha", commitSha)
                .append("committer_date", committerDate)
                .append("version_order", versionOrder)
                .append("sonarqube", new Document()
                        .append("bugs", bugs)
                        .append("coverage", coverage))
                .append("tests", new Document()
                        .append("successes", successes)
                        .append("errors", errors));
    }
}
