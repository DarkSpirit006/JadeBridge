package com.darkspirit69.jadebridge.protocol;

import java.util.Objects;

/** JDK-only value form of a block hit; adapters retain responsibility for exact era decoding. */
public record NeutralBlockHit(
        int x,
        int y,
        int z,
        Face face,
        NeutralHitVector hitVector,
        boolean inside,
        boolean worldBorder) {
    public NeutralBlockHit {
        Objects.requireNonNull(face, "face");
        Objects.requireNonNull(hitVector, "hitVector");
    }

    public enum Face {
        DOWN,
        UP,
        NORTH,
        SOUTH,
        WEST,
        EAST
    }
}
