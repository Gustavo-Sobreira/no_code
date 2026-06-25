package br.uerj.multiagentes.persistence.repository;

import br.uerj.multiagentes.persistence.PipelineCollections;
import com.mongodb.client.MongoDatabase;

public final class SeniorAssessmentRepository extends MongoDocumentRepository {
    public SeniorAssessmentRepository(MongoDatabase database) {
        super(database, PipelineCollections.SENIOR_ASSESSMENTS);
    }
}
