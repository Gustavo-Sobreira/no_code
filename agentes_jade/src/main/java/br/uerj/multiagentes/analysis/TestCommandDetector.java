package br.uerj.multiagentes.analysis;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public final class TestCommandDetector {
    public Optional<DetectedTestCommand> detect(Path repository) throws IOException {
        Path packageJson = repository.resolve("package.json");
        if (Files.isRegularFile(packageJson) && hasNpmTestScript(packageJson)) {
            if (Files.exists(repository.resolve("pnpm-lock.yaml"))) {
                return command("pnpm test", "pnpm", "test");
            }
            if (Files.exists(repository.resolve("yarn.lock"))) {
                return command("yarn test", "yarn", "test");
            }
            return command("npm test", "npm", "test");
        }
        if (Files.isRegularFile(repository.resolve("pom.xml"))) {
            return command("mvn test", "mvn", "test");
        }
        if (Files.isRegularFile(repository.resolve("gradlew"))) {
            return command("./gradlew test", "./gradlew", "test");
        }
        if (Files.isRegularFile(repository.resolve("build.gradle"))
                || Files.isRegularFile(repository.resolve("build.gradle.kts"))) {
            return command("gradle test", "gradle", "test");
        }
        if (Files.isRegularFile(repository.resolve("composer.json"))) {
            return command("composer test", "composer", "test");
        }
        if (Files.isRegularFile(repository.resolve("phpunit.xml"))
                || Files.isRegularFile(repository.resolve("phpunit.xml.dist"))) {
            return command("phpunit", "phpunit");
        }
        return Optional.empty();
    }

    private boolean hasNpmTestScript(Path packageJson) throws IOException {
        JsonObject root = JsonParser.parseString(Files.readString(packageJson)).getAsJsonObject();
        return root.has("scripts")
                && root.get("scripts").isJsonObject()
                && root.getAsJsonObject("scripts").has("test");
    }

    private Optional<DetectedTestCommand> command(String display, String... command) {
        return Optional.of(new DetectedTestCommand(display, List.of(command)));
    }
}
