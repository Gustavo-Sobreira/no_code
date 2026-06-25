package br.uerj.multiagentes.contracts.enums;

import com.google.gson.annotations.SerializedName;

public enum AgentStatus {
    @SerializedName("pending")
    PENDING,
    @SerializedName("running")
    RUNNING,
    @SerializedName("done")
    DONE,
    @SerializedName("failed")
    FAILED
}
