package br.uerj.multiagentes.coordinator;

import br.uerj.multiagentes.contracts.enums.AgentStatus;
import br.uerj.multiagentes.contracts.enums.PipelineStage;
import br.uerj.multiagentes.contracts.enums.MetricDirection;
import br.uerj.multiagentes.contracts.message.ComparisonRequest;
import br.uerj.multiagentes.contracts.message.NormalizedPipelineCommand;
import br.uerj.multiagentes.contracts.message.StartGitStrategyCommand;
import br.uerj.multiagentes.contracts.message.StartPipelineCommand;
import br.uerj.multiagentes.contracts.message.SeniorAnalysisRequest;
import br.uerj.multiagentes.contracts.message.LlmSynthesisRequest;
import br.uerj.multiagentes.persistence.repository.AgentLogRepository;
import br.uerj.multiagentes.persistence.repository.PipelineRunRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import org.bson.Document;

public final class CoordinatorOrchestrationService {
    private final PipelineRunRepository pipelineRuns;
    private final AgentLogRepository agentLogs;
    private final Clock clock;

    public CoordinatorOrchestrationService(
            PipelineRunRepository pipelineRuns,
            AgentLogRepository agentLogs,
            Clock clock) {
        this.pipelineRuns = pipelineRuns;
        this.agentLogs = agentLogs;
        this.clock = clock;
    }

    public StartPipelineCommand start(NormalizedPipelineCommand command) {
        String now = Instant.now(clock).toString();
        pipelineRuns.insert(new Document()
                .append("run_id", command.runId())
                .append("repository_url", command.repositoryUrl())
                .append("current_stage", PipelineStage.GIT.name())
                .append("granularity", enumValue(command.granularity()))
                .append("versioning_strategy", enumValue(command.analysisWindow().versionPreference()))
                .append("version_count", command.analysisWindow().value())
                .append("selected_metrics", command.selectedMetrics())
                .append("agent_status", initialAgentStatus())
                .append("failed", false)
                .append("failure_reason", null)
                .append("created_at", now)
                .append("updated_at", now)
                .append("finished_at", null));
        log(command.runId(), "SENT", "START_PIPELINE", "Pipeline started", new Document());

        return new StartPipelineCommand(
                command.runId(),
                command.repositoryUrl(),
                command.analysisWindow().versionPreference(),
                command.analysisWindow().value(),
                command.granularity(),
                command.selectedMetrics(),
                now);
    }

    public StartGitStrategyCommand gitRepositoryReady(String runId, Document payload) {
        String now = Instant.now(clock).toString();
        pipelineRuns.updateFirstByRunId(runId, Map.of(
                "current_stage", PipelineStage.STRATEGY.name(),
                "agent_status.git_agent", enumValue(AgentStatus.DONE),
                "agent_status.git_strategist_agent", enumValue(AgentStatus.RUNNING),
                "updated_at", now));
        log(runId, "RECEIVED", "GIT_REPOSITORY_READY", "Git repository is ready", payload);
        log(runId, "SENT", "START_GIT_STRATEGY", "Git strategy requested", new Document());
        return new StartGitStrategyCommand(
                runId,
                payload.getString("repository_url"),
                payload.getString("repository_path"),
                br.uerj.multiagentes.contracts.enums.VersioningStrategy.valueOf(
                        payload.getString("versioning_strategy").toUpperCase()),
                payload.getInteger("version_count"),
                br.uerj.multiagentes.contracts.enums.AnalysisGranularity.valueOf(
                        payload.getString("granularity").toUpperCase()),
                30);
    }

    public List<String> repositoriesReady(String runId, Document payload) {
        String now = Instant.now(clock).toString();
        pipelineRuns.updateFirstByRunId(runId, Map.of(
                "current_stage", PipelineStage.CODE_ANALYSIS.name(),
                "agent_status.git_strategist_agent", enumValue(AgentStatus.DONE),
                "agent_status.code_analyzer_agent", enumValue(AgentStatus.RUNNING),
                "updated_at", now));
        log(runId, "RECEIVED", "REPOS_READY", "Temporary repositories are ready", payload);
        log(runId, "SENT", "START_CODE_ANALYSIS", "Code analysis requested", new Document());
        Document pipelineRun = pipelineRuns.findFirstByRunId(runId);
        return pipelineRun == null
                ? List.of()
                : new ArrayList<>(pipelineRun.getList("selected_metrics", String.class, List.of()));
    }

    public void repositoriesFailed(String runId, String reason, Document payload) {
        String now = Instant.now(clock).toString();
        Map<String, Object> updates = new LinkedHashMap<>();
        updates.put("current_stage", PipelineStage.FAILED.name());
        updates.put("agent_status.git_strategist_agent", enumValue(AgentStatus.FAILED));
        updates.put("failed", true);
        updates.put("failure_reason", reason);
        updates.put("updated_at", now);
        updates.put("finished_at", now);
        pipelineRuns.updateFirstByRunId(runId, updates);
        log(runId, "RECEIVED", "REPOS_FAILED", reason, payload);
    }

