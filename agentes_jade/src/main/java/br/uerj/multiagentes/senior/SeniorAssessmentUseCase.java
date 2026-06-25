package br.uerj.multiagentes.senior;

import br.uerj.multiagentes.contracts.message.SeniorAnalysisRequest;
import br.uerj.multiagentes.contracts.message.SeniorAnalysisResult;
import br.uerj.multiagentes.persistence.PipelineCollections;
import br.uerj.multiagentes.persistence.repository.AgentLogRepository;
import br.uerj.multiagentes.persistence.repository.CodeAnalysisResultRepository;
import br.uerj.multiagentes.persistence.repository.ComparisonResultRepository;
import br.uerj.multiagentes.persistence.repository.SeniorAssessmentRepository;
import br.uerj.multiagentes.persistence.repository.TemporaryRepositoryRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bson.Document;

public final class SeniorAssessmentUseCase {
    private final String assessmentType;
    private final String agentName;
    private final SeniorAssessmentEngine engine;
    private final CodeAnalysisResultRepository codeAnalysisResults;
    private final ComparisonResultRepository comparisonResults;
    private final TemporaryRepositoryRepository temporaryRepositories;
    private final SeniorAssessmentRepository assessments;
    private final AgentLogRepository agentLogs;
    private final Clock clock;

    public SeniorAssessmentUseCase(
            String assessmentType,
            String agentName,
            SeniorAssessmentEngine engine,
            CodeAnalysisResultRepository codeAnalysisResults,
            ComparisonResultRepository comparisonResults,
            TemporaryRepositoryRepository temporaryRepositories,
            SeniorAssessmentRepository assessments,
            AgentLogRepository agentLogs,
            Clock clock) {
        this.assessmentType = assessmentType;
        this.agentName = agentName;
        this.engine = engine;
        this.codeAnalysisResults = codeAnalysisResults;
        this.comparisonResults = comparisonResults;
        this.temporaryRepositories = temporaryRepositories;
        this.assessments = assessments;
        this.agentLogs = agentLogs;
        this.clock = clock;
    }

    public SeniorAssessmentExecutionResult execute(SeniorAnalysisRequest request) {
        String startOntology = "risk".equals(assessmentType)
                ? "START_SENIOR_RISK_ANALYSIS"
                : "START_SENIOR_CODE_ANALYSIS";
        String doneOntology = "risk".equals(assessmentType)
                ? "SENIOR_RISK_DONE"
                : "SENIOR_CODE_DONE";
        String failedOntology = "risk".equals(assessmentType)
                ? "SENIOR_RISK_FAILED"
                : "SENIOR_CODE_FAILED";
        log(request.runId(), "STARTED", startOntology, "Senior assessment started", new Document());
        try {
            List<Document> codeData = codeAnalysisResults.findByRunId(request.runId())
                    .into(new ArrayList<>());
            List<Document> comparisons = comparisonResults.findByRunId(request.runId())
                    .into(new ArrayList<>());
            List<Document> repositories = temporaryRepositories.findByRunId(request.runId())
                    .into(new ArrayList<>());
            List<AssessmentFinding> findings =
                    engine.assess(codeData, comparisons, repositories);
            String assessmentId = UUID.randomUUID().toString();
            assessments.insert(new Document()
                    .append("run_id", request.runId())
                    .append("assessment_id", assessmentId)
                    .append("assessment_type", assessmentType)
                    .append("agent", agentName)
                    .append("input_collections", request.inputCollections())
                    .append("findings", findings.stream().map(this::findingDocument).toList())
                    .append("unsupported_claims", List.of())
                    .append("created_at", Instant.now(clock).toString()));
            SeniorAnalysisResult result = new SeniorAnalysisResult(
                    request.runId(),
                    assessmentType,
                    PipelineCollections.SENIOR_ASSESSMENTS);
            log(request.runId(), "DONE", doneOntology, "Senior assessment completed",
                    new Document("assessment_id", assessmentId)
                            .append("finding_count", findings.size()));
            return new SeniorAssessmentExecutionResult(true, result, "");
        } catch (Exception exception) {
            String reason = message(exception);
            log(request.runId(), "FAILED", failedOntology, reason, new Document());
            return new SeniorAssessmentExecutionResult(false, null, reason);
        }
    }

    private Document findingDocument(AssessmentFinding finding) {
        return new Document()
                .append("title", finding.title())
                .append("severity", finding.severity())
                .append("evidence", finding.evidence().stream()
                        .map(evidence -> new Document()
                                .append("collection", evidence.collection())
                                .append("field", evidence.field())
                                .append("value", evidence.value()))
                        .toList())
                .append("interpretation", finding.interpretation());
    }

    private void log(String runId, String event, String ontology, String message, Document data) {
        agentLogs.insert(new Document()
                .append("run_id", runId)
                .append("agent", agentName)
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
