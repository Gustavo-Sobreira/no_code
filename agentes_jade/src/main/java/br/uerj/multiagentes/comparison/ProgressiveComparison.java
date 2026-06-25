package br.uerj.multiagentes.comparison;

import java.util.Map;
import org.bson.Document;

public record ProgressiveComparison(
        Document from,
        Document to,
        Map<String, MetricComparison> metrics,
        String overallClassification) {
}
