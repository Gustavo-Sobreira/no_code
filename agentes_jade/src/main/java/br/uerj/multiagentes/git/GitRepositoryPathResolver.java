package br.uerj.multiagentes.git;

import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class GitRepositoryPathResolver {
    private final Path storageRoot;

    public GitRepositoryPathResolver(Path storageRoot) {
        this.storageRoot = storageRoot.toAbsolutePath().normalize();
    }

    public Path resolve(String repositoryUrl) {
        String path = repositoryPath(repositoryUrl);
        String[] rawParts = path.split("/");
        List<String> parts = new ArrayList<>();
        for (String rawPart : rawParts) {
            String sanitized = sanitize(rawPart);
            if (!sanitized.isBlank()) {
                parts.add(sanitized);
            }
        }
        if (parts.isEmpty()) {
            throw new IllegalArgumentException("repository_url does not contain a repository name");
        }

        String project = stripGitSuffix(parts.get(parts.size() - 1));
        String owner = parts.size() > 1 ? parts.get(parts.size() - 2) : "repository";
        Path resolved = storageRoot.resolve(owner + "_" + project).normalize();
        if (!resolved.startsWith(storageRoot)) {
            throw new IllegalArgumentException("repository path escapes storage root");
        }
        return resolved;
    }

    private String repositoryPath(String repositoryUrl) {
        if (repositoryUrl == null || repositoryUrl.isBlank()) {
            throw new IllegalArgumentException("repository_url must not be blank");
        }
        String value = repositoryUrl.trim();
        if (value.matches("^[^/@:]+@[^:]+:.+")) {
            return value.substring(value.indexOf(':') + 1);
        }
        try {
            URI uri = URI.create(value);
            return uri.getPath() == null ? value : uri.getPath();
        } catch (IllegalArgumentException ignored) {
            return value;
        }
    }

    private String stripGitSuffix(String value) {
        return value.endsWith(".git") ? value.substring(0, value.length() - 4) : value;
    }

    private String sanitize(String value) {
        return value.replaceAll("[^A-Za-z0-9._-]", "_")
                .replaceAll("_+", "_")
                .replaceAll("^[._-]+|[._-]+$", "");
    }
}
