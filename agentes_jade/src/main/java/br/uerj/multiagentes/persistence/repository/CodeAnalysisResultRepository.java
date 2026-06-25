package br.uerj.multiagentes.persistence.repository;

import br.uerj.multiagentes.persistence.PipelineCollections;
import com.mongodb.client.MongoDatabase;

public final class CodeAnalysisResultRepository extends MongoDocumentRepository {
    public CodeAnalysisResultRepository(MongoDatabase database) {
        super(database, PipelineCollections.CODE_ANALYSIS_RESULTS);
    }
}
