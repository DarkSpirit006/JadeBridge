package com.darkspirit69.jadebridge.shearable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ShearableStateTest {
    @Test
    void replacementIsCopiedAtomicAndVersionedAndInvalidationIsInstanceScoped() {
        ShearableState first = new ShearableState();
        ShearableState second = new ShearableState();
        assertFalse(first.snapshot().valid());
        List<Integer> mutable = new ArrayList<>(List.of(0, 300));
        var snapshot = first.replace(mutable);
        mutable.clear();
        assertEquals(List.of(0, 300), snapshot.blockIds());
        assertTrue(snapshot.valid());
        assertEquals(1L, snapshot.generation());
        assertFalse(second.snapshot().valid());
        first.invalidate();
        assertFalse(first.snapshot().valid());
        assertEquals(2L, first.snapshot().generation());
        assertThrows(IllegalArgumentException.class, () -> first.replace(List.of()));
        assertThrows(IllegalArgumentException.class, () -> first.replace(java.util.Arrays.asList(0, null)));
    }
}
