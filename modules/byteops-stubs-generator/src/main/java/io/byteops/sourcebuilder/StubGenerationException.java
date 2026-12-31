package io.byteops.sourcebuilder;

/**
 * Failure of the stub generation pipeline that maps to a specific CLI exit code
 * (see the {@code EXIT_*} constants of {@link StubGenerator}).
 */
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

    /** CLI exit code the generator returns for this failure. */
    public int exitCode() {
        return exitCode;
    }
}
