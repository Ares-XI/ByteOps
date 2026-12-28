package fixtures;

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
