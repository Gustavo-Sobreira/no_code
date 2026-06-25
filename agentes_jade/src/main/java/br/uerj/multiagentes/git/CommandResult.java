package br.uerj.multiagentes.git;

public record CommandResult(int exitCode, String output) {
    public boolean successful() {
        return exitCode == 0;
    }
}
