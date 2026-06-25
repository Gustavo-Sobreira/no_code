package br.uerj.multiagentes.coordinator;

import br.uerj.multiagentes.persistence.PipelineCollections;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Sorts;
import java.util.ArrayList;
import java.util.List;
import org.bson.Document;

public final class PipelineReadService {
    private final MongoDatabase database;

    public PipelineReadService(MongoDatabase database) {
        this.database = database;
    }

    public List<Document> listRuns() {
        return database.getCollection(PipelineCollections.PIPELINE_RUNS)
                .find()
                .sort(Sorts.descending("created_at"))
                .into(new ArrayList<>());
    }

    public Document details(String runId) {
        Document run = first(PipelineCollections.PIPELINE_RUNS, runId);
        if (run == null) {
            return null;
        }
        return new Document("status", run)
                .append("git_repository", first(PipelineCollections.GIT_REPOSITORIES, runId))
                .append("version_selection", first(PipelineCollections.VERSION_SELECTIONS, runId))
                .append("temporary_repositories", all(PipelineCollections.TEMPORARY_REPOSITORIES, runId))
                .append("code_analysis_results", all(PipelineCollections.CODE_ANALYSIS_RESULTS, runId))
                .append("comparison_results", all(PipelineCollections.COMPARISON_RESULTS, runId))
                .append("senior_assessments", all(PipelineCollections.SENIOR_ASSESSMENTS, runId))
                .append("llm_report", first(PipelineCollections.LLM_REPORTS, runId))
                .append("logs", database.getCollection(PipelineCollections.AGENT_LOGS)
                        .find(Filters.eq("run_id", runId))
                        .sort(Sorts.ascending("created_at"))
                        .into(new ArrayList<>()));
    }

    private Document first(String collection, String runId) {
        return database.getCollection(collection)
                .find(Filters.eq("run_id", runId))
                .first();
    }

    private List<Document> all(String collection, String runId) {
        String orderField = switch (collection) {
            case PipelineCollections.TEMPORARY_REPOSITORIES -> "version_order";
            case PipelineCollections.CODE_ANALYSIS_RESULTS -> "version_order";
            case PipelineCollections.COMPARISON_RESULTS -> "comparison_order";
            default -> "created_at";
        };
        return database.getCollection(collection)
                .find(Filters.eq("run_id", runId))
                .sort(Sorts.ascending(orderField))
                .into(new ArrayList<>());
    }
}
