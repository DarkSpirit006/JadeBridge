# Evidence-keyed platform registry (Phase 0)

This note describes registry machinery only. It does not add a newly passable server family, change compatibility claims, or qualify Jade-client behavior.

## Evidence record → registry entry → CI cell

Every exact `(family, Minecraft version, Java floor)` entry is paired with a complete `PlatformSupportRegistry.EvidenceRecord`. The record has eight mandatory, separately addressable fields matching the roadmap: **build**, **artifact**, **startup**, **shutdown**, **handshake**, **requests**, **visible behavior**, and **threading**. Each field stores a status and a concrete reference or an explicit not-tested reason. Construction fails if any field is absent; an entry cannot register unless build, artifact, startup, and shutdown evidence pass. Handshake, request, visible behavior, and threading evidence remain independent and are not inferred from lifecycle smoke. The existing 15 Paper tuples predate client-evidence collection and are grandfathered under their unchanged lifecycle gate; every future non-Paper `PAPER_FAMILY` tuple additionally requires handshake and requests PASS, and Folia additionally requires threading PASS. The two `BUKKIT_FAMILY` tuples (B3 pass-2a, owner-approved) qualify at lifecycle level only: their four client-facing evidence categories stay independently recorded as `NOT_TESTED` and are never inferred from lifecycle smoke.

The current checked-in registry contains 17 tuples: the existing 15 Paper tuples, each with its existing Java floor (Java 21 for 1.21.x and Java 25 for 26.x), plus exactly two Bukkit-family tuples — spigot 26.4 and craftbukkit 26.4, both `BUKKIT_FAMILY` with Java floor 21 (derived from the skeleton's class-file major 65 and the exact-target spigot-api 26.4 class-file major 61). The current CI matrix remains the same 15 Paper cells plus the two real-server Bukkit-family cells. Registry selection is default-denied and uses an exact artifact-kind, family, and Minecraft-version match plus the tuple's minimum Java feature version. There is no family-wide switch, version-prefix matching, or fallback behavior; absence of a tuple continues to deny.

## Adding one exact tuple

Add a single tuple only after recording evidence for that exact family, version, and Java floor. Keep each evidence type distinct and retain the source evidence with the CI cell or a durable checked-in record; do not transfer evidence from sibling versions, families, or evidence categories. Add the corresponding CI cell only when its operator-supplied fixture and expected digest are available and verified. A missing input stays blocked; it is not replaced with a guessed build identifier, filename, runtime, or hash. The Paper control matrix remains unchanged in this phase.

For future operator-supplied fixtures, the smoke harness accepts a distribution-specific server JAR, plugin JAR, expected SHA-256 values, expected identity/version/Java, and optional Paperclip Mojang input. It computes and retains the actual hashes and metadata in the per-cell output directory. Paperclip metadata/hash validation applies only to Paperclip bootstraps; another distribution must provide its own explicit bootstrap input and SHA-256. No non-Paper fixture source or CI cell is currently configured.

## Registered claims

Exactly two claim rows exist, one per `BUKKIT_FAMILY` tuple; they are the same rows the
README compatibility table carries, and the claims-vs-registry consistency test keeps the
two sources equal to the registry.

| Server coordinate | Claim |
| --- | --- |
| Spigot 26.4 (bukkit) | Spigot 26.4 (bukkit): adapter active — lifecycle evidence, no Jade-client verification |
| CraftBukkit 26.4 (bukkit) | CraftBukkit 26.4 (bukkit): adapter active — lifecycle evidence, no Jade-client verification |

## Fail-closed smoke mode

Set `EXPECT_ADAPTER=disabled` when the exact tuple must remain unsupported. The smoke expects the existing exact rejection diagnostic, rejects any adapter activation/registration marker, and records the server, plugin, Java, and supplied bootstrap hashes and identity. This negative mode is the appropriate startup probe for unqualified Purpur, Folia, Spigot, and CraftBukkit identities; a probe is not support evidence.

The existing `scripts/smoke-experimental-paper.sh` invocation and all of its Paper startup, adapter, and shutdown assertions remain the Paper control path. `SERVER_PLATFORM=paper` delegates to that path without changing the existing 15-cell CI matrix.
