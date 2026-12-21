package com.ugcs.geohammer.service.script;

public class CommandExecutionException extends RuntimeException {

    private final int exitCode;

    public CommandExecutionException(int exitCode) {
        super("Process failed with exit code " + exitCode);
        this.exitCode = exitCode;
    }

    public int getExitCode() {
        return exitCode;
    }
}
