package fixtures;

/**
 * Package-private outer class with a private nested class, used to check {@code @Visible} on a
 * nested class.
 */
class PrivateNestedFixture {
    private static class Hidden {
        int value() {
            return 7;
        }
    }
}
