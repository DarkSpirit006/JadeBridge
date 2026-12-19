package com.darkspirit69.jadebridge.session;

/** Immutable-at-establishment view of configurable per-session request limits. */
public interface SessionSettings {
    int blockRequestLimit();

    int entityRequestLimit();
}
