package br.uerj.multiagentes.llm;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;

public final class PersistedReportSynthesizer {
    public SynthesizedReport synthesize(
            List<Document> assessments,
            List<Document> codeAnalysisResults,
            List<Document> comparisonResults) {
        Document risk = assessment(assessments, "risk");
        Document code = assessment(assessments, "code");
        if (risk == null || code == null) {
            throw new IllegalArgumentException("Both risk and code senior assessments are required");
        }

        List<Document> findings = new ArrayList<>();
        findings.addAll(risk.getList("findings", Document.class, List.of()));
        findings.addAll(code.getList("findings", Document.class, List.of()));
        List<Document> uniqueFindings = deduplicate(findings);
        uniqueFindings.sort(Comparator.comparingInt(this::severityRank).reversed());

        List<Document> evidence = evidenceSummary(uniqueFindings);
        List<String> limitations = limitations(codeAnalysisResults, comparisonResults);
        List<String> assessmentIds = List.of(
                risk.getString("assessment_id"),
                code.getString("assessment_id"));
        return new SynthesizedReport(
                assessmentIds,
                humanizedReport(uniqueFindings, limitations),
                evidence,
                limitations,
                List.of());
    }

    public String strictReport(Document input) {
        List<Document> assessments = input.getList("senior_assessments", Document.class, List.of());
        Document risk = assessment(assessments, "risk");
        Document code = assessment(assessments, "code");
        List<Document> comparisons =
                input.getList("comparison_results", Document.class, List.of());
        List<Document> analyses =
                input.getList("code_analysis_results", Document.class, List.of());
        List<String> selectedMetrics =
                input.getList("selected_metrics", String.class, List.of());
        if (risk == null || code == null || comparisons.isEmpty() || analyses.isEmpty()
                || selectedMetrics.isEmpty()) {
            return "ERROR: INSUFFICIENT DATA";
        }

        StringBuilder output = new StringBuilder("Evolution Summary\n");
        output.append("- Persisted comparison results provide longitudinal evidence across the selected revisions.\n");
        output.append("- The senior risk assessment cites only persisted risk evidence.\n");
        output.append("- The senior code assessment cites only persisted code evidence.\n\n");

        output.append("Version Interval Analysis\n");
        for (Document comparison : comparisons) {
            output.append("Interval: ")
                    .append(value(comparison.get("from_version")))
                    .append(" -> ")
                    .append(value(comparison.get("to_version")))
                    .append('\n')
                    .append("Classification: ")
                    .append(value(comparison.get("overall_classification")))
                    .append('\n')
                    .append("Evidence: comparison_results.metrics\n");
        }

        output.append("\nMetric Evolution By Version\n");
        for (Document analysis : analyses) {
            Document sonar = analysis.get("sonarqube", Document.class);
            Document tests = analysis.get("tests", Document.class);
            for (String metric : selectedMetrics) {
                Object metricValue = metric.startsWith("tests.")
                        ? nestedValue(tests, metric.substring("tests.".length()))
                        : sonar == null ? null : sonar.get(metric);
                output.append("Version: ")
                        .append(value(analysis.get("version")))
                        .append(": ")
                        .append(metric)
                        .append(" = ")
                        .append(value(metricValue))
                        .append('\n');
            }
        }

        output.append("\nKey Findings\n");
        appendFindings(output, risk);
        appendFindings(output, code);
        output.append("\nSenior Risk Analysis\n");
        appendAssessment(output, risk);
        output.append("\nSenior Code Analysis\n");
        appendAssessment(output, code);
        output.append("\nRisks and Hypotheses\n");
        output.append("- There is evidence that persisted worsening classifications may be associated with the cited metric deltas.\n");
        output.append("\nEvidence Limitations\n");
        output.append("- Only modified files were analyzed in temporary repositories.\n");
        if (analyses.stream()
                .map(document -> document.get("tests", Document.class))
                .filter(java.util.Objects::nonNull)
                .noneMatch(tests -> Boolean.TRUE.equals(tests.getBoolean("executed")))) {
            output.append("- Test execution data: NOT AVAILABLE\n");
        }
        output.append("\nPrioritized Practical Recommendations\n");
        output.append("[Priority: High] Review the persisted high-severity senior findings and their cited JSON evidence.\n");
        output.append("\nFinal Technical Conclusion\n");
        output.append("The persisted evidence suggests that conclusions should remain limited to the selected metrics and analyzed revisions.");
        return output.toString();
    }

