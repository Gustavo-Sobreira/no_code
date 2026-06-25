package br.uerj.multiagentes.persistence.repository;

import br.uerj.multiagentes.persistence.PipelineCollections;
import com.mongodb.client.MongoDatabase;

public final class GitRepositoryRepository extends MongoDocumentRepository {
    public GitRepositoryRepository(MongoDatabase database) {
        super(database, PipelineCollections.GIT_REPOSITORIES);
    }
}
