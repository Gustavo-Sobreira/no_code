package br.uerj.multiagentes.contracts.enums;

import com.google.gson.annotations.SerializedName;

public enum VersioningStrategy {
    @SerializedName("major")
    MAJOR,
    @SerializedName("minor")
    MINOR
}
