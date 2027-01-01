package io.byteops.sourcebuilder;

public class StubGenerationException extends RuntimeException {
    private final int exitCode;

    public StubGenerationException(int exitCode, String message) {
        super(message);
        this.exitCode = exitCode;
    }

    public StubGenerationException(int exitCode, String message, Throwable cause) {
        super(message, cause);
        this.exitCode = exitCode;
    }

    public int exitCode() {
        return exitCode;
    }
}
