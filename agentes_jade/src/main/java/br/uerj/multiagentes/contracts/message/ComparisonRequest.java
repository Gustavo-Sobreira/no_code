package br.uerj.multiagentes.contracts.message;

import br.uerj.multiagentes.contracts.enums.MetricDirection;
import com.google.gson.annotations.SerializedName;
import java.util.Map;

public record ComparisonRequest(
        @SerializedName("run_id") String runId,
        String ordering,
        @SerializedName("metric_directions") Map<String, MetricDirection> metricDirections) {
}
