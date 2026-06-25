package br.uerj.multiagentes.comparison;

import br.uerj.multiagentes.contracts.enums.MetricDirection;

public record MetricComparison(
        Number from,
        Number to,
        Number delta,
        MetricDirection direction,
        String classification) {
}
