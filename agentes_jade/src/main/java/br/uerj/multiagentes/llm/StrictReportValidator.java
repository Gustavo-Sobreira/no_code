package br.uerj.multiagentes.llm;

import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bson.Document;

public final class StrictReportValidator {
    private static final List<String> REQUIRED_SECTIONS = List.of(
            "Evolution Summary",
            "Version Interval Analysis",
            "Metric Evolution By Version",
            "Key Findings",
            "Senior Risk Analysis",
            "Senior Code Analysis",
            "Risks and Hypotheses",
            "Evidence Limitations",
            "Prioritized Practical Recommendations",
            "Final Technical Conclusion");
    private static final Set<String> KNOWN_METRICS = Set.of(
            "bugs", "vulnerabilities", "security_hotspots", "code_smells",
            "complexity", "coverage", "tests.successes", "tests.errors");
    private static final Pattern NUMBER = Pattern.compile("-?\\d+(?:\\.\\d+)?");

    public String validate(String report, Document input) {
        if (report == null || report.isBlank() || "ERROR: INSUFFICIENT DATA".equals(report.trim())) {
            return "ERROR: INSUFFICIENT DATA";
        }
        if (REQUIRED_SECTIONS.stream().anyMatch(section -> !report.contains(section))) {
            return "ERROR: INSUFFICIENT DATA";
        }
        List<String> selected =
                input.getList("selected_metrics", String.class, List.of());
        if (KNOWN_METRICS.stream()
                .filter(metric -> !selected.contains(metric))
                .anyMatch(report::contains)) {
            return "ERROR: INSUFFICIENT DATA";
        }
        String json = input.toJson();
        Matcher numbers = NUMBER.matcher(report);
        while (numbers.find()) {
            if (!json.contains(numbers.group())) {
                return "ERROR: INSUFFICIENT DATA";
            }
        }
        return report;
    }
}
