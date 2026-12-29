package fixtures;

public class ConstructorSuperTarget extends ConstructorSuper {
    private ConstructorSuperTarget() {
        super(0);
    }

    public int value() {
        return base();
    }
}
