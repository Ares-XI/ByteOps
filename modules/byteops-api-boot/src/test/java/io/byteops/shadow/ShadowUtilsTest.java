package io.byteops.shadow;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ShadowUtilsTest {
    @Test
    void picksX64ForIntel64() {
        assertEquals("x64", ShadowUtils.nativeArch("amd64", "64"));
        assertEquals("x64", ShadowUtils.nativeArch("x86_64", "64"));
        assertEquals("x64", ShadowUtils.nativeArch("AMD64", "64"));
    }

    @Test
    void picksX86ForIntel32() {
        assertEquals("x86", ShadowUtils.nativeArch("x86", "32"));
        assertEquals("x86", ShadowUtils.nativeArch("i386", "32"));
        assertEquals("x86", ShadowUtils.nativeArch("i686", "32"));
    }

    @Test
    void rejectsUnsupportedArchitectures() {
        assertNull(ShadowUtils.nativeArch("aarch64", "64"));
        assertNull(ShadowUtils.nativeArch("arm64", "64"));
        assertNull(ShadowUtils.nativeArch("ppc64le", "64"));
        assertNull(ShadowUtils.nativeArch(null, "64"));
    }
}
