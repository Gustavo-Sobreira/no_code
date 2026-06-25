package br.uerj.multiagentes.senior;

import java.util.List;

public record AssessmentFinding(
        String title,
        String severity,
        List<AssessmentEvidence> evidence,
        String interpretation) {
}
