package io.byteops.premainapi;

import fixtures.MarkerTargets;
import fixtures.NeverLoadMixin;
import fixtures.ParserMixin;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.format.ModifyClass;
import io.byteops.modify.Modify;
import io.byteops.modify.Provide;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AsmClassParserTest {
    @Test
    void parsesModifyClassFromBytecode() throws Exception {
        ModifyClass parsed = AsmClassParser.parse(readClassBytes(ParserMixin.class));

        assertEquals("fixtures/ParserMixin", parsed.getModifyClassName());
        assertEquals("fixtures/MarkerTargets", parsed.getTarget().internalName());
        assertEquals(2, parsed.getProvideFields().length);
        assertEquals(1, parsed.getExtendMethods().length);
        assertEquals("extended", parsed.getExtendMethods()[0].methodInfo().name());
        assertEquals(2, parsed.getInjectors().length);
        assertEquals("plainMethod", parsed.getInjectors()[0].injectData().method());
        assertEquals(3, parsed.getInjectors()[0].getPriority());
        assertFalse(parsed.getMarkers().isEmpty());
    }

    @Test
    void parsesClassWithoutLoadingIt() throws Exception {
        ModifyClass parsed = AsmClassParser.parse(readClassBytes(NeverLoadMixin.class));

        assertEquals("fixtures/NeverLoadMixin", parsed.getModifyClassName());
        assertEquals(2, parsed.getProvideFields().length);
        assertNotNull(parsed.getTarget());
        assertThrows(Throwable.class, () -> Class.forName(NeverLoadMixin.class.getName()));
    }

    @Test
    void reportsInvalidModifyClass() throws Exception {
        ModifyFormatException error = assertThrows(ModifyFormatException.class,
                () -> AsmClassParser.parse(readClassBytes(NotAbstractMixin.class)));
        assertTrue(error.getMessage().contains("must be abstract"), error.getMessage());

        error = assertThrows(ModifyFormatException.class,
                () -> AsmClassParser.parse(readClassBytes(NoModifyAnnotation.class)));
        assertTrue(error.getMessage().contains("@Modify"), error.getMessage());
    }

    @Test
    void reportsInvalidMembers() throws Exception {
        ModifyFormatException error = assertThrows(ModifyFormatException.class,
                () -> AsmClassParser.parse(readClassBytes(InvalidMemberMixin.class)));
        assertTrue(error.getMessage().contains("not found in target"), error.getMessage());
        assertTrue(error.getMessage().contains("InvalidMemberMixin"), error.getMessage());
    }

    @Test
    void rejectsEmptyBytecode() {
        assertThrows(ModifyFormatException.class, () -> AsmClassParser.parse(null));
        assertThrows(ModifyFormatException.class, () -> AsmClassParser.parse(new byte[0]));
    }

    private static byte[] readClassBytes(Class<?> type) throws Exception {
        String path = type.getName().replace('.', '/') + ".class";
        try (InputStream input = type.getClassLoader().getResourceAsStream(path)) {
            assertNotNull(input, path);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            return output.toByteArray();
        }
    }

    @SuppressWarnings("unused")
    public static class NotAbstractMixin {
    }

    @SuppressWarnings("unused")
    public abstract static class NoModifyAnnotation {
    }

    @Modify(MarkerTargets.class)
    public abstract static class InvalidMemberMixin {
        @Provide
        public int missingInTarget;
    }
}
