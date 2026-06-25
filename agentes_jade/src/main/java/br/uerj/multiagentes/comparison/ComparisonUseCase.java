package br.uerj.multiagentes.comparison;

import br.uerj.multiagentes.contracts.message.ComparisonRequest;
import br.uerj.multiagentes.contracts.message.ComparisonResult;
import br.uerj.multiagentes.persistence.PipelineCollections;
import br.uerj.multiagentes.persistence.repository.AgentLogRepository;
import br.uerj.multiagentes.persistence.repository.CodeAnalysisResultRepository;
import br.uerj.multiagentes.persistence.repository.ComparisonResultRepository;
import br.uerj.multiagentes.persistence.repository.TemporaryRepositoryRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.bson.Document;

public final class ComparisonUseCase {
    private final ProgressiveComparisonService comparisonService;
    private final CodeAnalysisResultRepository analysisResults;
    private final ComparisonResultRepository comparisonResults;
    private final TemporaryRepositoryRepository temporaryRepositories;
    private final AgentLogRepository agentLogs;
    private final Clock clock;

    public ComparisonUseCase(
            ProgressiveComparisonService comparisonService,
            CodeAnalysisResultRepository analysisResults,
            ComparisonResultRepository comparisonResults,
            TemporaryRepositoryRepository temporaryRepositories,
            AgentLogRepository agentLogs,
            Clock clock) {
        this.comparisonService = comparisonService;
        this.analysisResults = analysisResults;
        this.comparisonResults = comparisonResults;
        this.temporaryRepositories = temporaryRepositories;
        this.agentLogs = agentLogs;
        this.clock = clock;
    }

    public ComparisonExecutionResult execute(ComparisonRequest request) {
        log(request.runId(), "STARTED", "START_COMPARISON", "Comparison started", new Document());
        try {
            List<Document> records = analysisResults.findByRunId(request.runId())
                    .into(new ArrayList<>());
            List<Document> repositories = temporaryRepositories.findByRunId(request.runId())
                    .into(new ArrayList<>());
            java.util.Map<String, Document> repositoriesById = repositories.stream()
                    .collect(java.util.stream.Collectors.toMap(
                            document -> document.getString("temporary_repository_id"),
                            document -> document));
            records.forEach(record -> {
                Document repository = repositoriesById.get(
                        record.getString("temporary_repository_id"));
                if (repository != null) {
                    record.put("version_order", repository.getInteger("version_order"));
                    record.put("committer_date", repository.getString("committer_date"));
                }
            });
            if (records.size() < 2) {
                throw new IllegalArgumentException(
                        "At least two code_analysis_results records are required");
            }
            List<ProgressiveComparison> comparisons = comparisonService.compare(
                    records,
                    request.metricDirections());
            String createdAt = Instant.now(clock).toString();
            for (int comparisonOrder = 0; comparisonOrder < comparisons.size(); comparisonOrder++) {
                comparisonResults.insert(toDocument(
                        request, comparisons.get(comparisonOrder), comparisonOrder, createdAt));
            }
            ComparisonResult result = new ComparisonResult(
                    request.runId(),
                    comparisons.size(),
                    PipelineCollections.COMPARISON_RESULTS);
            log(request.runId(), "DONE", "COMPARISON_DONE", "Comparison completed",
                    new Document("comparison_count", comparisons.size()));
            return new ComparisonExecutionResult(true, result, "");
        } catch (Exception exception) {
            String reason = message(exception);
            log(request.runId(), "FAILED", "COMPARISON_FAILED", reason, new Document());
            return new ComparisonExecutionResult(false, null, reason);
        }
    }

    private Document toDocument(
            ComparisonRequest request,
            ProgressiveComparison comparison,
            int comparisonOrder,
            String createdAt) {
        Document from = comparison.from();
        Document to = comparison.to();
        Document metrics = new Document();
        comparison.metrics().forEach((name, metric) -> appendMetric(metrics, name, new Document()
                .append("from", metric.from())
                .append("to", metric.to())
                .append("delta", metric.delta())
                .append("direction", metric.direction().name().toLowerCase())
                .append("classification", metric.classification())));
        return new Document()
                .append("run_id", request.runId())
                .append("from_temporary_repository_id", from.getString("temporary_repository_id"))
                .append("to_temporary_repository_id", to.getString("temporary_repository_id"))
                .append("from_version", from.getString("version"))
                .append("to_version", to.getString("version"))
                .append("from_commit_sha", from.getString("commit_sha"))
                .append("to_commit_sha", to.getString("commit_sha"))
                .append("from_order", from.getInteger("version_order"))
                .append("to_order", to.getInteger("version_order"))
                .append("comparison_order", comparisonOrder)
                .append("ordering", request.ordering())
                .append("metrics", metrics)
                .append("overall_classification", comparison.overallClassification())
                .append("created_at", createdAt);
    }

    private void appendMetric(Document metrics, String path, Document value) {
        String[] parts = path.split("\\.");
        Document current = metrics;
        for (int index = 0; index < parts.length - 1; index++) {
            Object existing = current.get(parts[index]);
            if (existing instanceof Document nested) {
                current = nested;
            } else {
                Document nested = new Document();
                current.append(parts[index], nested);
                current = nested;
            }
        }
        current.append(parts[parts.length - 1], value);
    }

    private void log(String runId, String event, String ontology, String message, Document data) {
        agentLogs.insert(new Document()
                .append("run_id", runId)
                .append("agent", "comparator_agent")
                .append("event", event)
                .append("ontology", ontology)
                .append("message", message)
                .append("data", data)
                .append("created_at", Instant.now(clock).toString()));
    }

    private String message(Exception exception) {
        return exception.getMessage() == null
                ? exception.getClass().getSimpleName()
                : exception.getMessage();
    }
}
