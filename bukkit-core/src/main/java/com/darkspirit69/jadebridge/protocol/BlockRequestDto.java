package com.darkspirit69.jadebridge.protocol;

/** Neutral block-request DTO; pick-block stacks and request NBT stay in the native era adapter. */
public interface BlockRequestDto extends RequestDto {
    NeutralBlockHit hit();
}
