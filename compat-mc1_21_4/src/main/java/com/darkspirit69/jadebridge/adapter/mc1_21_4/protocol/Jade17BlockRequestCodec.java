package com.darkspirit69.jadebridge.adapter.mc1_21_4.protocol;

/** Decoder for Jade 17.2.2 BlockAccessorImpl.SyncData and RequestBlockPacket.CODEC.
 * The implementation is one physical source shared with the 1.21.6 module (compiled
 * here against this module's server API; verifySharedAdapterParity enforces
 * byte-identical output; this subclass preserves the mc1_21_4 protocol-package
 * identity for tests.
 */

public class Jade17BlockRequestCodec
        extends com.darkspirit69.jadebridge.adapter.mc1_21_6.protocol.Jade19BlockRequestCodec {
}
