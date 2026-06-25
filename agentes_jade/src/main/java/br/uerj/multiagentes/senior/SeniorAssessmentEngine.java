package br.uerj.multiagentes.senior;

import java.util.List;
import org.bson.Document;

public interface SeniorAssessmentEngine {
    List<AssessmentFinding> assess(
            List<Document> codeAnalysisResults,
            List<Document> comparisonResults,
            List<Document> temporaryRepositories);
}
