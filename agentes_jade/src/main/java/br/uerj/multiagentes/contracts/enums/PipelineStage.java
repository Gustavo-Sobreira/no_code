package br.uerj.multiagentes.contracts.enums;

import com.google.gson.annotations.SerializedName;

public enum PipelineStage {
    @SerializedName("GIT")
    GIT,
    @SerializedName("STRATEGY")
    STRATEGY,
    @SerializedName("CODE_ANALYSIS")
    CODE_ANALYSIS,
    @SerializedName("COMPARISON")
    COMPARISON,
    @SerializedName("SENIOR_RISK")
    SENIOR_RISK,
    @SerializedName("SENIOR_CODE")
    SENIOR_CODE,
    @SerializedName("LLM")
    LLM,
    @SerializedName("DONE")
    DONE,
    @SerializedName("FAILED")
    FAILED
}
