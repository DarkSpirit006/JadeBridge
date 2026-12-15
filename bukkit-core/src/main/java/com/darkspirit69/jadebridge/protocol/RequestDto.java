package com.darkspirit69.jadebridge.protocol;

import java.util.List;
import java.util.UUID;

/** Immutable transport-neutral request view produced by an exact native adapter. */
public interface RequestDto {
    UUID playerId();

    boolean showDetails();

    /** Sequential manifest wire IDs requested by the client, already bounds-checked by the adapter. */
    List<Integer> providerWireIds();
}