    public ComparisonRequest codeAnalysisDone(String runId, Document payload) {
        String now = Instant.now(clock).toString();
        pipelineRuns.updateFirstByRunId(runId, Map.of(
                "current_stage", PipelineStage.COMPARISON.name(),
                "agent_status.code_analyzer_agent", enumValue(AgentStatus.DONE),
                "agent_status.comparator_agent", enumValue(AgentStatus.RUNNING),
                "updated_at", now));
        log(runId, "RECEIVED", "CODE_ANALYSIS_DONE", "Code analysis completed", payload);
        log(runId, "SENT", "START_COMPARISON", "Progressive comparison requested", new Document());
        Document pipelineRun = pipelineRuns.findFirstByRunId(runId);
        List<String> selectedMetrics = pipelineRun == null
                ? List.of()
                : pipelineRun.getList("selected_metrics", String.class, List.of());
        return new ComparisonRequest(
                runId,
                "oldest_to_newest",
                metricDirections(selectedMetrics));
    }

    public void codeAnalysisFailed(String runId, String reason, Document payload) {
        String now = Instant.now(clock).toString();
        Map<String, Object> updates = new LinkedHashMap<>();
        updates.put("current_stage", PipelineStage.FAILED.name());
        updates.put("agent_status.code_analyzer_agent", enumValue(AgentStatus.FAILED));
        updates.put("failed", true);
        updates.put("failure_reason", reason);
        updates.put("updated_at", now);
        updates.put("finished_at", now);
        pipelineRuns.updateFirstByRunId(runId, updates);
        log(runId, "RECEIVED", "CODE_ANALYSIS_FAILED", reason, payload);
    }

    public SeniorAnalysisDispatch comparisonDone(String runId, Document payload) {
        String now = Instant.now(clock).toString();
        pipelineRuns.updateFirstByRunId(runId, Map.of(
                "current_stage", PipelineStage.SENIOR_RISK.name(),
                "agent_status.comparator_agent", enumValue(AgentStatus.DONE),
                "agent_status.senior_risk_agent", enumValue(AgentStatus.RUNNING),
                "agent_status.senior_code_agent", enumValue(AgentStatus.RUNNING),
                "updated_at", now));
        log(runId, "RECEIVED", "COMPARISON_DONE", "Progressive comparison completed", payload);
        log(runId, "SENT", "START_SENIOR_RISK_ANALYSIS", "Senior risk analysis requested", new Document());
        log(runId, "SENT", "START_SENIOR_CODE_ANALYSIS", "Senior code analysis requested", new Document());
        return new SeniorAnalysisDispatch(
                new SeniorAnalysisRequest(
                        runId,
                        List.of("code_analysis_results", "comparison_results")),
                new SeniorAnalysisRequest(
                        runId,
                        List.of(
                                "code_analysis_results",
                                "comparison_results",
                                "temporary_repositories")));
    }

    public void comparisonFailed(String runId, String reason, Document payload) {
        String now = Instant.now(clock).toString();
        Map<String, Object> updates = new LinkedHashMap<>();
        updates.put("current_stage", PipelineStage.FAILED.name());
        updates.put("agent_status.comparator_agent", enumValue(AgentStatus.FAILED));
        updates.put("failed", true);
        updates.put("failure_reason", reason);
        updates.put("updated_at", now);
        updates.put("finished_at", now);
        pipelineRuns.updateFirstByRunId(runId, updates);
        log(runId, "RECEIVED", "COMPARISON_FAILED", reason, payload);
    }

    public LlmSynthesisRequest seniorAnalysisDone(
            String runId,
            String assessmentType,
            Document payload) {
        String statusField = "risk".equals(assessmentType)
                ? "agent_status.senior_risk_agent"
                : "agent_status.senior_code_agent";
        String stage = "risk".equals(assessmentType)
                ? PipelineStage.SENIOR_CODE.name()
                : PipelineStage.SENIOR_RISK.name();
        String ontology = "risk".equals(assessmentType)
                ? "SENIOR_RISK_DONE"
                : "SENIOR_CODE_DONE";
        String now = Instant.now(clock).toString();
        pipelineRuns.updateFirstByRunId(runId, Map.of(
                statusField, enumValue(AgentStatus.DONE),
                "current_stage", stage,
                "updated_at", now));
        log(runId, "RECEIVED", ontology, "Senior assessment completed", payload);

        Document pipelineRun = pipelineRuns.findFirstByRunId(runId);
        Document statuses = pipelineRun == null
                ? null
                : pipelineRun.get("agent_status", Document.class);
        boolean bothDone = statuses != null
                && "done".equals(statuses.getString("senior_risk_agent"))
                && "done".equals(statuses.getString("senior_code_agent"));
        if (bothDone) {
            pipelineRuns.updateFirstByRunId(runId, Map.of(
                    "current_stage", PipelineStage.LLM.name(),
                    "agent_status.llm_agent", enumValue(AgentStatus.RUNNING),
                    "updated_at", now));
            log(runId, "SENT", "START_LLM_SYNTHESIS", "Final synthesis requested", new Document());
            return new LlmSynthesisRequest(
                    runId,
                    List.of(
                            "code_analysis_results",
                            "comparison_results",
                            "senior_assessments"));
        }
        return null;
    }

