package br.uerj.multiagentes.git;

import br.uerj.multiagentes.contracts.message.GitRepositoryResult;
import br.uerj.multiagentes.contracts.message.StartPipelineCommand;
import br.uerj.multiagentes.persistence.repository.AgentLogRepository;
import br.uerj.multiagentes.persistence.repository.GitRepositoryRepository;
import java.time.Clock;
import java.time.Instant;
import org.bson.Document;

public final class GitRepositoryIntakeService {
    private final GitRepositoryStorageService storageService;
    private final GitRepositoryRepository gitRepositories;
    private final AgentLogRepository agentLogs;
    private final Clock clock;

    public GitRepositoryIntakeService(
            GitRepositoryStorageService storageService,
            GitRepositoryRepository gitRepositories,
            AgentLogRepository agentLogs,
            Clock clock) {
        this.storageService = storageService;
        this.gitRepositories = gitRepositories;
        this.agentLogs = agentLogs;
        this.clock = clock;
    }

    public GitRepositoryResult execute(StartPipelineCommand command) {
        log(command.runId(), "STARTED", "START_PIPELINE", "Repository storage started", new Document());
        try {
            GitStorageOutcome outcome = storageService.store(command.repositoryUrl());
            String now = Instant.now(clock).toString();
            gitRepositories.insert(new Document()
                    .append("run_id", command.runId())
                    .append("repository_url", command.repositoryUrl())
                    .append("repository_path", outcome.repositoryPath())
                    .append("storage_action", outcome.storageAction())
                    .append("default_branch", outcome.defaultBranch())
                    .append("head_commit_sha", outcome.headCommitSha())
                    .append("created_at", now)
                    .append("updated_at", now));

            GitRepositoryResult result = new GitRepositoryResult(
                    command.runId(),
                    command.repositoryUrl(),
                    outcome.repositoryPath(),
                    command.versioningStrategy(),
                    command.versionCount(),
                    command.granularity(),
                    outcome.storageAction(),
                    true,
                    "");
            log(command.runId(), "DONE", "GIT_REPOSITORY_READY", "Repository storage completed",
                    Document.parse(new com.google.gson.Gson().toJson(result)));
            return result;
        } catch (Exception exception) {
            String reason = exception.getMessage() == null
                    ? exception.getClass().getSimpleName()
                    : exception.getMessage();
            GitRepositoryResult result = new GitRepositoryResult(
                    command.runId(),
                    command.repositoryUrl(),
                    "",
                    command.versioningStrategy(),
                    command.versionCount(),
                    command.granularity(),
                    "",
                    false,
                    reason);
            log(command.runId(), "FAILED", "GIT_REPOSITORY_FAILED", reason,
                    Document.parse(new com.google.gson.Gson().toJson(result)));
            return result;
        }
    }

    private void log(String runId, String event, String ontology, String message, Document data) {
        agentLogs.insert(new Document()
                .append("run_id", runId)
                .append("agent", "git_agent")
                .append("event", event)
                .append("ontology", ontology)
                .append("message", message)
                .append("data", data)
                .append("created_at", Instant.now(clock).toString()));
    }
}
