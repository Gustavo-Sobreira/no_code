package br.uerj.multiagentes.git;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class GitRepositoryPathResolverTest {
    private final GitRepositoryPathResolver resolver =
            new GitRepositoryPathResolver(Path.of("/data/git-repositories"));

    @Test
    void resolvesHttpsRepository() {
        assertEquals(
                Path.of("/data/git-repositories/owner_project"),
                resolver.resolve("https://github.com/owner/project.git"));
    }

    @Test
    void resolvesScpStyleRepository() {
        assertEquals(
                Path.of("/data/git-repositories/owner_project"),
                resolver.resolve("git@github.com:owner/project.git"));
    }
}