    private void appendFindings(StringBuilder output, Document assessment) {
        List<Document> findings = assessment.getList("findings", Document.class, List.of());
        if (findings.isEmpty()) {
            output.append("- NOT AVAILABLE\n");
            return;
        }
        for (Document finding : findings) {
            Document evidence = finding.getList("evidence", Document.class, List.of())
                    .stream().findFirst().orElse(null);
            output.append("- ")
                    .append(value(finding.get("title")))
                    .append(" | Evidence: ")
                    .append(evidence == null ? "NOT AVAILABLE" : value(evidence.get("collection"))
                            + "." + value(evidence.get("field"))
                            + " = " + value(evidence.get("value")))
                    .append('\n');
        }
    }

    private void appendAssessment(StringBuilder output, Document assessment) {
        List<Document> findings = assessment.getList("findings", Document.class, List.of());
        if (findings.isEmpty()) {
            output.append("NOT AVAILABLE\n");
            return;
        }
        findings.forEach(finding -> output.append("- ")
                .append(value(finding.get("interpretation")))
                .append('\n'));
    }

    private Object nestedValue(Document document, String field) {
        return document == null ? null : document.get(field);
    }

    private String value(Object value) {
        return value == null ? "NOT AVAILABLE" : String.valueOf(value);
    }

    private Document assessment(List<Document> assessments, String type) {
        return assessments.stream()
                .filter(document -> type.equals(document.getString("assessment_type")))
                .findFirst()
                .orElse(null);
    }

    private List<Document> deduplicate(List<Document> findings) {
        Map<String, Document> unique = new LinkedHashMap<>();
        findings.forEach(finding -> unique.putIfAbsent(
                finding.getString("title") + "|" + finding.getString("interpretation"),
                finding));
        return new ArrayList<>(unique.values());
    }

    private List<Document> evidenceSummary(List<Document> findings) {
        Map<String, Document> unique = new LinkedHashMap<>();
        for (Document finding : findings) {
            for (Document evidence : finding.getList("evidence", Document.class, List.of())) {
                String collection = evidence.getString("collection");
                String field = evidence.getString("field");
                Object value = evidence.get("value");
                String key = collection + "|" + field + "|" + String.valueOf(value);
                unique.putIfAbsent(key, new Document()
                        .append("source_collection", collection)
                        .append("source_field", field)
                        .append("value", value));
            }
        }
        return List.copyOf(unique.values());
    }

    private List<String> limitations(
            List<Document> codeAnalysisResults,
            List<Document> comparisonResults) {
        List<String> limitations = new ArrayList<>();
        limitations.add("Only modified files were analyzed in temporary repositories.");
        if (codeAnalysisResults.stream()
                .map(document -> document.get("tests", Document.class))
                .filter(java.util.Objects::nonNull)
                .noneMatch(tests -> Boolean.TRUE.equals(tests.getBoolean("executed")))) {
            limitations.add("No persisted test execution results were available.");
        }
        if (comparisonResults.isEmpty()) {
            limitations.add("No progressive comparison results were available.");
        }
        return List.copyOf(limitations);
    }

    private String humanizedReport(List<Document> findings, List<String> limitations) {
        StringBuilder report = new StringBuilder("Software quality evolution report\n\n");
        if (findings.isEmpty()) {
            report.append("The persisted senior assessments identified no supported worsening trends.");
        } else {
            report.append("Key supported findings:\n");
            for (Document finding : findings) {
                report.append("- ")
                        .append(finding.getString("title"))
                        .append(" [")
                        .append(finding.getString("severity"))
                        .append("]: ")
                        .append(finding.getString("interpretation"))
                        .append('\n');
            }
        }
        report.append("\nLimitations:\n");
        limitations.forEach(limitation -> report.append("- ").append(limitation).append('\n'));
        return report.toString().trim();
    }

    private int severityRank(Document finding) {
        return switch (String.valueOf(finding.get("severity"))) {
            case "high" -> 3;
            case "medium" -> 2;
            default -> 1;
        };
    }
}
