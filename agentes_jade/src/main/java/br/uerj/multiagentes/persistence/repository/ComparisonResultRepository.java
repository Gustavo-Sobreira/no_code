package br.uerj.multiagentes.persistence.repository;

import br.uerj.multiagentes.persistence.PipelineCollections;
import com.mongodb.client.MongoDatabase;

public final class ComparisonResultRepository extends MongoDocumentRepository {
    public ComparisonResultRepository(MongoDatabase database) {
        super(database, PipelineCollections.COMPARISON_RESULTS);
    }
}
