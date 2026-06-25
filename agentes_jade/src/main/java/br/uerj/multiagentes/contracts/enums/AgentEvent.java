package br.uerj.multiagentes.contracts.enums;

import com.google.gson.annotations.SerializedName;

public enum AgentEvent {
    @SerializedName("RECEIVED")
    RECEIVED,
    @SerializedName("STARTED")
    STARTED,
    @SerializedName("DONE")
    DONE,
    @SerializedName("FAILED")
    FAILED,
    @SerializedName("SENT")
    SENT
}
