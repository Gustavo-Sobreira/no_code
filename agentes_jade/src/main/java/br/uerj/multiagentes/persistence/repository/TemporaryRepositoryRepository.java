package br.uerj.multiagentes.persistence.repository;

import br.uerj.multiagentes.persistence.PipelineCollections;
import com.mongodb.client.MongoDatabase;

public final class TemporaryRepositoryRepository extends MongoDocumentRepository {
    public TemporaryRepositoryRepository(MongoDatabase database) {
        super(database, PipelineCollections.TEMPORARY_REPOSITORIES);
    }
}
