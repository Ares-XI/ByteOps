package fixtures;

import io.byteops.modify.Arg;
import io.byteops.modify.Extend;
import io.byteops.modify.Inject;
import io.byteops.modify.Local;
import io.byteops.modify.Modify;
import io.byteops.modify.Mutable;
import io.byteops.modify.Provide;
import io.byteops.modify.Visible;
import io.byteops.modify.util.At;
import io.byteops.modify.util.InjectResult;
import io.byteops.modify.util.MethodReference;

/**
 * Fixture for ASM parsing tests: carries annotations on the class, fields, methods and parameters.
 * It is never transformed, only read from its class file.
 */
@Modify(MarkerTargets.class)
@Visible
public abstract class ParserMixin extends MarkerTargets {
    @Provide
    @Mutable
    private int privateField;

    @Provide
    protected int protectedField;

    @Extend
    public void extended() {
    }

    @Inject(method = @MethodReference(method = "plainMethod", result = int.class), at = At.RETURN, priority = 3, index = 1)
    private static InjectResult<Void> hook(@Arg(0) MarkerTargets self, @Local(0) int local) {
        return InjectResult.pass();
    }

    @Inject(method = @MethodReference(method = "plainMethod"), at = At.HEAD)
    private static InjectResult<Void> defaults(@Arg(0) MarkerTargets self) {
        return InjectResult.pass();
    }
}
