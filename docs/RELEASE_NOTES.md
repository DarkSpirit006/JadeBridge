# Release notes

## 2.0.0-pre.1

### Rename and clean-break migration

The plugin is now named **JadeBridge**. Upgrading from a pre-2.0 install is a
clean break:

1. Stop the server and remove `plugins/JadeBridgeExperimental/` (the pre-rename
   install).
2. Install the new artifact; it creates a fresh `plugins/JadeBridge/`.

A server that still has `plugins/JadeBridgeExperimental/` present fails closed
with a conflict message naming the legacy directory.

### Scope

- The 40 qualified cells in
  [`docs/PLATFORM_SUPPORT_REGISTRY.md`](PLATFORM_SUPPORT_REGISTRY.md)
  (16 Paper, 16 Purpur, 8 Folia), each booted in CI from one shared,
  hash-verified plugin JAR.
- Automated protocol validation for the paper-26.4 cell: handshake, block
  request, and entity request rows asserted byte-for-byte by an offline
  protocol bot —
  [`docs/AUTOMATED_WIRE_VALIDATION.md`](AUTOMATED_WIRE_VALIDATION.md)
  (label: automated protocol validation; visual rendering not verified).
- Manual per-target client procedure:
  [`docs/JADE_CLIENT_VALIDATION.md`](JADE_CLIENT_VALIDATION.md).

The embedded payload (`JadeBridgeRuntime`) and the experimental-plugin JAR
environment variable are unchanged.
