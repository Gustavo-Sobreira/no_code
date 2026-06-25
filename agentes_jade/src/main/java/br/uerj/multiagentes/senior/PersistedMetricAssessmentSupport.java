package br.uerj.multiagentes.senior;

import java.util.ArrayList;
import java.util.List;
import org.bson.Document;

abstract class PersistedMetricAssessmentSupport {
    protected List<AssessmentFinding> worseningMetricFindings(
            List<Document> comparisons,
            List<MetricRule> rules) {
        List<AssessmentFinding> findings = new ArrayList<>();
        for (MetricRule rule : rules) {
            Document strongest = strongestWorsening(comparisons, rule.path());
            if (strongest == null) {
                continue;
            }
            Number delta = strongest.get("delta", Number.class);
            findings.add(new AssessmentFinding(
                    rule.title(),
                    rule.severity(delta),
                    List.of(
                            new AssessmentEvidence(
                                    "comparison_results",
                                    "metrics." + rule.path() + ".delta",
                                    delta),
                            new AssessmentEvidence(
                                    "comparison_results",
                                    "metrics." + rule.path() + ".classification",
                                    strongest.getString("classification"))),
                    rule.interpretation()));
        }
        return findings;
    }

    private Document strongestWorsening(List<Document> comparisons, String metricPath) {
        Document strongest = null;
        double strongestMagnitude = -1;
        for (Document comparison : comparisons) {
            Document metric = nestedDocument(
                    comparison.get("metrics", Document.class),
                    metricPath);
            if (metric == null || !"B_PIOROU".equals(metric.getString("classification"))) {
                continue;
            }
            Number delta = metric.get("delta", Number.class);
            double magnitude = delta == null ? 0 : Math.abs(delta.doubleValue());
            if (magnitude > strongestMagnitude) {
                strongest = metric;
                strongestMagnitude = magnitude;
            }
        }
        return strongest;
    }

    private Document nestedDocument(Document root, String path) {
        Object current = root;
        for (String part : path.split("\\.")) {
            if (!(current instanceof Document document)) {
                return null;
            }
            current = document.get(part);
        }
        return current instanceof Document document ? document : null;
    }

    protected record MetricRule(
            String path,
            String title,
            String interpretation,
            String defaultSeverity) {
        String severity(Number delta) {
            if (delta != null && Math.abs(delta.doubleValue()) >= 5) {
                return "high";
            }
            return defaultSeverity;
        }
    }
}
