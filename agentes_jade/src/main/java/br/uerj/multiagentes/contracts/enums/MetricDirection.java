package br.uerj.multiagentes.contracts.enums;

import com.google.gson.annotations.SerializedName;

public enum MetricDirection {
    @SerializedName("lower_is_better")
    LOWER_IS_BETTER,
    @SerializedName("higher_is_better")
    HIGHER_IS_BETTER
}
