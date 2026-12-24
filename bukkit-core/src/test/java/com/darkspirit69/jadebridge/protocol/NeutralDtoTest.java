package com.darkspirit69.jadebridge.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class NeutralDtoTest {
    @Test
    void hitDtosRetainDoublePrecisionAndRejectNonFiniteCoordinates() {
        NeutralHitVector vector = new NeutralHitVector(-5.25d, 64.125d, 300.999999d);
        NeutralBlockHit hit = new NeutralBlockHit(
                -5, 64, 300, NeutralBlockHit.Face.UP, vector, true, false);
        assertEquals(vector, hit.hitVector());
        assertEquals(300.999999d, hit.hitVector().z());
        assertThrows(IllegalArgumentException.class,
                () -> new NeutralHitVector(Double.NaN, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new NeutralHitVector(0, Double.POSITIVE_INFINITY, 0));
    }
}
