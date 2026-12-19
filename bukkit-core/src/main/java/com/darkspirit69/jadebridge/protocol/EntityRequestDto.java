package com.darkspirit69.jadebridge.protocol;

/** Neutral entity-request DTO; era-specific hit/NBT payloads remain behind the adapter boundary. */
public interface EntityRequestDto extends RequestDto {
    int entityId();

    int partIndex();

    NeutralHitVector hitVector();
}
