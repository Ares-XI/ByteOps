package fixtures;

public class ConstructorSuper {
    private final int base;

    protected ConstructorSuper(int base) {
        this.base = base;
    }

    public int base() {
        return base;
    }
}
