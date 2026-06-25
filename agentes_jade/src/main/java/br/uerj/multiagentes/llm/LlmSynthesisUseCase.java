package br.uerj.multiagentes.llm;

import br.uerj.multiagentes.contracts.message.LlmSynthesisRequest;
import br.uerj.multiagentes.contracts.message.LlmSynthesisResult;
import br.uerj.multiagentes.persistence.PipelineCollections;
import br.uerj.multiagentes.persistence.repository.AgentLogRepository;
import br.uerj.multiagentes.persistence.repository.CodeAnalysisResultRepository;
import br.uerj.multiagentes.persistence.repository.ComparisonResultRepository;
import br.uerj.multiagentes.persistence.repository.LlmReportRepository;
import br.uerj.multiagentes.persistence.repository.SeniorAssessmentRepository;
import br.uerj.multiagentes.persistence.repository.PipelineRunRepository;
import br.uerj.multiagentes.persistence.repository.VersionSelectionRepository;
import br.uerj.multiagentes.persistence.repository.TemporaryRepositoryRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.UUID;
import org.bson.Document;

public final class LlmSynthesisUseCase {
    private final PersistedReportSynthesizer synthesizer;
    private final StrictLongitudinalPromptBuilder promptBuilder;
    private final LongitudinalReportGenerator reportGenerator;
    private final StrictReportValidator reportValidator;
    private final SeniorAssessmentRepository assessments;
    private final CodeAnalysisResultRepository codeAnalysisResults;
    private final ComparisonResultRepository comparisonResults;
    private final LlmReportRepository reports;
    private final PipelineRunRepository pipelineRuns;
    private final VersionSelectionRepository versionSelections;
    private final TemporaryRepositoryRepository temporaryRepositories;
    private final AgentLogRepository agentLogs;
    private final Clock clock;

    public LlmSynthesisUseCase(
            PersistedReportSynthesizer synthesizer,
            StrictLongitudinalPromptBuilder promptBuilder,
            LongitudinalReportGenerator reportGenerator,
            StrictReportValidator reportValidator,
            SeniorAssessmentRepository assessments,
            CodeAnalysisResultRepository codeAnalysisResults,
            ComparisonResultRepository comparisonResults,
            LlmReportRepository reports,
            PipelineRunRepository pipelineRuns,
            VersionSelectionRepository versionSelections,
            TemporaryRepositoryRepository temporaryRepositories,
            AgentLogRepository agentLogs,
            Clock clock) {
        this.synthesizer = synthesizer;
        this.promptBuilder = promptBuilder;
        this.reportGenerator = reportGenerator;
        this.reportValidator = reportValidator;
        this.assessments = assessments;
        this.codeAnalysisResults = codeAnalysisResults;
        this.comparisonResults = comparisonResults;
        this.reports = reports;
        this.pipelineRuns = pipelineRuns;
        this.versionSelections = versionSelections;
        this.temporaryRepositories = temporaryRepositories;
        this.agentLogs = agentLogs;
        this.clock = clock;
    }

    public LlmExecutionResult execute(LlmSynthesisRequest request) {
        log(request.runId(), "STARTED", "START_LLM_SYNTHESIS", "Final synthesis started", new Document());
        try {
            java.util.List<Document> assessmentData =
                    assessments.findByRunId(request.runId()).into(new ArrayList<>());
            java.util.List<Document> codeData =
                    codeAnalysisResults.findByRunId(request.runId()).into(new ArrayList<>());
            java.util.List<Document> comparisonData =
                    comparisonResults.findByRunId(request.runId()).into(new ArrayList<>());
            SynthesizedReport report = synthesizer.synthesize(
                    assessmentData, codeData, comparisonData);
            Document run = pipelineRuns.findFirstByRunId(request.runId());
            Document input = new Document("run", run)
                    .append("selected_metrics", run == null
                            ? java.util.List.of()
                            : run.getList("selected_metrics", String.class, java.util.List.of()))
                    .append("code_analysis_results", codeData)
                    .append("comparison_results", comparisonData)
                    .append("senior_assessments", assessmentData)
                    .append("senior_risk_report", assessmentData.stream()
                            .filter(item -> "risk".equals(item.getString("assessment_type")))
                            .findFirst().orElse(null))
                    .append("senior_code_report", assessmentData.stream()
                            .filter(item -> "code".equals(item.getString("assessment_type")))
                            .findFirst().orElse(null))
                    .append("temporary_repositories",
                            temporaryRepositories.findByRunId(request.runId()).into(new ArrayList<>()))
                    .append("version_selections", versionSelections.findFirstByRunId(request.runId()));
            String strictReport = reportValidator.validate(
                    reportGenerator.generate(promptBuilder.build(input), input),
                    input);
            if ("ERROR: INSUFFICIENT DATA".equals(strictReport)) {
                throw new IllegalStateException(strictReport);
            }
            String reportId = UUID.randomUUID().toString();
            reports.insert(new Document()
                    .append("run_id", request.runId())
                    .append("report_id", reportId)
                    .append("input_assessments", report.inputAssessments())
                    .append("report", strictReport)
                    .append("evidence_summary", report.evidenceSummary())
                    .append("limitations", report.limitations())
                    .append("unsupported_claims", report.unsupportedClaims())
                    .append("created_at", Instant.now(clock).toString()));
            LlmSynthesisResult result = new LlmSynthesisResult(
                    request.runId(),
                    PipelineCollections.LLM_REPORTS,
                    true);
            log(request.runId(), "DONE", "LLM_REPORT_DONE", "Final report persisted",
                    new Document("report_id", reportId));
            return new LlmExecutionResult(true, result, "");
        } catch (Exception exception) {
            String reason = message(exception);
            log(request.runId(), "FAILED", "LLM_REPORT_FAILED", reason, new Document());
            return new LlmExecutionResult(false, null, reason);
        }
    }

    private void log(String runId, String event, String ontology, String message, Document data) {
        agentLogs.insert(new Document()
                .append("run_id", runId)
                .append("agent", "llm_agent")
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
