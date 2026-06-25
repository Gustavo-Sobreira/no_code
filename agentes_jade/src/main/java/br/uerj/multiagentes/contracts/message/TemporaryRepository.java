package br.uerj.multiagentes.contracts.message;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public record TemporaryRepository(
        @SerializedName("temporary_repository_id") String temporaryRepositoryId,
        @SerializedName("temporary_repository_path") String temporaryRepositoryPath,
        String version,
        @SerializedName("commit_sha") String commitSha,
        @SerializedName("short_sha") String shortSha,
        @SerializedName("author_date") String authorDate,
        @SerializedName("committer_date") String committerDate,
        @SerializedName("version_order") int versionOrder,
        @SerializedName("changed_files") List<String> changedFiles) {
}
