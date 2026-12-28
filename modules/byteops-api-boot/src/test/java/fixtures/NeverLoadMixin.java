package fixtures;

import io.byteops.modify.Modify;
import io.byteops.modify.Provide;

/**
 * Fixture that explodes when it is loaded: the parser must read its annotations from bytecode without
 * initializing it. Never reference this class from production code or from tests other than the parser test.
 */
@Modify(MarkerTargets.class)
public abstract class NeverLoadMixin {
    static {
        if (Boolean.TRUE) throw new IllegalStateException("modify class must not be loaded while parsing");
    }

    @Provide
    private int privateField;

    @Provide
    protected int protectedField;
}
