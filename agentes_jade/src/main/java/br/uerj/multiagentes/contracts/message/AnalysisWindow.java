package br.uerj.multiagentes.contracts.message;

import br.uerj.multiagentes.contracts.enums.VersioningStrategy;
import com.google.gson.annotations.SerializedName;

public record AnalysisWindow(
        String type,
        int value,
        @SerializedName("version_preference") VersioningStrategy versionPreference) {
}
