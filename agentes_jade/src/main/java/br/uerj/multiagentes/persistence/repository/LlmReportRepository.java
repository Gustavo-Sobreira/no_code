package br.uerj.multiagentes.persistence.repository;

import br.uerj.multiagentes.persistence.PipelineCollections;
import com.mongodb.client.MongoDatabase;

public final class LlmReportRepository extends MongoDocumentRepository {
    public LlmReportRepository(MongoDatabase database) {
        super(database, PipelineCollections.LLM_REPORTS);
    }
}
