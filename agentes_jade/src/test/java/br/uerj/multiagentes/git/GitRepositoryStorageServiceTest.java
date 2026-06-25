package br.uerj.multiagentes.git;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GitRepositoryStorageServiceTest {
    @TempDir
    Path tempDirectory;

    @Test
    void clonesRepositoryWhenItDoesNotExist() throws Exception {
        RecordingCommandRunner runner = metadataRunner();
        GitRepositoryStorageService service = service(runner);

        GitStorageOutcome outcome = service.store("https://github.com/owner/project.git");

        assertEquals("clone", outcome.storageAction());
        assertEquals("main", outcome.defaultBranch());
        assertEquals("abc123", outcome.headCommitSha());
        assertEquals(
                List.of(
                        "git", "clone", "https://github.com/owner/project.git",
                        tempDirectory.resolve("owner_project").toString()),
                runner.commands.get(0));
    }

    @Test
    void fetchesRepositoryWhenCloneAlreadyExists() throws Exception {
        Files.createDirectories(tempDirectory.resolve("owner_project/.git"));
        RecordingCommandRunner runner = metadataRunner();
        GitRepositoryStorageService service = service(runner);

        GitStorageOutcome outcome = service.store("https://github.com/owner/project.git");

        assertEquals("fetch", outcome.storageAction());
        assertEquals(
                List.of(
                        "git", "-C", tempDirectory.resolve("owner_project").toString(),
                        "fetch", "--all", "--tags", "--prune"),
                runner.commands.get(0));
    }

    private GitRepositoryStorageService service(CommandRunner runner) {
        return new GitRepositoryStorageService(
                new GitRepositoryPathResolver(tempDirectory),
                runner);
    }

    private RecordingCommandRunner metadataRunner() {
        return new RecordingCommandRunner(List.of(
                new CommandResult(0, ""),
                new CommandResult(0, "abc123"),
                new CommandResult(0, "origin/main")));
    }

    private static final class RecordingCommandRunner implements CommandRunner {
        private final List<CommandResult> results;
        private final List<List<String>> commands = new ArrayList<>();
        private int resultIndex;

        private RecordingCommandRunner(List<CommandResult> results) {
            this.results = results;
        }

        @Override
        public CommandResult run(List<String> command) throws IOException {
            commands.add(List.copyOf(command));
            return results.get(resultIndex++);
        }
    }
}
