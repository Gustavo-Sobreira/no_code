package br.uerj.multiagentes.persistence.repository;

import br.uerj.multiagentes.persistence.PipelineCollections;
import com.mongodb.client.MongoDatabase;

public final class VersionSelectionRepository extends MongoDocumentRepository {
    public VersionSelectionRepository(MongoDatabase database) {
        super(database, PipelineCollections.VERSION_SELECTIONS);
    }
}
