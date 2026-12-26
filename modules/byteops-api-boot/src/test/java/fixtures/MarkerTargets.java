package fixtures;

/**
 * Target for marker tests: final and non-final fields, a synchronized and a plain method.
 */
public class MarkerTargets {
    private static final int CONSTANT = 42;

    private final int finalField = 0;

    private int plainField;

    public synchronized int synchronizedMethod() {
        return finalField;
    }

    public int plainMethod() {
        return plainField + CONSTANT;
    }
}
