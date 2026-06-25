package br.uerj.multiagentes.senior;

import java.util.List;
import org.bson.Document;

public final class RiskAssessmentEngine extends PersistedMetricAssessmentSupport
        implements SeniorAssessmentEngine {
    private static final List<MetricRule> RULES = List.of(
            new MetricRule(
                    "vulnerabilities",
                    "Vulnerability count increased",
                    "Persisted comparison data shows more vulnerabilities in a newer analyzed revision.",
                    "high"),
            new MetricRule(
                    "security_hotspots",
                    "Security hotspot count increased",
                    "Persisted comparison data shows more security hotspots requiring review.",
                    "high"),
            new MetricRule(
                    "bugs",
                    "Reliability risk increased",
                    "Persisted comparison data shows more bugs in a newer analyzed revision.",
                    "medium"),
            new MetricRule(
                    "tests.errors",
                    "Test execution errors increased",
                    "Persisted test comparison data shows more test errors.",
                    "high"));

    @Override
    public List<AssessmentFinding> assess(
            List<Document> codeAnalysisResults,
            List<Document> comparisonResults,
            List<Document> temporaryRepositories) {
        return worseningMetricFindings(comparisonResults, RULES);
    }
}
