package com.darkspirit69.jadebridge.protocol;

/** Lossless neutral form of native Vec3 hit coordinates; each era encoder chooses its own wire precision. */
public record NeutralHitVector(double x, double y, double z) {
    public NeutralHitVector {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Hit vector coordinates must be finite");
        }
    }
}
