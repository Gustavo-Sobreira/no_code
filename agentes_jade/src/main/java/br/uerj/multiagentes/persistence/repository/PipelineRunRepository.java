package br.uerj.multiagentes.persistence.repository;

import br.uerj.multiagentes.persistence.PipelineCollections;
import com.mongodb.client.MongoDatabase;

public final class PipelineRunRepository extends MongoDocumentRepository {
    public PipelineRunRepository(MongoDatabase database) {
        super(database, PipelineCollections.PIPELINE_RUNS);
    }
}
