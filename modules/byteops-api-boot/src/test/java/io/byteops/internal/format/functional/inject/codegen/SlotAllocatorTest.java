package io.byteops.internal.format.functional.inject.codegen;

import io.byteops.internal.exceptions.ModifyInternalException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlotAllocatorTest {
    @Test
    void handsOutSequentialBlocks() {
        SlotAllocator allocator = new SlotAllocator("fixtures/Target.run()V", 3);
        assertEquals(3, allocator.allocate(2));
        assertEquals(5, allocator.allocate(4));
        assertEquals(9, allocator.nextFree());
    }

    @Test
    void zeroSizedRequestDoesNotMoveCursor() {
        SlotAllocator allocator = new SlotAllocator("fixtures/Target.run()V", 7);
        assertEquals(7, allocator.allocate(0));
        assertEquals(7, allocator.nextFree());
    }

    @Test
    void allocationExactlyAtLimitIsAllowed() {
        SlotAllocator allocator = new SlotAllocator("fixtures/Target.run()V", SlotAllocator.MAX_LOCALS - 2);
        assertEquals(SlotAllocator.MAX_LOCALS - 2, allocator.allocate(2));
        assertEquals(SlotAllocator.MAX_LOCALS, allocator.nextFree());
    }

    @Test
    void allocationAboveLimitIsRejected() {
        SlotAllocator allocator = new SlotAllocator("fixtures/Target.run()V", SlotAllocator.MAX_LOCALS - 2);
        allocator.allocate(2);
        ModifyInternalException error = assertThrows(ModifyInternalException.class, () -> allocator.allocate(1));
        assertTrue(error.getMessage().contains("65535"), error.getMessage());
        assertEquals(SlotAllocator.MAX_LOCALS, allocator.nextFree());
    }

    @Test
    void oversizedRequestDoesNotOverflowIntMath() {
        SlotAllocator allocator = new SlotAllocator("fixtures/Target.run()V", 1);
        assertThrows(ModifyInternalException.class, () -> allocator.allocate(Integer.MAX_VALUE));
        assertEquals(1, allocator.nextFree());
    }
}
