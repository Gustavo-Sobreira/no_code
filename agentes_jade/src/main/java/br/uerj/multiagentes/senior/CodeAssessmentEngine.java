package br.uerj.multiagentes.senior;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.bson.Document;

public final class CodeAssessmentEngine extends PersistedMetricAssessmentSupport
        implements SeniorAssessmentEngine {
    private static final List<MetricRule> RULES = List.of(
            new MetricRule(
                    "code_smells",
                    "Maintainability findings increased",
                    "Persisted comparison data shows more code smells in a newer revision.",
                    "medium"),
            new MetricRule(
                    "complexity",
                    "Code complexity increased",
                    "Persisted comparison data shows increased complexity.",
                    "medium"),
            new MetricRule(
                    "coverage",
                    "Test coverage decreased",
                    "Persisted comparison data shows lower coverage in a newer revision.",
                    "medium"));

    @Override
    public List<AssessmentFinding> assess(
            List<Document> codeAnalysisResults,
            List<Document> comparisonResults,
            List<Document> temporaryRepositories) {
        List<AssessmentFinding> findings =
                new ArrayList<>(worseningMetricFindings(comparisonResults, RULES));
        temporaryRepositories.stream()
                .max(Comparator.comparingInt(this::changedFileCount))
                .filter(repository -> changedFileCount(repository) >= 20)
                .ifPresent(repository -> findings.add(new AssessmentFinding(
                        "Broad revision change surface",
                        changedFileCount(repository) >= 50 ? "high" : "medium",
                        List.of(new AssessmentEvidence(
                                "temporary_repositories",
                                "changed_files",
                                changedFileCount(repository))),
                        "A persisted temporary-repository record contains a broad set of changed files.")));
        return List.copyOf(findings);
    }

    private int changedFileCount(Document repository) {
        List<?> changedFiles = repository.getList("changed_files", Object.class, List.of());
        return changedFiles.size();
    }
}