    public void seniorAnalysisFailed(
            String runId,
            String assessmentType,
            String reason,
            Document payload) {
        String statusField = "risk".equals(assessmentType)
                ? "agent_status.senior_risk_agent"
                : "agent_status.senior_code_agent";
        String ontology = "risk".equals(assessmentType)
                ? "SENIOR_RISK_FAILED"
                : "SENIOR_CODE_FAILED";
        String now = Instant.now(clock).toString();
        Map<String, Object> updates = new LinkedHashMap<>();
        updates.put("current_stage", PipelineStage.FAILED.name());
        updates.put(statusField, enumValue(AgentStatus.FAILED));
        updates.put("failed", true);
        updates.put("failure_reason", reason);
        updates.put("updated_at", now);
        updates.put("finished_at", now);
        pipelineRuns.updateFirstByRunId(runId, updates);
        log(runId, "RECEIVED", ontology, reason, payload);
    }

    public void llmReportDone(String runId, Document payload) {
        String now = Instant.now(clock).toString();
        pipelineRuns.updateFirstByRunId(runId, Map.of(
                "current_stage", PipelineStage.DONE.name(),
                "agent_status.llm_agent", enumValue(AgentStatus.DONE),
                "failed", false,
                "updated_at", now,
                "finished_at", now));
        log(runId, "RECEIVED", "LLM_REPORT_DONE", "Pipeline completed", payload);
    }

    public void llmReportFailed(String runId, String reason, Document payload) {
        String now = Instant.now(clock).toString();
        Map<String, Object> updates = new LinkedHashMap<>();
        updates.put("current_stage", PipelineStage.FAILED.name());
        updates.put("agent_status.llm_agent", enumValue(AgentStatus.FAILED));
        updates.put("failed", true);
        updates.put("failure_reason", reason);
        updates.put("updated_at", now);
        updates.put("finished_at", now);
        pipelineRuns.updateFirstByRunId(runId, updates);
        log(runId, "RECEIVED", "LLM_REPORT_FAILED", reason, payload);
    }

    public void gitRepositoryFailed(String runId, String reason, Document payload) {
        String now = Instant.now(clock).toString();
        Map<String, Object> updates = new LinkedHashMap<>();
        updates.put("current_stage", PipelineStage.FAILED.name());
        updates.put("agent_status.git_agent", enumValue(AgentStatus.FAILED));
        updates.put("failed", true);
        updates.put("failure_reason", reason);
        updates.put("updated_at", now);
        updates.put("finished_at", now);
        pipelineRuns.updateFirstByRunId(runId, updates);
        log(runId, "RECEIVED", "GIT_REPOSITORY_FAILED", reason, payload);
    }

    private Document initialAgentStatus() {
        return new Document()
                .append("git_agent", enumValue(AgentStatus.RUNNING))
                .append("git_strategist_agent", enumValue(AgentStatus.PENDING))
                .append("code_analyzer_agent", enumValue(AgentStatus.PENDING))
                .append("comparator_agent", enumValue(AgentStatus.PENDING))
                .append("senior_risk_agent", enumValue(AgentStatus.PENDING))
                .append("senior_code_agent", enumValue(AgentStatus.PENDING))
                .append("llm_agent", enumValue(AgentStatus.PENDING));
    }

    private Map<String, MetricDirection> metricDirections(List<String> selectedMetrics) {
        Map<String, MetricDirection> directions = new LinkedHashMap<>();
        addDirection(directions, selectedMetrics, "bugs", MetricDirection.LOWER_IS_BETTER);
        addDirection(directions, selectedMetrics, "vulnerabilities", MetricDirection.LOWER_IS_BETTER);
        addDirection(directions, selectedMetrics, "security_hotspots", MetricDirection.LOWER_IS_BETTER);
        addDirection(directions, selectedMetrics, "code_smells", MetricDirection.LOWER_IS_BETTER);
        addDirection(directions, selectedMetrics, "complexity", MetricDirection.LOWER_IS_BETTER);
        addDirection(directions, selectedMetrics, "coverage", MetricDirection.HIGHER_IS_BETTER);
        addDirection(directions, selectedMetrics, "tests.successes", MetricDirection.HIGHER_IS_BETTER);
        addDirection(directions, selectedMetrics, "tests.errors", MetricDirection.LOWER_IS_BETTER);
        return directions;
    }

    private void addDirection(
            Map<String, MetricDirection> directions,
            List<String> selectedMetrics,
            String metric,
            MetricDirection direction) {
        if (selectedMetrics.contains(metric)) {
            directions.put(metric, direction);
        }
    }

    private void log(String runId, String event, String ontology, String message, Document data) {
        agentLogs.insert(new Document()
                .append("run_id", runId)
                .append("agent", "coordinator_agent")
                .append("event", event)
                .append("ontology", ontology)
                .append("message", message)
                .append("data", data == null ? new Document() : data)
                .append("created_at", Instant.now(clock).toString()));
    }

    private String enumValue(Enum<?> value) {
        return value.name().toLowerCase();
    }
}
