package com.darkspirit69.jadebridge.adapter.mc1_21_1.protocol;

/** Encodes Jade 15.11.1 ReceiveDataPacket data for the implemented entity providers.
 * The implementation is one physical source shared with the 1.21.6 module (compiled
 * here against this module's server API; verifySharedAdapterParity enforces
 * byte-identical output; this subclass preserves the mc1_21_1 protocol-package
 * identity for tests.
 */

public class Jade15EntityResponseCodec
        extends com.darkspirit69.jadebridge.adapter.mc1_21_6.protocol.Jade19EntityResponseCodec {
}
