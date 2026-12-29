package fixtures;

import io.byteops.modify.Modify;
import io.byteops.modify.Provide;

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
