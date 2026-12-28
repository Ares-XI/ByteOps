package io.byteops.internal.format;

import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class ModifyAnnotations {
    public static final String MODIFY = "Lio/byteops/modify/Modify;";
    public static final String PROVIDE = "Lio/byteops/modify/Provide;";
    public static final String EXTEND = "Lio/byteops/modify/Extend;";
    public static final String INJECT = "Lio/byteops/modify/Inject;";
    public static final String CONSTRUCTOR = "Lio/byteops/modify/Constructor;";
    public static final String MUTABLE = "Lio/byteops/modify/Mutable;";
    public static final String VISIBLE = "Lio/byteops/modify/Visible;";
    public static final String ARG = "Lio/byteops/modify/Arg;";
    public static final String LOCAL = "Lio/byteops/modify/Local;";
    public static final String METHOD_REFERENCE = "Lio/byteops/modify/util/MethodReference;";
    public static final String INJECT_RESULT = "Lio/byteops/modify/util/InjectResult;";

    private ModifyAnnotations() {}
}
