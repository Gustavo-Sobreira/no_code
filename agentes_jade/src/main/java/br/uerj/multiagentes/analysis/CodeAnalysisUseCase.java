package br.uerj.multiagentes.analysis;

import br.uerj.multiagentes.contracts.message.CodeAnalysisRequest;
import br.uerj.multiagentes.contracts.message.CodeAnalysisResult;
import br.uerj.multiagentes.contracts.message.TemporaryRepository;
import br.uerj.multiagentes.persistence.PipelineCollections;
import br.uerj.multiagentes.persistence.repository.AgentLogRepository;
import br.uerj.multiagentes.persistence.repository.CodeAnalysisResultRepository;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bson.Document;

public final class CodeAnalysisUseCase {
    private final SonarAnalysisClient sonarClient;
    private final TestExecutionService testExecutionService;
    private final CodeAnalysisResultRepository analysisResults;
    private final AgentLogRepository agentLogs;
    private final Clock clock;

    public CodeAnalysisUseCase(
            SonarAnalysisClient sonarClient,
            TestExecutionService testExecutionService,
            CodeAnalysisResultRepository analysisResults,
            AgentLogRepository agentLogs,
            Clock clock) {
        this.sonarClient = sonarClient;
        this.testExecutionService = testExecutionService;
        this.analysisResults = analysisResults;
        this.agentLogs = agentLogs;
        this.clock = clock;
    }

    public CodeAnalysisExecutionResult execute(CodeAnalysisRequest request) {
        log(request.runId(), "STARTED", "START_CODE_ANALYSIS", "Code analysis started", new Document());
        int analyzed = 0;
        int failed = 0;
        String lastFailure = "";
        for (TemporaryRepository repository : request.temporaryRepositories()) {
            try {
                analyzeRepository(request, repository);
                analyzed++;
            } catch (Exception exception) {
                failed++;
                lastFailure = message(exception);
                log(request.runId(), "FAILED", "START_CODE_ANALYSIS", lastFailure,
                        new Document("temporary_repository_id", repository.temporaryRepositoryId()));
            }
        }

        CodeAnalysisResult result = new CodeAnalysisResult(
                request.runId(),
                analyzed,
                failed,
                PipelineCollections.CODE_ANALYSIS_RESULTS);
        if (failed > 0) {
            return new CodeAnalysisExecutionResult(
                    false,
                    result,
                    failed + " temporary repositories failed; last error: " + lastFailure);
        }
        log(request.runId(), "DONE", "CODE_ANALYSIS_DONE", "Code analysis completed",
                new Document("analyzed_repositories", analyzed));
        return new CodeAnalysisExecutionResult(true, result, "");
    }

    private void analyzeRepository(
            CodeAnalysisRequest request,
            TemporaryRepository repository) throws Exception {
        Path repositoryPath = Path.of(repository.temporaryRepositoryPath());
        String projectKey = projectKey(request.runId(), repository);
        Map<String, Number> sonarMetrics = sonarClient.analyze(
                request.runId(),
                repositoryPath,
                projectKey,
                repository.temporaryRepositoryPath(),
                request.selectedMetrics());
        TestExecutionResult tests = testExecutionService.execute(repositoryPath);
        String createdAt = Instant.now(clock).toString();

        analysisResults.insert(new Document()
                .append("run_id", request.runId())
                .append("temporary_repository_id", repository.temporaryRepositoryId())
                .append("commit_sha", repository.commitSha())
                .append("commit_date", repository.committerDate())
                .append("committer_date", repository.committerDate())
                .append("version_order", repository.versionOrder())
                .append("version", repository.version())
                .append("temporary_repository_path", repository.temporaryRepositoryPath())
                .append("sonarqube", sonarDocument(sonarMetrics))
                .append("tests", testDocument(tests))
                .append("created_at", createdAt));
    }

    private Document testDocument(TestExecutionResult result) {
        return new Document()
                .append("detected", result.detected())
                .append("enabled", result.enabled())
                .append("test_command_detected", result.testCommandDetected())
                .append("executed", result.executed())
                .append("successes", result.successes())
                .append("errors", result.errors())
                .append("exit_code", result.exitCode())
                .append("output_summary", result.outputSummary());
    }

    private Document sonarDocument(Map<String, Number> metrics) {
        Document document = new Document();
        metrics.forEach(document::append);
        return document;
    }

    private String projectKey(String runId, TemporaryRepository repository) {
        return ("sma:" + runId + ":" + repository.shortSha())
                .replaceAll("[^A-Za-z0-9._:-]", "-");
    }

    private void log(String runId, String event, String ontology, String message, Document data) {
        agentLogs.insert(new Document()
                .append("run_id", runId)
                .append("agent", "code_analyzer_agent")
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
