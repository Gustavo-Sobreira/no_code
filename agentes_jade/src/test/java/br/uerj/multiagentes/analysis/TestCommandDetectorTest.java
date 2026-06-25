package br.uerj.multiagentes.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TestCommandDetectorTest {
    @TempDir
    Path repository;

    private final TestCommandDetector detector = new TestCommandDetector();

    @Test
    void detectsPnpmWhenPackageTestAndLockFileExist() throws Exception {
        Files.writeString(repository.resolve("package.json"), """
                {"scripts":{"test":"vitest"}}
                """);
        Files.createFile(repository.resolve("pnpm-lock.yaml"));

        DetectedTestCommand command = detector.detect(repository).orElseThrow();

        assertEquals("pnpm test", command.displayCommand());
    }

    @Test
    void detectsMavenProject() throws Exception {
        Files.writeString(repository.resolve("pom.xml"), "<project/>");

        assertEquals("mvn test", detector.detect(repository).orElseThrow().displayCommand());
    }

    @Test
    void returnsEmptyWhenNoSupportedTestFilesExist() throws Exception {
        assertTrue(detector.detect(repository).isEmpty());
    }
}
