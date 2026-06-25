package br.uerj.multiagentes.persistence.repository;

import br.uerj.multiagentes.persistence.PipelineCollections;
import com.mongodb.client.MongoDatabase;

public final class AgentLogRepository extends MongoDocumentRepository {
    public AgentLogRepository(MongoDatabase database) {
        super(database, PipelineCollections.AGENT_LOGS);
    }
}
