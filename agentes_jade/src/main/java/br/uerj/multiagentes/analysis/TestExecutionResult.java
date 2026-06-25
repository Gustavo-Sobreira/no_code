package br.uerj.multiagentes.analysis;

public record TestExecutionResult(
        boolean detected,
        boolean enabled,
        String testCommandDetected,
        boolean executed,
        int successes,
        int errors,
        Integer exitCode,
        String outputSummary) {
}
