package br.uerj.multiagentes.git;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

public interface CommandRunner {
    CommandResult run(List<String> command) throws IOException, InterruptedException;

    default CommandResult runInDirectory(Path directory, List<String> command)
            throws IOException, InterruptedException {
        return run(command);
    }
}
