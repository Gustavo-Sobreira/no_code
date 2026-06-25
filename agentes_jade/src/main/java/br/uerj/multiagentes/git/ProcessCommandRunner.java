package br.uerj.multiagentes.git;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

public final class ProcessCommandRunner implements CommandRunner {
    @Override
    public CommandResult run(List<String> command) throws IOException, InterruptedException {
        return run(null, command);
    }

    @Override
    public CommandResult runInDirectory(Path directory, List<String> command)
            throws IOException, InterruptedException {
        return run(directory, command);
    }

    private CommandResult run(Path directory, List<String> command)
            throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
        if (directory != null) {
            builder.directory(directory.toFile());
        }
        Process process = builder
                .redirectErrorStream(true)
                .start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        return new CommandResult(process.waitFor(), output.trim());
    }
}
