package fixtures;

/**
 * Superclass with a constructor that takes an argument: {@code @Constructor} keeps the {@code super(...)}
 * call valid only when the modify class shares this superclass with the target.
 */
public class ConstructorSuper {
    private final int base;

    protected ConstructorSuper(int base) {
        this.base = base;
    }

    public int base() {
        return base;
    }
}
