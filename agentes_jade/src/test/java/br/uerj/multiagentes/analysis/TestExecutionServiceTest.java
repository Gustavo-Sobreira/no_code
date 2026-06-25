package br.uerj.multiagentes.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.uerj.multiagentes.git.CommandResult;
import br.uerj.multiagentes.git.CommandRunner;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TestExecutionServiceTest {
    @TempDir
    Path repository;

    @Test
    void detectsButDoesNotExecuteWhenDisabled() throws Exception {
        Files.writeString(repository.resolve("pom.xml"), "<project/>");
        RecordingRunner runner = new RecordingRunner(new CommandResult(0, "ok"));
        TestExecutionService service =
                new TestExecutionService(new TestCommandDetector(), runner, false);

        TestExecutionResult result = service.execute(repository);

        assertTrue(result.detected());
        assertFalse(result.enabled());
        assertFalse(result.executed());
        assertFalse(runner.called);
    }

    @Test
    void executesDetectedCommandWhenEnabled() throws Exception {
        Files.writeString(repository.resolve("pom.xml"), "<project/>");
        RecordingRunner runner = new RecordingRunner(new CommandResult(0, "tests passed"));
        TestExecutionService service =
                new TestExecutionService(new TestCommandDetector(), runner, true);

        TestExecutionResult result = service.execute(repository);

        assertTrue(result.executed());
        assertEquals(1, result.successes());
        assertEquals(0, result.errors());
        assertEquals(List.of("mvn", "test"), runner.command);
        assertEquals(repository, runner.directory);
    }

    private static final class RecordingRunner implements CommandRunner {
        private final CommandResult result;
        private boolean called;
        private Path directory;
        private List<String> command;

        private RecordingRunner(CommandResult result) {
            this.result = result;
        }

        @Override
        public CommandResult run(List<String> command) {
            throw new AssertionError("Expected directory-aware execution");
        }

        @Override
        public CommandResult runInDirectory(Path directory, List<String> command) {
            called = true;
            this.directory = directory;
            this.command = List.copyOf(command);
            return result;
        }
    }
}
