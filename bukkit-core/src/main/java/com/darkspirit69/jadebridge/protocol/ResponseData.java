package com.darkspirit69.jadebridge.protocol;

import com.darkspirit69.jadebridge.ResourceId;

/** Neutral response sink implemented by a native NBT/codec adapter. */
public interface ResponseData {
    boolean clientBoolean(String key, boolean fallback);

    void putInt(String key, int value);

    void putBoolean(String key, boolean value);

    void putStream(ResourceId uid, byte[] bytes);

    byte[] encodeTrimmed();
}
