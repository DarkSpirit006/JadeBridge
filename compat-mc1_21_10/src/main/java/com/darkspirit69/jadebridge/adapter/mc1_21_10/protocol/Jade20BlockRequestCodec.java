package com.darkspirit69.jadebridge.adapter.mc1_21_10.protocol;

/**
 * Decoder for Jade 20.1.0 BlockAccessorImpl.SyncData and RequestBlockPacket.CODEC.
 * Verified at fabric-20.1.0 (2c68077629d3d3262741932587c3466d184ead23):
 * BlockAccessorImpl.java:248-267 and RequestBlockPacket.java:20-32.
 * The implementation is one physical source shared with the 1.21.9 module (compiled
 * here against this module's server API; verifySharedAdapterParity enforces
 * byte-identical output; this subclass preserves the mc1_21_10 protocol-package
 * identity for tests.
 */

public class Jade20BlockRequestCodec
        extends com.darkspirit69.jadebridge.adapter.mc1_21_9.protocol.Jade20BlockRequestCodec {
}
