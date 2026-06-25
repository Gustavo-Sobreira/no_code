package br.uerj.multiagentes.strategy;

import br.uerj.multiagentes.contracts.message.GitStrategyResult;
import br.uerj.multiagentes.contracts.message.StartGitStrategyCommand;
import br.uerj.multiagentes.contracts.message.TemporaryRepository;
import br.uerj.multiagentes.persistence.repository.AgentLogRepository;
import br.uerj.multiagentes.persistence.repository.TemporaryRepositoryRepository;
import br.uerj.multiagentes.persistence.repository.VersionSelectionRepository;
import com.google.gson.Gson;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.bson.Document;

public final class GitStrategyUseCase {
    private final GitStrategySelectionService selectionService;
    private final TemporaryRepositoryMaterializer materializer;
    private final VersionSelectionRepository versionSelections;
    private final TemporaryRepositoryRepository temporaryRepositories;
    private final AgentLogRepository agentLogs;
    private final Clock clock;
    private final Gson gson = new Gson();

    public GitStrategyUseCase(
            GitStrategySelectionService selectionService,
            TemporaryRepositoryMaterializer materializer,
            VersionSelectionRepository versionSelections,
            TemporaryRepositoryRepository temporaryRepositories,
            AgentLogRepository agentLogs,
            Clock clock) {
        this.selectionService = selectionService;
        this.materializer = materializer;
        this.versionSelections = versionSelections;
        this.temporaryRepositories = temporaryRepositories;
        this.agentLogs = agentLogs;
        this.clock = clock;
    }

    public GitStrategyExecutionResult execute(StartGitStrategyCommand command) {
        log(command.runId(), "STARTED", "START_GIT_STRATEGY", "Git strategy started", new Document());
        try {
            StrategySelection selection = selectionService.select(command);
            String createdAt = Instant.now(clock).toString();
            versionSelections.insert(versionSelectionDocument(command, selection, createdAt));

            List<TemporaryRepository> contracts = new ArrayList<>();
            for (int versionOrder = 0; versionOrder < selection.revisions().size(); versionOrder++) {
                SelectedRevision revision = selection.revisions().get(versionOrder);
                TemporaryRepositoryMaterializer.MaterializedRepository materialized =
                        materializer.materialize(
                                command.runId(),
                                command.repositoryUrl(),
                                Path.of(command.repositoryPath()),
                                revision,
                                versionOrder);
                contracts.add(materialized.contract());
                temporaryRepositories.insert(temporaryRepositoryDocument(
                        command,
                        materialized,
                        createdAt));
            }

            GitStrategyResult result = new GitStrategyResult(
                    command.runId(),
                    command.repositoryPath(),
                    command.versioningStrategy(),
                    command.versionCount(),
                    command.granularity(),
                    List.copyOf(contracts));
            log(command.runId(), "DONE", "REPOS_READY", "Temporary repositories are ready",
                    Document.parse(gson.toJson(result)));
            return new GitStrategyExecutionResult(true, result, "");
        } catch (Exception exception) {
            String reason = exception.getMessage() == null
                    ? exception.getClass().getSimpleName()
                    : exception.getMessage();
            log(command.runId(), "FAILED", "REPOS_FAILED", reason, new Document());
            return new GitStrategyExecutionResult(false, null, reason);
        }
    }

    private Document versionSelectionDocument(
            StartGitStrategyCommand command,
            StrategySelection selection,
            String createdAt) {
        List<Document> selectedVersions = new ArrayList<>();
        for (int versionOrder = 0; versionOrder < selection.revisions().size(); versionOrder++) {
            RevisionMetadata metadata = selection.revisions().get(versionOrder).metadata();
            selectedVersions.add(new Document()
                        .append("version_order", versionOrder)
                        .append("version", metadata.version())
                        .append("normalized_version", metadata.normalizedVersion())
                        .append("commit_sha", metadata.commitSha())
                        .append("short_sha", metadata.shortSha())
                        .append("author_date", metadata.authorDate())
                        .append("committer_date", metadata.committerDate()));
        }
        return new Document()
                .append("run_id", command.runId())
                .append("repository_path", command.repositoryPath())
                .append("source", "git_tags")
                .append("versioning_strategy", command.versioningStrategy().name().toLowerCase())
                .append("version_count", command.versionCount())
                .append("granularity", command.granularity().name().toLowerCase())
                .append("max_commits_per_minor", Math.min(command.maxCommitsPerMinor(), 30))
                .append("truncated", selection.truncated())
                .append("selected_versions", selectedVersions)
                .append("created_at", createdAt);
    }

    private Document temporaryRepositoryDocument(
            StartGitStrategyCommand command,
            TemporaryRepositoryMaterializer.MaterializedRepository materialized,
            String createdAt) {
        TemporaryRepository repository = materialized.contract();
        return new Document()
                .append("run_id", command.runId())
                .append("temporary_repository_id", repository.temporaryRepositoryId())
                .append("temporary_repository_path", repository.temporaryRepositoryPath())
                .append("repository_url", command.repositoryUrl())
                .append("base_repository_path", command.repositoryPath())
                .append("version", repository.version())
                .append("commit_sha", repository.commitSha())
                .append("short_sha", repository.shortSha())
                .append("author_date", repository.authorDate())
                .append("committer_date", repository.committerDate())
                .append("version_order", repository.versionOrder())
                .append("changed_files", repository.changedFiles())
                .append("metadata_file", materialized.metadataFile())
                .append("created_at", createdAt);
    }

    private void log(String runId, String event, String ontology, String message, Document data) {
        agentLogs.insert(new Document()
                .append("run_id", runId)
                .append("agent", "git_strategist_agent")
                .append("event", event)
                .append("ontology", ontology)
                .append("message", message)
                .append("data", data)
                .append("created_at", Instant.now(clock).toString()));
    }
}
