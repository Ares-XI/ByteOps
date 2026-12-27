package fixtures;

/**
 * Target for constructor tests: hidden constructors and a private field.
 */
public class ConstructorTarget {
    private int value;

    private ConstructorTarget() {
        this.value = 1;
    }

    protected ConstructorTarget(long value) {
        this.value = (int) value;
    }

    public int value() {
        return value;
    }
}
