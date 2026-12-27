package fixtures;

/**
 * Target for marker tests: final, private and plain members.
 */
public class MarkerTargets {
    private static final int CONSTANT = 42;

    private final int finalField = 0;

    private int privateField;

    private final int privateFinalField = 0;

    public int plainMethod() {
        return privateField + CONSTANT;
    }

    public final int finalMethod() {
        return finalField;
    }

    private int privateMethod() {
        return privateField + privateFinalField;
    }
}

