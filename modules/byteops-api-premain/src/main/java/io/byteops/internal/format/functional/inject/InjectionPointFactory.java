package io.byteops.internal.format.functional.inject;

import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.format.functional.inject.point.BinaryInjectionPoint;
import io.byteops.internal.format.functional.inject.point.GetInjectionPoint;
import io.byteops.internal.format.functional.inject.point.HeadInjectionPoint;
import io.byteops.internal.format.functional.inject.point.InjectionPoint;
import io.byteops.internal.format.functional.inject.point.InvokeInjectionPoint;
import io.byteops.internal.format.functional.inject.point.JumpInjectionPoint;
import io.byteops.internal.format.functional.inject.point.NewInjectionPoint;
import io.byteops.internal.format.functional.inject.point.PutInjectionPoint;
import io.byteops.internal.format.functional.inject.point.ReturnInjectionPoint;
import io.byteops.internal.format.functional.inject.point.ThrowInjectionPoint;
import io.byteops.modify.util.At;

final class InjectionPointFactory {
    private static final InjectionPoint HEAD = new HeadInjectionPoint();
    private static final InjectionPoint RETURN = new ReturnInjectionPoint();
    private static final InjectionPoint INVOKE = new InvokeInjectionPoint();
    private static final InjectionPoint BINARY = new BinaryInjectionPoint();
    private static final InjectionPoint JUMP = new JumpInjectionPoint();
    private static final InjectionPoint NEW = new NewInjectionPoint();
    private static final InjectionPoint GET = new GetInjectionPoint();
    private static final InjectionPoint PUT = new PutInjectionPoint();
    private static final InjectionPoint THROW = new ThrowInjectionPoint();

    private InjectionPointFactory() {
    }

    static InjectionPoint create(At at) {
        if (at == null) throw new ModifyFormatException("inject point is null");
        switch (at) {
            case HEAD:
                return HEAD;
            case RETURN:
                return RETURN;
            case INVOKE:
                return INVOKE;
            case BINARY:
                return BINARY;
            case JUMP:
                return JUMP;
            case NEW:
                return NEW;
            case GET:
                return GET;
            case PUT:
                return PUT;
            case THROW:
                return THROW;
            default:
                throw new ModifyFormatException("unsupported inject point: " + at);
        }
    }
}
