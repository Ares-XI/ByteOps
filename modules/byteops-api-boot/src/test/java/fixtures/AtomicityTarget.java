package fixtures;

/**
 * Target class for transformer-level tests: it must live outside the {@code io/byteops/} prefix,
 * which the transformer never touches.
 */
public class AtomicityTarget {
    public int value() {
        return 7;
    }
}
