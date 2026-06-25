package br.uerj.multiagentes.analysis;

import br.uerj.multiagentes.git.CommandResult;
import br.uerj.multiagentes.git.CommandRunner;
import java.nio.file.Path;
import java.util.Optional;

public final class TestExecutionService {
    private static final int OUTPUT_LIMIT = 4000;

    private final TestCommandDetector detector;
    private final CommandRunner commandRunner;
    private final boolean enabled;

    public TestExecutionService(
            TestCommandDetector detector,
            CommandRunner commandRunner,
            boolean enabled) {
        this.detector = detector;
        this.commandRunner = commandRunner;
        this.enabled = enabled;
    }

    public TestExecutionResult execute(Path repository) throws Exception {
        Optional<DetectedTestCommand> detected = detector.detect(repository);
        if (detected.isEmpty()) {
            return new TestExecutionResult(false, enabled, null, false, 0, 0, null, null);
        }
        DetectedTestCommand testCommand = detected.get();
        if (!enabled) {
            return new TestExecutionResult(
                    true, false, testCommand.displayCommand(), false, 0, 0, null, null);
        }

        java.util.ArrayList<String> command = new java.util.ArrayList<>(testCommand.command());
        CommandResult result = commandRunner.runInDirectory(repository, command);
        boolean successful = result.successful();
        return new TestExecutionResult(
                true,
                true,
                testCommand.displayCommand(),
                true,
                successful ? 1 : 0,
                successful ? 0 : 1,
                result.exitCode(),
                summarize(result.output()));
    }

    private String summarize(String output) {
        if (output == null || output.isBlank()) {
            return "";
        }
        return output.length() <= OUTPUT_LIMIT
                ? output
                : output.substring(output.length() - OUTPUT_LIMIT);
    }
}
