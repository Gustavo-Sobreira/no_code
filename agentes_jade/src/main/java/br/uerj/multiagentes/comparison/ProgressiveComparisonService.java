package br.uerj.multiagentes.comparison;

import br.uerj.multiagentes.contracts.enums.MetricDirection;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;

public final class ProgressiveComparisonService {
    public List<ProgressiveComparison> compare(
            List<Document> records,
            Map<String, MetricDirection> metricDirections) {
        List<Document> ordered = records.stream()
                .sorted(this::compareOrder)
                .toList();
        List<ProgressiveComparison> comparisons = new ArrayList<>();
        for (int index = 1; index < ordered.size(); index++) {
            Document older = ordered.get(index - 1);
            Document newer = ordered.get(index);
            Map<String, MetricComparison> metrics =
                    compareMetrics(older, newer, metricDirections);
            comparisons.add(new ProgressiveComparison(
                    older,
                    newer,
                    metrics,
                    overallClassification(metrics)));
        }
        return comparisons;
    }

    private int compareOrder(Document left, Document right) {
        Integer leftOrder = left.getInteger("version_order");
        Integer rightOrder = right.getInteger("version_order");
        if (leftOrder != null && rightOrder != null) {
            int orderComparison = Integer.compare(leftOrder, rightOrder);
            if (orderComparison != 0) {
                return orderComparison;
            }
        }
        int dateComparison = committerInstant(left).compareTo(committerInstant(right));
        if (dateComparison != 0) {
            return dateComparison;
        }
        return left.getString("commit_sha").compareTo(right.getString("commit_sha"));
    }

    private Map<String, MetricComparison> compareMetrics(
            Document older,
            Document newer,
            Map<String, MetricDirection> metricDirections) {
        Map<String, MetricComparison> comparisons = new LinkedHashMap<>();
        metricDirections.forEach((metric, direction) -> {
            Number from = metricValue(older, metric);
            Number to = metricValue(newer, metric);
            if (from == null || to == null) {
                return;
            }
            double delta = to.doubleValue() - from.doubleValue();
            comparisons.put(metric, new MetricComparison(
                    from,
                    to,
                    normalizedNumber(delta),
                    direction,
                    classification(delta, direction)));
        });
        return comparisons;
    }

    private Number metricValue(Document record, String metric) {
        String[] path = metric.contains(".")
                ? metric.split("\\.")
                : new String[]{"sonarqube", metric};
        Object value = record;
        for (String part : path) {
            if (!(value instanceof Document document)) {
                return null;
            }
            value = document.get(part);
        }
        return value instanceof Number number ? number : null;
    }

    private String classification(double delta, MetricDirection direction) {
        if (Double.compare(delta, 0.0) == 0) {
            return "NEUTRAL";
        }
        boolean improved = direction == MetricDirection.LOWER_IS_BETTER
                ? delta < 0
                : delta > 0;
        return improved ? "A_MELHOROU" : "B_PIOROU";
    }

    private String overallClassification(Map<String, MetricComparison> metrics) {
        boolean improved = metrics.values().stream()
                .anyMatch(metric -> "A_MELHOROU".equals(metric.classification()));
        boolean worsened = metrics.values().stream()
                .anyMatch(metric -> "B_PIOROU".equals(metric.classification()));
        if (improved && worsened) {
            return "MIXED";
        }
        if (improved) {
            return "A_MELHOROU";
        }
        if (worsened) {
            return "B_PIOROU";
        }
        return "NEUTRAL";
    }

    private Instant committerInstant(Document document) {
        String value = document.getString("committer_date");
        if (value == null || value.isBlank()) {
            value = document.getString("commit_date");
        }
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("code_analysis_results.committer_date is required");
        }
        return Instant.parse(value);
    }

    private Number normalizedNumber(double value) {
        if (value == Math.rint(value)) {
            return Long.valueOf((long) value);
        }
        return Double.valueOf(value);
    }
}
