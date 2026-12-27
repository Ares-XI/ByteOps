package fixtures;

/**
 * Target whose superclass has a constructor with an argument.
 */
public class ConstructorSuperTarget extends ConstructorSuper {
    private ConstructorSuperTarget() {
        super(0);
    }

    public int value() {
        return base();
    }
}
