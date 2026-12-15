# Bukkit-family artifact feasibility (B0-R)

> - **Status:** research and design only; no implementation or support claim
> - **Audit date:** 2026-12-15 (UTC)
> - **Repository baseline:** `d4eda5fdb3c7b6fa01ffa0a27032806b68ee8359`
> - **Scope:** one Java 21 Bukkit-family artifact for exact, qualified Spigot and CraftBukkit runtime coordinates across the existing 1.21–26.4 catalogue. Paper packaging remains a separate lane. No server binary was downloaded, bundled, or executed for this note.

## 1. Decision

### 1.1 Recommendation: **HYBRID**

A full-parity Bukkit-family artifact is feasible, but **not as a pure Bukkit plugin and not as one version-agnostic reflection class**. Build a **HYBRID** artifact with:

1. a Java 21 `plugin.yml` outer plugin and a typed Bukkit/JDK common core;
2. pure Bukkit implementations for provider gameplay reads and provider-specific value encoding wherever Bukkit preserves Jade's semantics;
3. uniquely named, lazily initialized adapters selected by exact Minecraft version, server family, Bukkit API revision, and mapping/descriptor era;
4. era-appropriate Bukkit/Spigot API + JDK as the **only production compile inputs** for those adapters, with every CraftBukkit/NMS/Netty/Mojang-server access behind explicit string descriptors and cached, validated `MethodHandle`/`VarHandle` capabilities; and
5. real, exact BuildTools-produced Spigot and CraftBukkit server JARs used only by the separate qualification harness.

This is a **single Bukkit-family JAR** design, not a claim that the existing Paper experimental nested-payload JAR can be relabeled as universal. Keep `paper-plugin.yml`, Paper's isolated nested target plugin loading, and Paperweight-produced release JARs separate. Although Bukkit's `PluginManager` also declares `loadPlugin(File)`, the existing nested lane has only been designed and qualified around Paper's plugin lifecycle/classloader/remapper behavior. The Bukkit-family lane does not need a second plugin lifecycle: flat, uniquely named Java 21 adapter packages in the outer plugin are simpler and avoid temporary JAR extraction, nested `onLoad`/enable ordering, and another remapper boundary.

### 1.2 Exact provider classification

Classification applies to the **25 server-data rows in `JADE_FEATURE_MATRIX.md`** (13 block rows and 12 entity rows). A row is `PURE_BUKKIT` only when both its provider-specific gameplay reads/applicability and its provider-specific value codec can be implemented with Bukkit + JDK. Common adapter infrastructure—live Craft handles, registry-backed request buffers, NMS `ItemStack` in the request, response NBT, raw block-registry IDs, reach/entity-ID lookup, and channel transport—is deliberately **not** charged to every row.

| Classification | Block rows | Entity rows | Total | Meaning |
| --- | ---: | ---: | ---: | --- |
| `PURE_BUKKIT` | 3 | 5 | **8** | Exact provider read/applicability and value encoding need no Craft/NMS member. |
| `REFLECTIVE` | 10 | 7 | **17** | At least one provider-specific live value, permission decision, hierarchy rule, or value codec requires a validated Craft/NMS capability. |
| `PAPER_ONLY` | 0 | 0 | **0** | No provider row intrinsically requires Paper. Paper dependencies are host lifecycle/threading/UI seams, not irreplaceable provider semantics. |
| `UNDETERMINED` | 0 | 0 | **0** | Every row has a concrete implementation route. Exact historical descriptors and runtime evidence are still per-coordinate work, not feasibility unknowns. |
| **Total** | **13** | **12** | **25** | |

The eight pure rows are:

- blocks: `minecraft:brewing_stand`, `minecraft:beehive`, `minecraft:hopper_lock`;
- entities: `minecraft:mob_growth`, `minecraft:mob_breeding`, `minecraft:zombie_villager`, `minecraft:waxed`, `minecraft:entity_health`.

All other rows are `REFLECTIVE`. In particular, “the value is visible in a Bukkit inventory” does not make Jukebox, Lectern, Furnace, Shelf, PetArmor, or ItemStorage pure: Jade's value codec is the live registry-aware NMS `ItemStack` codec, including exact data-component behavior. Conversely, an empty `Unit` payload for `minecraft:waxed` and primitive VarInt/float payloads do not need NMS codecs.

**Zero `PAPER_ONLY` does not mean the current plugin runs on Spigot.** The current entry point, commands, update service, schedulers, and region-ownership checks link Paper/Folia/Adventure APIs and must be isolated before any Bukkit-family adapter can load. **Zero `UNDETERMINED` does not mean any Spigot/CraftBukkit tuple is qualified.** There are currently no such runtime-passing tuples.

### 1.3 Alternatives considered

| Option | Verdict | Evidence / reason |
| --- | --- | --- |
| Pure Bukkit, one common implementation | **Reject for full parity** | Only 8/25 provider rows survive that boundary. Entity ID lookup, registry-backed `ItemStack`/`Component`/effect codecs, raw block IDs, gamemaster semantics, live restock/spawner/sniffer state, and reloadable loot tables cannot be reproduced faithfully from Bukkit alone. |
| Paperweight `MOJANG_PRODUCTION` output, remapped once for Spigot | **Reject** | It does not remove Paper lifecycle APIs and does not describe Spigot's runtime. The same Minecraft 1.21.11 has both Spigot R0.1 mapped and R0.2 unobfuscated server layouts; Paper's `1.21.11-R0.1` dev bundle also means Mojang-production Paper, not Spigot R0.1. |
| Separate mapped server-compiled JAR for every family/revision | **Technically viable fallback, not this artifact** | Gives compile-time NMS type safety but requires mapped server build inputs and separate distributions. It does not meet the single Bukkit-family artifact goal and still would not unify Paper lifecycle code. Keep it as a fallback if an exact runtime forbids required private access. |
| One giant reflection adapter with ordered class/member-name guesses | **Reject** | Class existence does not prove method descriptors, codec shape, Jade wire era, or provider semantics. Fallback guessing hides drift and makes failures occur on player requests. |
| **HYBRID: typed Bukkit core + exact descriptor-set adapters** | **Recommended** | Uses Bukkit wrappers where they deliberately shield NMS changes, isolates unavoidable native seams, keeps all emitted classes at Java 21, and fails before handshake when a required capability is absent. |

## 2. Repository baseline and coupling audit

### 2.1 Disjoint source-line ledger

A scan of every tracked `*.java` and `*.gradle` file for `net.minecraft`, `org.bukkit.craftbukkit`, `io.papermc.paper` / `com.destroystokyo.paper`, and `org.spigotmc` found **1,274 disjoint matching lines in 184 files**. No line matched more than one category.

| Category | Lines | Files with a match | Notes |
| --- | ---: | ---: | --- |
| NMS (`net.minecraft`) | 1,224 | 169 | Production, target adapters, tests, and inline references. |
| CraftBukkit | 16 | 15 | Mostly `CraftPlayer`/`CraftServer`, plus potion conversion. |
| Paper API / Paperweight text | 33 | 17 | 8 direct runtime Paper import lines + 25 build-only Paperweight lines. Inherited Paper/Adventure calls are additional semantic coupling outside this regex tally. |
| Spigot API dependency text | 1 | 1 | Non-transitive `spigot-api` in `compat-bootstrap/build.gradle`. |
| **Total disjoint lines / unique files** | **1,274** | **184** | Per-category file counts overlap and therefore do not sum to 184. |

| Source group | Matching lines | Matching files | Main consequence for B0-R |
| --- | ---: | ---: | --- |
| Shared `src/main` | 273 | 48 | 48 of 64 shared Java files directly name server implementation/API symbols; only 16 do not. |
| Root `src/test` | 42 | 10 | Root protocol/provider fixtures bootstrap NMS registries and are not pure-core tests. |
| Four `targets/mc26_*` main sets | 60 | 5 | Four `PlatformCompat` loot/hit bridges and `Paper264Adapter`. |
| 26.x target-local test sets | 0 | 0 | Root tests are reused; absence of target-local matches is not portability proof. |
| Eleven `compat-mc1_21_*` main sets | 531 | 65 | Separate NMS request/response/provider implementations, not a Bukkit common core. |
| Eleven historical adapter test sets | 342 | 43 | Same-codec round trips can pass even when the upstream layout was copied incorrectly. |
| Bootstrap main | 1 | 1 | Gradle Spigot API coordinate only; bootstrap Java has no direct NMS/Craft/Paper import. |
| Bootstrap tests | 0 | 0 | Selector and JDK codec tests are reusable assets. |
| Build scripts | 25 | 12 | Paperweight plugin/bundle/remap configuration; build-only, not shaded server code. |

There are **106 tracked Java test files**: 19 root tests (10 with direct NMS references), 12 bootstrap tests (0), and 75 historical adapter tests (43). Transitive coupling is wider than imports: for example, `TestEnv`, settings, and update tests pull in types whose signatures or inherited methods link NMS/Paper. A pure-core source set therefore needs its own JDK/Bukkit-only test environment rather than reusing `TestEnv` and claiming portability from a clean import list.

The existing `verifyNoServerClassesInPluginJar` package scan and CI Paperweight builds are useful packaging controls, but they prove neither Spigot descriptor compatibility nor Jade-client behavior. `docs/SINGLE_JAR_AUDIT.md` and `docs/PLATFORM_SUPPORT_REGISTRY.md` correctly keep those evidence categories separate.

### 2.2 Runtime Paper/Folia surface to remove from the Bukkit lane

Only eight `io.papermc.paper` imports occur in production adapters/entry points (`JadeBridge`, `JadeBridgeBootstrap`, `JadeBridgeCommand`, `Paper1210LegacyAdapter`, and `Paper264Adapter`), but inherited and adjacent APIs add semantic coupling:

| Current surface | Locations | Bukkit-family replacement / boundary |
| --- | --- | --- |
| Sole normal descriptor is `paper-plugin.yml`; Paper `PluginBootstrap` and `LifecycleEvents.COMMANDS` | `src/main/resources/paper-plugin.yml`, `JadeBridgeBootstrap.java` | Separate root `plugin.yml` with `JavaPlugin`, declarative `/jadebridge`, and permissions. Do not load `JadeBridgeBootstrap` in this artifact. |
| Paper Brigadier `Commands` / `CommandSourceStack` and Adventure components | `command/JadeBridgeCommand.java`, `update/UpdateNotifier.java` | Bukkit `CommandExecutor` + `TabCompleter`, `CommandSender#sendMessage`, and explicit permission checks. Keep Brigadier/Adventure in the Paper lane; do not shade Adventure into the Bukkit artifact. |
| Paper plugin metadata and SLF4J | `getPluginMeta()`, `getSLF4JLogger()`, `ModrinthReleaseClient` | `JavaPlugin#getDescription().getVersion()` and `java.util.logging.Logger` behind a facade. |
| Global and per-player region schedulers | `JadeBridge`, `UpdateService` | `PlatformFacade`: `BukkitScheduler` global tasks + online/generation checks on Spigot/CraftBukkit; Paper/Folia implementations stay separate. |
| `Bukkit.isOwnedByCurrentRegion(...)` | Block/entity handlers and `AnimalOwnerProvider` | Facade ownership methods. Bukkit-family implementation first requires `Bukkit.isPrimaryThread()`, then treats the single region as owned. Never stub this to unconditional `true` for Folia. |
| Paper `ServerResourcesReloadedEvent` | `JadeBridge`, `Paper1210LegacyAdapter`, `Paper264Adapter` | `ServerLoadEvent` plus live reloadable-registry identity validation and atomic snapshot replacement; see §7.5. |
| Paper-only `Server#getMinecraftVersion()` | lifecycle, commands, update checking | Parse exact MC and preserve raw API revision from `getVersion()` / `getBukkitVersion()`; official Bukkit `Server` has no `getMinecraftVersion()`. |
| Update checker hardcodes Paper loader eligibility | `UpdateService`, `ModrinthReleaseClient` | Include `artifactKind`/loader eligibility in release metadata. Never recommend a Paper JAR to Spigot/CraftBukkit; leave Bukkit update recommendations disabled until the publishing metadata is defined and tested. |

The 25 Paperweight references in Gradle files are build-only and should remain in Paper modules. Bukkit-family modules must not apply Paperweight at all.

### 2.3 Defects and stale assumptions that must not be ported as “golden” behavior

These findings are design inputs, not code changes made by B0-R:

1. **FIXED in [`3535a6e84519eb48015d95f84b6e21f2fa301e29`](https://github.com/DarkSpirit006/JadeBridge/commit/3535a6e84519eb48015d95f84b6e21f2fa301e29) — Jade 20/21 block request decoders had an extra block-state field.** The 1.21.9/1.21.10 `Jade20BlockRequestCodec` and 1.21.11 `Jade21BlockRequestCodec` formerly decoded `Block.BLOCK_STATE_REGISTRY` between the hit result and pick-block stack. Independent release-tag re-verification confirms that [`fabric-20.1.0` `BlockAccessorImpl.SyncData` (`:248-267`)](https://github.com/Snownee/Jade/blob/2c68077629d3d3262741932587c3466d184ead23/src/main/java/snownee/jade/impl/BlockAccessorImpl.java#L248-L267) and [`fabric-21.1.6` (`:255-274`)](https://github.com/Snownee/Jade/blob/b068e32393fd8239cc0cbb28def5454033dc7360/src/main/java/snownee/jade/impl/BlockAccessorImpl.java#L255-L274) encode exactly `(BOOL, BlockHitResult, ItemStack.OPTIONAL_STREAM_CODEC, COMPOUND_TAG)`. Their outer [`RequestBlockPacket` 20 (`:20-32`)](https://github.com/Snownee/Jade/blob/2c68077629d3d3262741932587c3466d184ead23/src/main/java/snownee/jade/network/RequestBlockPacket.java#L20-L32) / [21 (`:17-29`)](https://github.com/Snownee/Jade/blob/b068e32393fd8239cc0cbb28def5454033dc7360/src/main/java/snownee/jade/network/RequestBlockPacket.java#L17-L29) adds only the provider list, and the client constructs `SyncData` directly ([20 `BlockAccessorClientHandler.java:52-55`](https://github.com/Snownee/Jade/blob/2c68077629d3d3262741932587c3466d184ead23/src/main/java/snownee/jade/impl/BlockAccessorClientHandler.java#L52-L55), [21](https://github.com/Snownee/Jade/blob/b068e32393fd8239cc0cbb28def5454033dc7360/src/main/java/snownee/jade/impl/BlockAccessorClientHandler.java#L52-L55)). The fix removes the phantom read/unused record component and corrects the test-only encoders. Literal 42-byte golden regressions `Jade20BlockRequestCodecTest#decodesGoldenUpstreamPayloadWithoutBlockStateId` (in both `compat-mc1_21_9` and `compat-mc1_21_10`) and `Jade21BlockRequestCodecTest#decodesGoldenUpstreamPayloadWithoutBlockStateId` (`compat-mc1_21_11`) fail under the old read order; all three suites also check their independent upstream-order builders with `handConstructedUpstreamPayloadMatchesGoldenBytes`. This is source/golden-byte evidence only: it adds no passing runtime tuple or client-visible claim.
2. **`EffectTimes` cannot currently record a Bukkit event for an NMS lookup.** Its map is keyed by NMS `LivingEntity` (`EffectTimes.java:23-24`), while `EntityPotionEffectEvent` supplies a Bukkit entity (`:45-52`). It also catches only `Exception` around `CraftPotionEffectType` conversion (`:98-106`), not linkage failures. Use Bukkit entity identity/UUID + effect resource key in a neutral tracker, register at `MONITOR` with `ignoreCancelled=true`, and on `CHANGED` honor `event.isOverride()` so a rejected weaker replacement does not update Jade's clock. Unobserved NBT-loaded effects legitimately default to `(0,0)`.
3. **`PlayerNames` leaks in-flight state and survives shutdown.** Empty/failed resolver completions can leave UUIDs in `FETCHING`; exceptional futures have no cleanup; and `JadeBridge.onDisable` omits `PlayerNames.clear()`. Use `whenComplete`, bounded in-flight/positive/negative caches, adapter-generation tokens, and shutdown cleanup.
4. **Shearable failure currently degrades to an empty handshake.** `JadeBridge.java:257-266` and `Paper264Adapter.java:116-127` log and continue with an empty list. In the new design, live shearable IDs are a mandatory handshake capability; startup/reload failure suspends the adapter rather than advertising known-wrong harvest data. Nested-table traversal also needs identity-cycle/depth/work bounds instead of silent empty-list fallback.
5. **Entity storage documentation disagrees with implementation.** `JADE_FEATURE_MATRIX.md:41` lists armor stands, but `ItemStorageProvider.java:146-147` and pinned Jade 26.4 exclude both `Player` and `ArmorStand`. Armor-stand equipment is client-side. Ender-chest storage means looking at an **ender chest block** and reading the requesting player's ender inventory, not reading a looked-at player. The matrix is intentionally not edited in this single-file task.
6. **Two smaller parity deltas need explicit source-based decisions.** Local `NextEntityDropProvider` adds `scuteTime >= 0`, whereas pinned Jade 26.4 checks only `scuteTime < 48000`; and legacy `LegacyRequestPolicyCore` / observation-based `JadeEffectTimeTracker` hardcode or infer policy instead of sharing all configurable/session/event semantics. Do not reuse them uncritically.

## 3. Official server and upstream evidence

### 3.1 Immutable Bukkit API source pins

These pins establish API shape only; they are not server-runtime evidence. `R0.1` and `R0.2` below are Bukkit/Spigot API revision strings, not Paper mapping claims.

| Minecraft coordinate | Plugin Java floor | Bukkit API revision | Immutable official Bukkit source |
| --- | ---: | --- | --- |
| 1.21 | 21 | `1.21-R0.1-SNAPSHOT` | [`b0a1d5b7`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/bukkit/commits/b0a1d5b74806be6c64ac48b16fa91b3667fe7541) |
| 1.21.1 | 21 | `1.21.1-R0.1-SNAPSHOT` | [`facd52d2`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/bukkit/commits/facd52d216243e2b7f90a9f4d5cc54a8f4bbcbf7) |
| 1.21.3 | 21 | `1.21.3-R0.1-SNAPSHOT` | [`98a38e6a`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/bukkit/commits/98a38e6a883697a5aac90cc6daf30f1340135164) |
| 1.21.4 | 21 | `1.21.4-R0.1-SNAPSHOT` | [`3339db16`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/bukkit/commits/3339db1661695d48bf170e58c24c4f8021ddced7) |
| 1.21.5 | 21 | `1.21.5-R0.1-SNAPSHOT` | [`a6e485c2`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/bukkit/commits/a6e485c28b3a1edb814eb9bcf65b57300638b731) |
| 1.21.6 | 21 | `1.21.6-R0.1-SNAPSHOT` | [`c268b229`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/bukkit/commits/c268b229e9f1a89f69f9ac50b9ae5095ab44d388) |
| 1.21.7 | 21 | `1.21.7-R0.1-SNAPSHOT` | [`16fa9b76`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/bukkit/commits/16fa9b76cd90ce93872e2a8accc88319dd9938f7) |
| 1.21.8 | 21 | `1.21.8-R0.1-SNAPSHOT` | [`8271394e`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/bukkit/commits/8271394e249e73d9c7cd3c9ac34ce4536f1db982) |
| 1.21.9 | 21 | `1.21.9-R0.1-SNAPSHOT` | [`2ffa8478`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/bukkit/commits/2ffa847835b0d2d7f85bccbb6951e819374e13a6) |
| 1.21.10 | 21 | `1.21.10-R0.1-SNAPSHOT` | [`ad8087e5`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/bukkit/commits/ad8087e5ccfc9229dadc5c6e959c71f065568e94) |
| 1.21.11, legacy mapping layout | 21 | `1.21.11-R0.1-SNAPSHOT` | [`2ff7d366`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/bukkit/commits/2ff7d3662101aa4666a59969cd32bc9d4edc73ff) |
| 1.21.11, unobfuscated transition | 21 | `1.21.11-R0.2-SNAPSHOT` | [`711a73b4`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/bukkit/commits/711a73b4c609ce692297152618b42be275f9ce30) |
| 26.1.2 | 25 host / 21 bytecode | `26.1.2-R0.1-SNAPSHOT` | [`330fe805`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/bukkit/commits/330fe805d8a4cdd955b4b8bad51ac9f018732745) |
| 26.2 | 25 host / 21 bytecode | `26.2-R0.1-SNAPSHOT` | [`10827ca5`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/bukkit/commits/10827ca5af80fca4022a9a8ab731b5aca8e32575) |
| 26.3 | 25 host / 21 bytecode | `26.3-R0.1-SNAPSHOT` | [`14f56f4c`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/bukkit/commits/14f56f4c6a98df7ac3ca22636ca098e9e87db09e) |
| 26.4 | 25 host / 21 bytecode | `26.4-R0.1-SNAPSHOT` | [`9d036ee5`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/bukkit/commits/9d036ee5d858b41e7a20e7405de98992529f23cd) |

A Bukkit source commit for 26.1.2–26.3 does not by itself prove that a desired stable BuildTools distribution is available. Each target still needs its exact permitted BuildTools input and runtime fixture.

### 3.2 Moving official manifest snapshot

The official moving endpoints below were fetched on 2026-12-15. The commit values make the observation reproducible; the endpoints themselves may move later.

| Endpoint | Observed build | BuildData | Bukkit | CraftBukkit | Spigot | Advertised Java classfile majors |
| --- | ---: | --- | --- | --- | --- | --- |
| [`/versions/1.21.json`](https://hub.spigotmc.org/versions/1.21.json) | 4344 | `533b02cd6ba8dbf8c8607250b02bf2d8c36421e8` | `bb4e97c60d2978a1d008f21295a5234228341e14` | `19bf846569f71fa9b64bf50b43154945124e44bc` | `a759b629cbf86401aab56b8c3f21a635e9e76c15` | `[65,67]` (Java 21–23) |
| [`/versions/1.21.11.json`](https://hub.spigotmc.org/versions/1.21.11.json) | 4598 | `beeae81d9ac5521b767517cee44d0c345a8be3fb` | `9daba7255f227a8f9cf3a02a3df0a2285556be58` | `d74c5d880bd53a6cb44e74eaa5a9167fa07a82c2` | `56165cab196da9518bcb05be7183420eaf261410` | `[65,70]` (Java 21–26) |
| [`/versions/26.4.json`](https://hub.spigotmc.org/versions/26.4.json) | 4678 | `08dde47dd893a67a1fda1e4c0b5d647b2542cdf0` | `b4173e85771275c1997ff077596d19e5738c0747` | `c0953e42ae54c6e2be1210b8a6a4feb302e7cbd6` | `5a3158f2a859f37698d8f083d36752e81de24bd9` | `[69,71]` (Java 25–27) |

Those ranges are BuildTools' advertised JDK bounds, not a promise that every JVM in the range has passed JadeBridge qualification. The plugin's minimum host floor remains Java 21 for 1.21.x and Java 25 for 26.x; all plugin bytecode can nevertheless be classfile major 65 (Java 21).

### 3.3 The 1.21.11 R0.1 → R0.2 break is a hard adapter boundary

The official BuildData files prove that this is not just a suffix change:

| Coordinate | BuildData evidence | Mapping/runtime consequence |
| --- | --- | --- |
| 1.21.11 R0.1 | [`17f77cee…/info.json`](https://hub.spigotmc.org/stash/rest/api/1.0/projects/SPIGOT/repos/builddata/raw/info.json?at=17f77cee7117ab9d6175f088ae8962bfd04e61a9) | `minecraftVersion: 1.21.11`, an obfuscated input server URL, nonempty `classMapCommand` (`SpecialSource-2`) and `memberMapCommand` (`--auto-member TOKENS`), `bukkit-1.21.11-cl.csrg`, tools 181. |
| 1.21.11 R0.2 transition | [`198a22ac…/info.json`](https://hub.spigotmc.org/stash/rest/api/1.0/projects/SPIGOT/repos/builddata/raw/info.json?at=198a22ac785b7b774d0895204e950a29d2a7e5a6) | `minecraftVersion: 1.21.11_unobfuscated`, different unobfuscated input server URL, empty class/member pre-map commands, tools 197. CraftBukkit `63148eeb…` is explicitly “Rename classes based on unobfuscated server jar”. |
| Current 1.21.11 manifest | [`beeae81d…/info.json`](https://hub.spigotmc.org/stash/rest/api/1.0/projects/SPIGOT/repos/builddata/raw/info.json?at=beeae81d9ac5521b767517cee44d0c345a8be3fb) and [`d74c5d88…/pom.xml`](https://hub.spigotmc.org/stash/rest/api/1.0/projects/SPIGOT/repos/craftbukkit/raw/pom.xml?at=d74c5d880bd53a6cb44e74eaa5a9167fa07a82c2) | Current moving release is already `1.21.11-R0.2-SNAPSHOT`; CraftBukkit publishes separate SpecialSource remap profiles/artifacts. |
| 26.4 | [`08dde47d…/info.json`](https://hub.spigotmc.org/stash/rest/api/1.0/projects/SPIGOT/repos/builddata/raw/info.json?at=08dde47dd893a67a1fda1e4c0b5d647b2542cdf0) | `minecraftVersion: 26.4`, no Mojang mappings URL/class CSRg, empty class/member pre-map commands; Mojang-named unobfuscated input. |

At pinned BuildTools [`59df14b7…/Builder.java`](https://hub.spigotmc.org/stash/rest/api/1.0/projects/SPIGOT/repos/buildtools/raw/src/main/java/org/spigotmc/builder/Builder.java?at=59df14b76927d1fde082bf1b32ec1c9f33e8dc3f), empty class/member map commands bypass those pre-map stages while the final package/access-transform stage remains. R0.1 instead composes Mojang mappings, class CSRg, and generated member mappings. `mappings/package.srg` is zero bytes at the audited R0.1/R0.2/26.4 pins; that does **not** make R0.1 class/member mapping a no-op.

CraftBukkit R0.1 source at [`d7d87742…`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/craftbukkit/commits/d7d877422d862750fb9db5e659d1f0b4f4bb046a) demonstrates a mixed namespace; R0.2 at [`63148eeb…`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/craftbukkit/commits/63148eeb7d6297bac295279b5f7c1aa4298ee110) and 26.4 use Mojang class names:

| Concept | R0.1 CraftBukkit source symbol | R0.2 / 26.4 source symbol |
| --- | --- | --- |
| Server player | `net.minecraft.server.level.EntityPlayer` | `net.minecraft.server.level.ServerPlayer` |
| Server level | `net.minecraft.server.level.WorldServer` | `net.minecraft.server.level.ServerLevel` |
| Block position / state | `BlockPosition` / `IBlockData` | `BlockPos` / `BlockState` |
| Chat component | `IChatBaseComponent` | `Component` |
| Resource identifier | `MinecraftKey` | `Identifier` in the 1.21.11/26.x unobfuscated line; older Mojang lines use `ResourceLocation` |
| Living entity / animal | `EntityLiving` / `EntityAnimal` | `LivingEntity` / `Animal` |
| Villager / zombie villager | `EntityVillager` / `EntityZombieVillager` | `Villager` / `ZombieVillager` |
| Tadpole / armadillo | Mojang-named `Tadpole` / `Armadillo` beside the legacy names above | `Tadpole` / `Armadillo` |

**Do not global-replace names, and do not treat CraftBukkit patch source as a runtime JAR dump.** R0.1 still executes member/class remapping after patches. For each exact qualification fixture, generate the descriptor resource from that BuildTools/BuildData/Mojang mapping set and verify it against the actual loaded classes. String constants are data; never assume a server plugin remapper will rewrite arbitrary reflection strings into the active runtime namespace.

### 3.4 Pinned Jade contracts

The principal immutable Jade anchors used here are:

| Line / contract | Commit |
| --- | --- |
| Jade 15.1.5 legacy ping/provider contract | [`ea835b1e6c43a041966af897d98ae202a39eee42`](https://github.com/Snownee/Jade/tree/ea835b1e6c43a041966af897d98ae202a39eee42) |
| Later 1.21 15.x branch snapshot (not relabeled as 15.1.5) | [`41cc9019eb10e0b6d692292fe46e31418ac87b81`](https://github.com/Snownee/Jade/tree/41cc9019eb10e0b6d692292fe46e31418ac87b81) |
| Jade 16.0.4 legacy ping | [`80a21e4a27b13706779d602c45f559ba6bd12861`](https://github.com/Snownee/Jade/tree/80a21e4a27b13706779d602c45f559ba6bd12861) |
| 1.21.4 / Jade 17 | [`99bb9b90ff8f0b26bdf026aa83fda467b1338d7b`](https://github.com/Snownee/Jade/tree/99bb9b90ff8f0b26bdf026aa83fda467b1338d7b) |
| 1.21.9 / Jade 20 | [`185ebe30c91130bc8e4e2a644b7a8fd092d9ef88`](https://github.com/Snownee/Jade/tree/185ebe30c91130bc8e4e2a644b7a8fd092d9ef88) |
| 1.21.11 / Jade 21 | [`31563859c116507babfe2824fe34979a597cab5b`](https://github.com/Snownee/Jade/tree/31563859c116507babfe2824fe34979a597cab5b) |
| Jade 26.1, 26.2, 26.3, 26.4 | [`e66ed2f7`](https://github.com/Snownee/Jade/tree/e66ed2f7bc17b60a76219e6f914d7ff3fb667661), [`747effed`](https://github.com/Snownee/Jade/tree/747effeddcea3094b940772c7963c272bb2a07df), [`7c57c36d`](https://github.com/Snownee/Jade/tree/7c57c36d4fd01ee8e0236329d485824b61f75865), [`e7e78d9f`](https://github.com/Snownee/Jade/tree/e7e78d9fb2f03c3cef484747451de997d550102c) |
| Effect timestamp wire cutoff (19.2.0) | [`e1381f3714`](https://github.com/Snownee/Jade/commit/e1381f3714) |

For every intermediate backport, pin the exact Jade release/tag as well; do not interpolate provider or codec behavior between these anchors.

## 4. Complete 25-row feasibility and eligibility matrix

“Eligible” below means **implementable in the HYBRID design where the pinned Jade version actually registers that contract**, subject to its capability and runtime gates. It never means enabled by default on an untested build. A server adapter must not invent a provider on an earlier Minecraft/Jade version merely because Bukkit has a related API.

### 4.1 Block providers (13)

| # | Wire ID / row | Class | Bukkit + JDK portion | Required reflective/native seam | Eligibility, cutoffs, and fail-closed notes |
| ---: | --- | --- | --- | --- | --- |
| B1 | `jade:object_name` | `REFLECTIVE` | Registration order, UTF/resource ID handling, target coordinates. | Live `Nameable`/`BlockEntity`, double-chest `MenuProvider`, `DataComponents.ITEM_NAME` (20+), NMS `ComponentSerialization.STREAM_CODEC`. | 15.1.5 uses legacy `given_name`; later eras use stream bytes. Preserve custom-name → double-chest rule → `ITEM_NAME` fallback. Disable UID if component/live-name capability fails. |
| B2 | `minecraft:brewing_stand` | `PURE_BUKKIT` | One shared `Block.getState()` cast to `org.bukkit.block.BrewingStand`; `getFuelLevel()`, `getBrewingTime()`; two VarInts. | None at provider boundary. CraftBukkit's own wrapper reads native `fuel`/`brewTime`. | 15.1.5 legacy top-level value; later stream UID. Emit exact signed/unsigned VarInt bytes and omit only where upstream does. |
| B3 | `minecraft:beehive` | `PURE_BUKKIT` | Bukkit `Beehive` entity-count/max/full API (`EntityBlockStorage#getEntityCount` / `isFull()` in eras exposing that parent); signed byte `full ? count : -count`. Honey level remains client block state. | None. | 15.1.5 legacy `Bees`/`Full`; later stream byte. Validate empty/full boundary and snapshot freshness against each era's Bukkit signature. |
| B4 | `minecraft:command_block` | `REFLECTIVE` | Bukkit `org.bukkit.block.CommandBlock#getCommand()`; upstream UTF-16 truncation to 40 chars (`substring(0,37) + "..."`); UTF codec. | `ServerPlayer#canUseGameMasterBlocks()Z` before reading/emitting sensitive command data. | Never substitute `Player#isOp()` or a Bukkit permission. Missing permission handle disables UID; unauthorized player gets no value, not an empty command. |
| B5 | `minecraft:hopper_lock` | `PURE_BUKKIT` | `block.getBlockData()` as `org.bukkit.block.data.type.Hopper`; `locked = !isEnabled()`; boolean byte. | None. | 15.1.5 legacy `HopperLocked`; later stream BOOL. Do not confuse `Powerable#isPowered()` with hopper `isEnabled()`. |
| B6 | `minecraft:jukebox` | `REFLECTIVE` | UID/order and scratch-buffer lifecycle. | Live `JukeboxBlockEntity#getTheItem()` and `ItemStack.OPTIONAL_STREAM_CODEC` (or exact era equivalent). | Preserve empty-disc optional-stack encoding and all components; Bukkit `Jukebox#getPlaying` API changes are not a wire codec. |
| B7 | `minecraft:lectern` | `REFLECTIVE` | UID/order and buffer lifecycle. | `LecternBlockEntity#getBook()` + optional NMS `ItemStack` codec. | Preserve written-book components and empty-book behavior; qualify both empty and enchanted/written custom-data cases. |
| B8 | `minecraft:redstone` | `REFLECTIVE` | VarInt/int encoding once a native signal is obtained. | `ComparatorBlockEntity#getOutputSignal()`; calibrated sensor `CalibratedSculkSensorBlock.FACING`, opposite `Direction`, `BlockPos#relative`, loaded-neighbor check, `ServerLevel#getSignal`. | Through Jade 21.0.1 writes top-level `Signal`; 21.1.2+ uses stream `minecraft:redstone`. Across the general 1.21.5 registration transition, Redstone remains bound directly to `ComparatorBlockEntity` and `CalibratedSculkSensorBlockEntity`; do not infer its target from ordinary block providers. Never load a neighbor chunk. |
| B9 | `minecraft:furnace` | `REFLECTIVE` | Two VarInts and list framing can use the neutral writer. | `AbstractFurnaceBlockEntity#cookingTimer:I`, `#cookingTotalTime:I`, `#getItem(I)` for slots 0–2, `ItemStack.OPTIONAL_LIST_STREAM_CODEC`. | Applies to all furnace subtypes. ItemStorage deliberately skips furnaces. Verify zero-total-time and component-bearing items. |
| B10 | `minecraft:shelf` (and historical bookshelf row) | `REFLECTIVE` | Slot integer/UID handling. | Modern: `SelectableSlotContainer#getHitSlot(BlockHitResult,Direction)` + `ListBackedContainer#getItem(I)`. Historical: `ChiseledBookShelfBlock#getHitSlot(BlockHitResult,BlockState)` + `ChiseledBookShelfBlockEntity#getItem(I)`. Both use the optional NMS `ItemStack` codec. | Jade 15/17 UID is `minecraft:chiseled_bookshelf`; Jade 20+/1.21.9 renames to `minecraft:shelf` and adds Shelf. Do not advertise the new UID on older clients. |
| B11 | `minecraft:mob_spawner.cooldown` | `REFLECTIVE` | Positive remaining tick conversion and VarInt. | `TrialSpawnerBlockEntity#getState`, `#getTrialSpawner`, block `TRIAL_SPAWNER_STATE == COOLDOWN` (26.3+), `TrialSpawner#getStateData`, `#canSpawnInLevel(ServerLevel)`, `TrialSpawnerStateData#cooldownEndsAt:J`, `level#getGameTime():J`. | Upstream class is `MobSpawnerCooldownProvider`, not `TrialSpawnerProvider`. 26.1.2–26.2 are ungated by `COOLDOWN` state but still require `canSpawnInLevel` and positive remaining time; 26.3–26.4 require the state gate. |
| B12 | `minecraft:item_storage` (block) | `REFLECTIVE` | Sorting/counting bounds and neutral group model can be JDK code if fed exact native item identities. | Live `Container`, `RandomizableContainer`, `BaseContainerBlockEntity#lockKey`, `LockCode.NO_LOCK`, `EnderChestBlockEntity` → viewer `getEnderChestInventory()`, `ChestBlock.getContainer(...,true)`, `WorldlyContainerHolder`, exact NMS stack/component codec and `ViewGroup`. | Skip furnaces; set plain `Loot`/`Locked` booleans without exposing items. Scan ≤108 slots, emit ≤54 views, preserve component-patch identity and `__JadeClear`/tooltip filters. Apply `CUSTOM_DATA.__JadeCount` for >99 only in 26.1–26.4; do not backport that component shape blindly. Priority 1000. |
| B13 | `jade:loot_table` (block) | `REFLECTIVE` | Identifier string + signed long seed framing. | Exact gamemaster permission check (`permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)` in 26.x); `RandomizableContainer#getLootTable`, `#getLootTableSeed`. | Debug provider exists in Jade **26.1+**, not 1.21. Never replace the permission check with `isOp()`. Omit value for non-loot containers. |

### 4.2 Entity providers (12)

| # | Wire ID / row | Class | Bukkit + JDK portion | Required reflective/native seam | Eligibility, cutoffs, and fail-closed notes |
| ---: | --- | --- | --- | --- | --- |
| E1 | `minecraft:animal_owner` | `REFLECTIVE` | UUID cache/in-flight lifecycle; early eras' UTF name codec. | Exact `OwnableEntity` owner API (`getOwnerUUID()` in earlier eras; 26.x `getOwnerReference():EntityReference` → `getUUID()`), `ServerLevel#getEntity(UUID)`, custom/display/type name precedence, offline server profile cache/resolver, and 20+ `Component.literal` + `ComponentSerialization.STREAM_CODEC`. | Early Jade sends a string; Jade 20+/1.21.9 sends `Component`. Preserve `???`/async behavior with bounded cleanup. Never scan worlds or call profile services on the request thread. |
| E2 | `minecraft:potion_effects` | `REFLECTIVE` | Bukkit `EntityPotionEffectEvent` clock tracking keyed by Bukkit entity + effect key; wall-clock milliseconds; list/long framing. | `LivingEntity#getActiveEffects()`, `MobEffectInstance#isVisible`, effect holder→resource key, `MobEffectInstance.STREAM_CODEC`; per-era list codec. | 15.1.5 uses legacy top-level effects; 19.0.1–19.1.1 stream raw `MobEffectInstance` list; **19.2.0+** adds `(instance, updateTime, addTime)`. Filter invisible/empty lists. Fix the current tracker before any client claim. |
| E3 | `minecraft:mob_growth` | `PURE_BUKKIT` | For vanilla `AgeableMob` equivalents use explicit Bukkit `Animals` + `AbstractVillager` applicability and `-getAge()`; for `Tadpole`, `max(0, 24000 - getAge())`; emit positive VarInt only. | None in the new provider. Existing `Nms` Tadpole method lookup is eliminated; Bukkit `CraftTadpole#getAge` already reads the native `age` field. | **Do not bind all Bukkit `Ageable`:** Bukkit `Zombie` extends `Ageable` although vanilla zombies are not Jade `AgeableMob` growth targets. Verify the explicit allow-list on each version. 15.1.5 uses legacy `GrowingTime`. |
| E4 | `minecraft:mob_breeding` | `PURE_BUKKIT` | `Animals#isLoveMode` (26.1+) and `Ageable#getAge`; specifically Bukkit `Villager#getAge` (inherited through `AbstractVillager`/`Breedable`); `Allay#getDuplicationCooldown`; positive VarInt or era-gated `-1` in love. | None. Bukkit wrappers expose the exact live countdown/love state. | Through Jade 21, only positive cooldowns are sent; **26.1+** adds `-1` for an animal in love. 26.1.2 targets animals + allays; [26.2+ registers NMS `Villager`](https://github.com/Snownee/Jade/blob/747effeddcea3094b940772c7963c272bb2a07df/src/main/java/snownee/jade/addon/vanilla/VanillaPlugin.java#L140-L142), **not** wandering traders—do not bind all Bukkit `AbstractVillager`. Allay cooldown is already ticks: require `0 < cooldown < Integer.MAX_VALUE`. |
| E5 | `minecraft:villager_restock` | `REFLECTIVE` | Bukkit `Villager#getRecipes()` / `MerchantRecipe#getUses()` can perform the traded check; two VarInts and time arithmetic are JDK. | Live `Villager#numberOfRestocksToday:I`, private `lastRestockGameTime:J`, `level#getGameTime():J`; native offers/uses may be used instead of Bukkit recipes for exactness. | **26.3+ only.** Only villagers with an offer having uses >0. Interval 2400 before two restocks, otherwise 12000; zero when restocks=0, else `max(0,last+interval-now)`. Live fields honor CraftBukkit's per-offer `VillagerReplenishTradeEvent`; do not synthesize from wall-clock events. |
| E6 | `minecraft:next_entity_drop` | `REFLECTIVE` | Plain response int tags (`NextEggIn`, `NextScuteIn`, `NextSniffIn`), two-day cap 48000. | Chicken live `eggTime` (or proven exact Bukkit getter); private `Armadillo#scuteTime:I`; `Sniffer#getBrain().getTimeUntilExpiry(MemoryModuleType.SNIFF_COOLDOWN):J` and the static memory key. | These are plain ints, **not** UID `ByteArrayTag`s. Require adult chicken/armadillo and `<48000`; sniffer requires `0 < value < 48000`. Match exact source on negative scute values. Live timers reflect `isAlive`/`shouldDropLoot` and forced gift/brush drops; wall-clock estimates are invalid. Gate `NextSniffIn` by exact Jade version. |
| E7 | `minecraft:zombie_villager` | `PURE_BUKKIT` | Bukkit `ZombieVillager#isConverting()` guard, then `getConversionTime()`; emit positive VarInt. | None. | All catalogue eras where upstream registers it. Guard is mandatory because Bukkit's getter throws when not converting; upstream also requests only while converting. |
| E8 | `minecraft:pet_armor` | `REFLECTIVE` | UID and omission rule. | `Mob#getBodyArmorItem()` + optional NMS `ItemStack` codec; omit empty. | Covers exactly what vanilla exposes as body armor (wolves, horses, happy ghasts where supported), not arbitrary hand armor. Gate Happy Ghast/new target support by exact Jade version (notably 1.21.5 changes). |
| E9 | `minecraft:waxed` | `PURE_BUKKIT` | Bukkit `CopperGolem#getNextWeatheringTick() == -2L`; emit UID with the zero-byte `Unit` payload; priority object-name + 10. | None. CraftBukkit exposes the live tick through Bukkit. | Copper golem arrives in 1.21.9/Jade 20+. `-2L` means waxed; `-1L` is unset. Sign waxing is a separate client-only block feature, not an extra server block row. |
| E10 | `minecraft:entity_health` | `PURE_BUKKIT` | Bukkit `LivingEntity#getAbsorptionAmount()`, narrowed to float; emit four-byte float only when >0; priority -8000. | None. | 1.21.9/Jade 20+. Health, max health, and armor are vanilla-synced; do not duplicate them in this provider. |
| E11 | `minecraft:item_storage` (entity) | `REFLECTIVE` | Same bounded JDK grouping model as B12 if native identities are preserved. | Exclude `Player` and `ArmorStand`; live `AbstractHorse#inventory`, `ContainerEntity#getContainerLootTable`, `Container`, NMS stack/component and `ViewGroup` codecs. | All configured 26.x targets; historical support per exact Jade source. Set plain `Loot` on unresolved loot containers. Priority 1000. Qualify horse/llama/chest-minecart slot parity against upstream's collector, not merely non-empty output. |
| E12 | `jade:loot_table` (entity) | `REFLECTIVE` | Identifier encoding. | Exact 26.x gamemaster permission check and `Entity#getLootTable():Optional<ResourceKey<LootTable>>`. | Debug provider exists in **26.1+** only. Omit if no table or unauthorized; never use `isOp()` as a fallback. |

### 4.3 Wire and registration cutoffs that cross row boundaries

Protocol version `9` is not one universal layout. Each adapter must declare a complete wire contract and provider manifest:

| Range / anchor | Required contract distinction |
| --- | --- |
| 1.21 / Jade 15.1.5 | `jade:server_ping_v1` with config JSON + shearable raw block IDs only; legacy block-state-bearing request; many vanilla values are top-level NBT (`given_name`, `GrowingTime`, `Signal`, etc.), not modern stream UID byte arrays. There are no provider-ID lists to negotiate an arbitrary subset. |
| 1.21.1 / later 15.x | Legacy ping retains shearable IDs and gains block/entity provider-ID lists; stream-provider byte-array envelope applies to stream providers; block request still carries client block state. |
| 1.21.3 / Jade 16.0.4 | Primitive config map in legacy ping, provider IDs, VarInt provider IDs in requests. |
| 1.21.4–1.21.5 / Jade 17–18 | Handshake protocol 7; block request still includes block state. In 1.21.5/Jade 18, ordinary vanilla block provider registration moves from `Block` subclasses to `BlockEntity` subclasses; ObjectName and Redstone remain block-entity based, and universal storage remains block + entity. |
| 1.21.6–1.21.8 / Jade 19 | Handshake protocol 8. 19.0.1–19.1.1 send raw effect instances; **19.2.0+** (including the 1.21.8 reference) send instance + `updateTime` + `addTime`. |
| 1.21.9–1.21.10 / Jade 20 | Handshake protocol 9. Block request drops block state and adds request `CompoundTag`; entity `SyncData` also gains `CompoundTag`. Bookshelf → `shelf`, owner becomes `Component`, `ITEM_NAME` fallback, copper-golem wax and absorption arrive. Fix the local extra-state decoder before reuse. |
| 1.21.11 / Jade 21 | Protocol 9 does not imply identical codecs to 20.x. Through 21.0.1 Redstone is still top-level `Signal`; 21.1.2+ uses stream `minecraft:redstone`. Spigot R0.1 and R0.2 need different native descriptors despite sharing Jade's generation. |
| 26.1.2–26.4 / Jade 26 | Debug loot providers and the breeding `-1` in-love value appear in 26.1+. `__JadeCount` is a 26.1–26.4 contract. Villager breeding is added in 26.2; restock and trial-spawner `COOLDOWN` gating in 26.3. 26.1.2/26.2 use `FriendlyByteBuf` block-hit methods; 26.3/26.4 use `BlockHitResult.STREAM_CODEC` (verified identical bytes for that field, still separately pinned). Loot internals change again in 26.3. |

Stream responses follow Jade's `AccessorImpl.encodeAsNbt` convention: encode the provider stream into bytes and store a `ByteArrayTag` under the UID ([`AccessorImpl.java:114-120` at the 26.4 pin](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/api/AccessorImpl.java#L114-L120)). Plain response fields (`NextEggIn`, `NextScuteIn`, `NextSniffIn`, `Loot`, `Locked`, and era-specific legacy fields) must remain their native NBT types.

### 4.4 Deliberately excluded from the 25 rows

- `minecraft:fluid_storage`, `minecraft:energy_storage`, and modded progress capabilities have no vanilla Fabric-transfer server data to serve.
- Client-computed/vanilla-synced features—health/armor icons, regular spawner contents, crop progress, campfires, signs and sign wax, armor stands, item frames, paintings, horse stats, villager professions, breaking progress, harvest-tool rendering—are not new server providers.
- `jade:max_position_deviation` cannot be registered by a plugin after the game-rule registry freezes, on Paper or Bukkit. Keep JadeBridge's `max-position-deviation` config (default 21); do not classify this as a Paper-only provider or attempt an unsafe frozen-registry mutation.

## 5. Exhaustive native / reflective member ledger

### 5.1 Descriptor notation and scope rule

Names below are the **verified Mojang-named 26.4/source-level symbols** unless an era is stated. They are a complete inventory of the native capabilities the design must bind, not a claim that the same binary name exists in 1.21 R0.1. Each exact adapter ships a finite descriptor table containing:

- binary class name (`Class.forName(name, false, serverLoader)`);
- member kind (constructor/static/virtual/getter/static-getter/VarHandle);
- exact JVM descriptor, e.g. `()I`, `(I)Ljava/lang/Object;`, field `I` vs `J`, never just a friendly method name;
- expected raw assignability/modifiers and whether it is mandatory for the common spine or for one provider UID;
- upstream source pin and golden-codec fixture ID.

For R0.1, generate those binary names/descriptors from the exact BuildTools/BuildData + Mojang mapping inputs and confirm them on the running server. Never probe a list of guessed aliases during a request, and never accept a same-named field with the wrong primitive type.

### 5.2 Shared native spine and shared provider capabilities

Failure of a wire/target/registry/shearable row in this table disables the adapter. A row explicitly scoped to permission-gated or component providers instead disables every dependent UID; it must not disable unrelated pure providers.

| Capability | Exact source-level members / objects to bind | Why Bukkit alone is insufficient / validation required |
| --- | --- | --- |
| Server and world handles | Unversioned `org.bukkit.craftbukkit.CraftServer#getServer()`, `CraftWorld#getHandle()`, `CraftPlayer#getHandle()`, `CraftEntity#getHandle()`; live `MinecraftServer`, `ServerLevel`, `ServerPlayer` | Validate actual wrapper class assignability and return class. Prefer the `CraftServer` instance over global `MinecraftServer.getServer()`. |
| Live block lookup | `BlockPos` constructor/ accessors (`(III)V`, `getX/Y/Z`), `ServerLevel#isLoaded(BlockPos)`, `#getBlockState`, `#getBlockEntity`, `BlockState#hasBlockEntity/getBlock`, `BlockEntity#getClass` | Read the live loaded target without causing chunk loads. Bukkit block-state snapshots are shared only with pure Bukkit providers. |
| Registry-backed byte buffers | `io.netty.buffer.Unpooled#wrappedBuffer/buffer`, `ByteBuf#release/readableBytes`, `RegistryFriendlyByteBuf` constructor with the active `RegistryAccess`, `FriendlyByteBuf` primitive methods | Production adapters have no Netty symbolic import. Every buffer is released in `finally`; malformed decode cannot leak direct memory. |
| Native codec invocation | Adapter-mandatory: `net.minecraft.network.codec.StreamCodec#encode/decode`, `ByteBufCodecs.COMPOUND_TAG`, `ItemStack.OPTIONAL_STREAM_CODEC`, `Identifier.STREAM_CODEC` (or exact era names). Provider-scoped: `ComponentSerialization.STREAM_CODEC`, effect/other value codecs. | Validate singleton non-nullness and raw interface, then prove bytes with upstream fixtures; erased generics cannot prove value type at runtime. |
| Request NBT / response builder | `CompoundTag` getters/putters for boolean/int/byte-array, root compound encode/decode, exact tag-size accounting | Keep `CompoundTag` opaque behind adapter interfaces; preserve client `SortItems`, coordinates/`EntityId`, plain tags, stream `ByteArrayTag`s, and 16 KiB trimming. |
| Block hit decoding | 15.x–26.2 `FriendlyByteBuf#readBlockHitResult`; 26.3+ `BlockHitResult.STREAM_CODEC`; expose neutral position/direction/hit vector/inside | Golden-test negative/large positions and every direction; never insert a block-state ID in Jade 20/21. |
| Raw block registry IDs | `BuiltInRegistries.BLOCK` iteration, `getId(Block)` / `getKey(Block)`, `Block#getLootTable` exact return shape | Handshake carries numeric raw IDs, not Bukkit `Material` ordinals or namespace strings. |
| Reach inputs | `ServerPlayer#blockInteractionRange()`, `#entityInteractionRange()`, `#blockPosition()` (or a proven era-exact equivalent), `level#getGameTime()` | Preserve Jade's integer block-position squared-distance check and `(range + max(0,deviation))²`; do not silently switch to eye position. |
| Entity ID / dragon resolution | `ServerLevel#getEntity(I)`, `EnderDragon#getSubEntities()`, `Entity#getId`, targetability methods (`isRemoved`, `isSpectator`, `getVehicle`, `isPickable`, `isInvisibleTo`), armor-slot check via `EquipmentSlot.VALUES`, `LivingEntity#hasItemInSlot` | Bukkit has no global integer entity-ID lookup. Never scan entities. Preserve parent/part rules and coordinates-only rejection responses. |
| Gamemaster permission | `ServerPlayer#canUseGameMasterBlocks()Z`; 26.x `ServerPlayer#permissions()`, `#hasPermission(...)`, static `Permissions.COMMANDS_GAMEMASTER` | Mandatory if any permission-gated UID is enabled. Missing handle disables those UIDs; no op-status approximation. |
| Reloadable loot access | `MinecraftServer#reloadableRegistries()`, exact holder/`getLootTable` or `lookup().lookupOrThrow(Registries.LOOT_TABLE)` shape, `Items.SHEARS#getDefaultInstance`, `Blocks.TRIPWIRE` | Must read the live datapack-reloadable registry, not only static `registryAccess()`. Entire traversal is server-thread confined. |

### 5.3 Provider-specific native members (all 17 reflective rows)

| Row(s) | Native members beyond the common spine | Access and parity requirements |
| --- | --- | --- |
| B1 `jade:object_name` | `Nameable#hasCustomName/getDisplayName`; `ChestBlockEntity`, `ChestBlock.TYPE`, `ChestType.SINGLE`, `BlockState#getMenuProvider`, `MenuProvider#getDisplayName`; `TranslatableContents#getKey`; `BlockEntity#components`, `DataComponents.ITEM_NAME` (20+) | Do not turn a styled/translatable component into plain text. Ignore only default `container.chestDouble` pair title when falling back, exactly as upstream. Bind `ITEM_NAME` only in supporting eras. |
| B4 `minecraft:command_block` | Common gamemaster-blocks handle only if command text uses Bukkit `CommandBlock`; otherwise `CommandBlockEntity#getCommandBlock().getCommand()` | Prefer Bukkit for the string so the sole native dependency is the exact permission check. Truncate after permission succeeds. |
| B6/B7 Jukebox/Lectern | `JukeboxBlockEntity#getTheItem()`, `LecternBlockEntity#getBook()` | Return live native stacks directly to the native codec; no Bukkit serialize/deserialize round trip. |
| B8 `minecraft:redstone` | `ComparatorBlockEntity#getOutputSignal()I`; `CalibratedSculkSensorBlock.FACING`, `BlockState#getValue`, `Direction#getOpposite`, `BlockPos#relative`, `ServerLevel#getSignal(BlockPos,Direction)I` | Check target/neighbor loaded state and thread ownership before native reads. Preserve top-level `Signal` vs stream cutoff. |
| B9 `minecraft:furnace` | `AbstractFurnaceBlockEntity#cookingTimer:I`, `#cookingTotalTime:I`, `Container#getItem(I)`, `ItemStack.OPTIONAL_LIST_STREAM_CODEC` | Public fields where access-transformed, otherwise exact getter VarHandles; always slots 0,1,2 in order. |
| B10 Shelf/Bookshelf | Modern: `SelectableSlotContainer#getHitSlot(BlockHitResult,Direction):OptionalInt`, `ListBackedContainer#getItem(I)`. Historical: `ChiseledBookShelfBlock#getHitSlot(BlockHitResult,BlockState):OptionalInt`, `ChiseledBookShelfBlockEntity#getItem(I)` | Bind the exact era class/interface; do not assume `SelectableSlotContainer` exists before Shelf, and omit the value when the hit slot is empty. |
| B11 Trial cooldown | `TrialSpawnerBlockEntity#getState/getTrialSpawner`; `TrialSpawnerState.COOLDOWN`; `BlockStateProperties.TRIAL_SPAWNER_STATE` (client request gate equivalent); `TrialSpawner#getStateData/canSpawnInLevel`; `TrialSpawnerStateData#cooldownEndsAt:J` | R0.1 wrapper `CraftTrialSpawner` calls `TrialSpawnerData`; 26.4 calls `TrialSpawnerStateData`, and its config nested class changed too. Bind only required cooldown members, but verify exact owner/return type. |
| B12/E11 ItemStorage + collector | `RandomizableContainer#getLootTable`; `ContainerEntity#getContainerLootTable`; `BaseContainerBlockEntity#lockKey`, `LockCode.NO_LOCK`; `Player#isCreative/isSpectator/getEnderChestInventory`; `ChestBlock#getContainer`; `WorldlyContainerHolder#getContainer`; `AbstractHorse#inventory`; `Container#getContainerSize/getItem` | Container reads stay on the owning thread. Never expose locked/unresolved-loot contents. `Player` and `ArmorStand` are explicit exclusions. |
| B12/E11 item identity/filter/codec | `ItemStack#isEmpty/count/copyWithCount/getItem/getComponentsPatch/applyComponents/has/hasNonDefault/getOrDefault/set`; `DataComponents.{CUSTOM_DATA,TOOLTIP_DISPLAY,ITEM_MODEL,CUSTOM_MODEL_DATA}`; `TooltipDisplay#hideTooltip`; `CustomData#{matchedBy,copyTag,update}`; `ViewGroup` framing | Use native `(Item, DataComponentPatch)` equality as the grouping key. Preserve optional group ID/extra compound and extension ID `minecraft:item_storage.default`. Port only era-valid component/filter names. |
| B13/E12 debug loot | Common gamemaster-permission handles; block `RandomizableContainer#getLootTable/getLootTableSeed`; entity `Entity#getLootTable():Optional` | Enable only in Jade 26.1+ contracts. Seed is signed 64-bit long, not VarInt. |
| E1 `animal_owner` | Era owner getter (`OwnableEntity#getOwnerUUID` or 26.x `#getOwnerReference`, `EntityReference#getUUID`); `ServerLevel#getEntity(UUID)`; `Entity#getCustomName/getDisplayName/getName`; `Component#literal`; `MinecraftServer#services`, `services().nameToIdCache().get(UUID)`, `NameAndId#name`, `services().profileResolver().fetchById(UUID)` | Online name precedence is custom name → player display name → entity type name. Only immutable UUID work goes async. Historical profile-service signatures require their own descriptors. |
| E2 `potion_effects` | `LivingEntity#getActiveEffects()`, `MobEffectInstance#isVisible/getEffect`, `Holder#unwrapKey`/value or exact mob-effect registry key lookup, `MobEffectInstance.STREAM_CODEC`, era list codec | Neutral event tracker uses Bukkit entity + effect key, eliminating `CraftPotionEffectType.bukkitToMinecraftHolder`. Native codec failure disables the UID rather than emitting partial list entries. |
| E5 `villager_restock` | `Villager#getOffers`, `MerchantOffer#getUses` (if not using Bukkit recipes), `Villager#numberOfRestocksToday:I`, private `Villager#lastRestockGameTime:J` | Use `privateLookupIn` + `VarHandle` with exact `J` type for the timestamp. R0.1 owner is the mapped villager class; never hardcode `Villager` there. |
| E6 `next_entity_drop` | `Chicken#eggTime:I` / exact Bukkit equivalent, private `Armadillo#scuteTime:I`, `Sniffer#getBrain`, `Brain#getTimeUntilExpiry(MemoryModuleType):J`, static `MemoryModuleType#SNIFF_COOLDOWN` | Private `scuteTime` uses exact `I` VarHandle. No Bukkit `MemoryKey` substitute exists for `SNIFF_COOLDOWN`; do not infer it from entity age or ticks. |
| E8 `pet_armor` | `Mob#getBodyArmorItem()` + common optional stack codec | Return no value for empty stack. Bind to `Mob` applicability while letting empty-stack omission handle mobs without body armor. |

### 5.4 Existing reflection that the HYBRID provider should eliminate

| Existing member in `Nms` / provider | New path | Why the replacement is sound |
| --- | --- | --- |
| `Tadpole#getTicksLeftUntilAdult()I` | Bukkit `Tadpole#getAge()` and `max(0,24000-age)` | Official R0.1 `CraftTadpole` exposes the same live `age` field through Bukkit. CraftBukkit's metamorphosis cancellation resets age to 0, so reading live Bukkit age preserves that edge case. |
| `BrewingStandBlockEntity#fuel:I`, `#brewTime:I` | Bukkit `BrewingStand#getFuelLevel/getBrewingTime` | Official `CraftBrewingStand` directly wraps those fields. |
| `Animal#inLove/isInLove/getAge`, villager/allay breeding fields | Bukkit `Animals`, `AbstractVillager`, `Allay` | Official `CraftAnimals` and `CraftAllay` expose live fields/methods; Bukkit shields R0.1 `EntityAnimal` vs R0.2 `Animal`. |
| `CopperGolem#nextWeatheringTick:J` | Bukkit `CopperGolem#getNextWeatheringTick()` | Official `CraftCopperGolem` returns the exact field. Compare against `-2L`; Paper's pinned [`CopperGolem.java.patch`](https://github.com/PaperMC/Paper/blob/a9c57203d755e7d713cc5d3026f01a9526d9bfca/paper-server/patches/sources/net/minecraft/world/entity/animal/golem/CopperGolem.java.patch) also preserves `IGNORE_WEATHERING_TICK=-2L` and `UNSET=-1L`. |
| `ZombieVillager#villagerConversionTime:I` | Guarded Bukkit `ZombieVillager#getConversionTime()` | Official Bukkit API exposes the conversion state and throws if read while not converting; guard first. |
| `LivingEntity#getAbsorptionAmount()` for E10 | Bukkit `LivingEntity#getAbsorptionAmount()` | E10 only needs the float value; health/armor remain client-synced. |
| `CraftPotionEffectType.bukkitToMinecraftHolder` in `EffectTimes` | Effect resource-key string in the neutral event clock | Removes a CraftBukkit conversion and the Bukkit/NMS map-key mismatch. |

`Armadillo#scuteTime` and `Villager#lastRestockGameTime` remain genuinely reflective; so do the loot internals below.

### 5.5 Shearable-loot descriptor eras

The handshake's shearable list is common infrastructure, not a reason to mark all 25 rows reflective. It is nevertheless one of the highest-drift native components. Pinned Jade [`LootTableMineableCollector` (26.4)](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/harvest/LootTableMineableCollector.java) and [`CommonProxy.isCorrectConditions`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/util/CommonProxy.java#L553-L565) establish the modern algorithm.

| Era | Fields / types and algorithm that must be bound separately |
| --- | --- |
| Jade 15.1.5 | Private `LootTable#pools`, `LootPool#entries`, `CompositeEntryBase#children`, entry `conditions` list, `NestedLootTable#contents:Either`, `AnyOfCondition` superclass `terms` list; `MatchTool#predicate`; `SHEARS_DIG` dig-ability accessor; shears tool/component mining-speed skip; explicit tripwire addition. Retain the historical collector's cycle/depth bounds. |
| Jade 15.x–21.x | Pin each release. At the 21 anchor, nonempty `ShearsToolHandler.test(defaultBlockState)` causes a skip; traversal uses `pools`, `entries`, `children`, entry `conditions:List`, nested `contents:Either`, and single-condition / recursive `AnyOfCondition.terms` evaluation; pool conditions are not consulted and `execute` does not append tripwire at that anchor. Do not copy 26.4's unconditional tripwire rule backward. |
| [Jade 26.1.2](https://github.com/Snownee/Jade/blob/e66ed2f7bc17b60a76219e6f914d7ff3fb667661/src/main/java/snownee/jade/addon/harvest/LootTableMineableCollector.java#L43-L102) | `Block#getLootTable():Optional`; pool `conditions:List` **is** consulted; entry `conditions:List`; nested `contents:Either`; `AnyOfCondition.terms:List`; predicate class `net.minecraft.advancements.criterion.ItemPredicate`; explicit tripwire addition. |
| [Jade 26.2](https://github.com/Snownee/Jade/blob/747effeddcea3094b940772c7963c272bb2a07df/src/main/java/snownee/jade/addon/harvest/LootTableMineableCollector.java#L43-L96) | Entry `conditions:List` only (upstream skips pool conditions); nested `contents:Either`; `AnyOfCondition.terms:List`; predicate moves to `net.minecraft.advancements.predicates.ItemPredicate`; explicit tripwire addition. |
| Jade [26.3](https://github.com/Snownee/Jade/blob/7c57c36d4fd01ee8e0236329d485824b61f75865/src/main/java/snownee/jade/addon/harvest/LootTableMineableCollector.java#L43-L102)–[26.4](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/harvest/LootTableMineableCollector.java) | Private `LootTable#pools`, `LootPool#entries`, singular `LootPool#condition:Optional<Holder<LootItemCondition>>`, singular `LootPoolEntryContainer#condition` of the same optional-holder shape, `CompositeEntryBase#children`, `NestedLootTable#value:HolderSet<LootTable>` (iterated as `Holder<LootTable>`), `AnyOfCondition` superclass `terms:HolderSet<LootItemCondition>`; `MatchTool(Optional<ItemPredicate>)#test(shears)`; explicit tripwire addition. An empty pool returns false; a present matching pool condition short-circuits true; otherwise entries are traversed. Composite children and nested tables recurse before a leaf entry's singular condition is tested. |

Always iterate `BuiltInRegistries.BLOCK`, resolve tables through the **current reloadable** loot registry, use an unmodified default shears stack, and preserve upstream iteration order before mapping to raw integer IDs. Add an identity-based active recursion set plus explicit depth/node/work caps for malicious/cyclic datapacks. Exceeding a safety bound or missing any field is a collector failure, not “no shearable blocks.”

## 6. Wire, security, and lifecycle invariants to preserve

The Bukkit refactor must retain the security model in `ARCHITECTURE.md` and `JADE_PROTOCOL.md`, including where current adapters diverge:

1. **Channels and sessions:** only the era-correct incoming/outgoing `jade:*` channels; no session before a valid handshake; protocol mismatch sends `jade.protocolMismatch` and opens no session; drop all session/rate/profile/effect state on quit/disable. Preserve deferred server handshake until `PlayerRegisterChannelEvent` registers the outgoing channel, and legacy join/channel ping behavior.
2. **Untrusted input:** reject empty or >32 KiB incoming payloads before native decode; cap collection/string/NBT depth and provider count (256); reject unknown/duplicate provider IDs, invalid counts/enum IDs, malformed UTF/NBT, ref-count/codec errors, and any trailing bytes.
3. **No target oracle or chunk loading:** resolve entities only by `ServerLevel#getEntity(int)` and dragon parent parts; check thread/region ownership before reads; require loaded target/neighbor chunks and `(interactionRange + deviation)²` reach. Out-of-reach/unloaded/non-targetable requests receive coordinates only; a missing entity receives no response.
4. **Targetability:** preserve removed/spectator/own-vehicle/non-pickable-dragon/invisible-without-armor exclusions by exact era. Never “simplify” these to `entity.isValid()` alone.
5. **Authorization before disclosure:** command and debug loot providers evaluate exact native gamemaster semantics before reading/encoding protected values. Locked and unresolved-loot containers expose only the expected boolean marker, never item data.
6. **Bounded output:** per-provider isolated scratch buffer copied to `ByteArrayTag`; preserve plain-tag exceptions; apply Jade's 16 KiB `ReceiveDataPacket.removeLargest` algorithm (at most ten rounds, largest child, descending into compounds) before send. Keep storage scan/view caps and profile cache/in-flight bounds.
7. **Failure taxonomy:** a gameplay exception in one provider is isolated and rate-limited in logs. A missing/mistyped descriptor, codec invariant failure, or linkage error is a **compatibility failure**: wrap all reflective `Throwable` appropriately at the adapter boundary (while rethrowing VM-fatal errors), quarantine the UID/adapter, and never convert it into `-1`, `0`, empty item data, or an empty shearable list as proof of compatibility.
8. **Legacy negotiation limit:** Jade 15.1.5 has no provider-ID lists. A claimed full-profile 15.1.5 adapter must have all capabilities for that profile; it cannot silently omit a broken provider and still call the handshake truthful. Later ping/handshake eras build their provider-ID lists only after each UID's descriptors and golden fixtures pass.
9. **Reload truthfulness:** if a resource reload invalidates shearables or reloadable provider state, rebuild into a complete immutable snapshot and swap it atomically on success. Active clients cache handshake shearables/provider IDs: push an era-correct server handshake/ping refresh only where the pinned client accepts an unsolicited refresh and matching-client tests prove the update. Jade 26.4 does so in [`ServerHandshakePacket.handle` (`:41-49`)](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/network/ServerHandshakePacket.java#L41-L49). If rebuild or refresh fails—or an era has no safe refresh—suspend service/clear sessions rather than serving stale or empty IDs or assuming the client will spontaneously re-handshake.

## 7. Recommended architecture

### 7.1 Module and classloading layout

```text
bukkit-plugin (Java 21, plugin.yml, api-version '1.21')
├── bootstrap / coordinate parser / default-denied selector
├── bukkit-core (compiled against oldest common 1.21 Bukkit API + JDK)
│   ├── PlatformFacade (Bukkit scheduler, JUL, metadata, commands, ownership)
│   ├── sessions, configurable rate limits, handshake deferral, update lifecycle
│   ├── neutral ResourceId, provider manifest/order, bounded wire primitives
│   ├── trimming and neutral request/response DTO interfaces
│   └── pure provider SPI (no NMS, Craft, Paper, Netty, Adventure, or SLF4J)
├── provider-era packs (unique packages; era Bukkit API + JDK; --release 21)
│   ├── eight pure providers where present in that Jade era
│   └── typed Bukkit portions of reflective providers
└── exact native adapters (unique packages; string descriptors + cached handles)
    ├── Bukkit26_4MojangAdapter / descriptors-26.4-r0.1-mojang.properties
    ├── Bukkit1_21_11R0_2MojangAdapter / descriptors-...
    ├── Bukkit1_21_11R0_1SpigotAdapter / descriptors-...
    └── one explicitly pinned coordinate per additional supported layout
```

Rules:

- The outer plugin loads **no** adapter via eager `ServiceLoader` discovery and scans no provider classes with reflection. A static coordinate→class-name map selects exactly one class, then calls `Class.forName(selectedName, true, pluginClassLoader)`.
- Every adapter/provider class file is major 65. For 1.21-era APIs, compile with JDK 21 `--release 21`. For 26.x API JARs whose own classes are newer, use a JDK 25 compiler with `--release 21`, as the existing 26.4 experimental compile already demonstrates. This proves Java 21 bytecode emission, **not** Spigot runtime compatibility; a Java 25 host can load major-65 classes, subject to server/remapper qualification.
- Compile `bukkit-core` against the oldest common API and run a binary API check against every era API JAR. Put newer Bukkit types (`CopperGolem`, Shelf APIs, etc.) only in lazy era packs; otherwise even a “pure Bukkit” JAR can throw `NoClassDefFoundError` while loading all classes on an older server.
- `spigot-api` is a practical published superset coordinate (the existing bootstrap uses it non-transitively), but production source/bytecode policy is **Bukkit-only**: no `org.spigotmc` API calls. Validate CraftBukkit separately rather than assuming Spigot API extensions exist there.
- Keep the existing JDK-only handshake codecs as candidates for reuse after upstream golden tests. Replace NMS `Identifier` in `Settings`, `JadeProvider`, and core manifests with a small validated JDK `ResourceId` type. Refactor configurable rate/deviation settings rather than reusing hardcoded legacy policy constants.
- Avoid NMS-typed `invokedynamic` lambdas/proxies and `StreamCodec.composite` method references in common bytecode. Implement composite framing with neutral Java loops and an adapter `NativeCodec` invocation wrapper; this avoids embedding mapped functional descriptors in bootstrap methods.

### 7.2 Runtime coordinate and registry sketch

`MinecraftVersionDetector` currently strips `-R…`, which is correct for extracting MC but loses a required selector dimension. Retain all raw values and construct:

```text
AdapterCoordinate = (
  artifactKind = BUKKIT_FAMILY,
  family = SPIGOT | CRAFTBUKKIT,
  minecraftVersion = exact "1.21.11" | "26.4" | ...,
  apiRevision = exact raw getBukkitVersion(), including -R0.x-SNAPSHOT,
  descriptorEra = explicit qualified mapping/schema ID,
  jadeContract = exact protocol/provider manifest ID,
  javaFloor = 21 | 25
)
QualificationRecord = AdapterCoordinate
  + exact implementation version/build commit from getVersion()
  + BuildTools / BuildData / Bukkit / CraftBukkit / Spigot commits
  + actual server JAR SHA-256 and qualification JDK
```

Selection order:

1. Read only Bukkit `Server#getName()`, `getVersion()`, `getBukkitVersion()`, and `Runtime.version().feature()`.
2. Classify derivatives first (`Folia`, `Purpur`, `Paper` remain ineligible for this artifact), then exact Spigot vs CraftBukkit using strictly validated official `getVersion()` build formats plus `getName()`; Spigot can still report the name `CraftBukkit`, so `getName()` alone never selects a family. Unknown or custom identities fail closed.
3. Extract `(MC: x.y.z)` where present and cross-check it against the exact version prefix of `getBukkitVersion()`; reject disagreement or ambiguity. Do **not** use Paper's `getMinecraftVersion()`.
4. Match the complete coordinate—never prefix match, choose the nearest version, or equate Paper `R0.1` with Spigot `R0.1`.
5. Confirm the tuple's evidence registry permits activation, then load only the selected class and resolve its common spine + per-provider capabilities before registering Jade channels.
6. Record the actual implementation build string in diagnostics. Because Bukkit does not expose a trustworthy runtime server-JAR digest on every bootstrap, CI binds that exact build/commit string to the supplied JAR SHA-256; runtime handles/codec self-tests remain mandatory even for a known string.

For the existing evidence registry, sketch—do not implement in B0-R—an `artifactKind` and coordinate/descriptor-schema dimension so a Paper lifecycle tuple cannot accidentally authorize this lane. Retain its mandatory eight evidence categories and default-denied behavior. Existing rules still require handshake + requests PASS for new non-Paper tuples and threading PASS for Folia. Make visible-behavior/provider parity a release gate for every advertised Bukkit-family row, not merely a documentation aspiration.

### 7.3 Neutral core ↔ native adapter boundary

The current `ProviderRegistry` keys NMS class literals and the request handlers expose `ServerPlayer`, `BlockState`, `Entity`, `CompoundTag`, and `RegistryFriendlyByteBuf` in public contexts. Replace that with neutral interfaces along these lines (illustrative, not proposed exact source signatures):

```java
interface NativeRuntime extends AutoCloseable {
    BlockRequest decodeBlock(Player player, byte[] payload, ProviderCatalog providers);
    EntityRequest decodeEntity(Player player, byte[] payload, ProviderCatalog providers);
    BlockTarget resolveBlock(Player player, BlockHit hit);       // loaded/owned/reach policy stays explicit
    EntityTarget resolveEntity(Player player, int id, int part); // null means no response
    ShearableSnapshot rebuildShearables();                       // server thread; all-or-nothing
    NativeCapabilities capabilities();
}

interface ResponseData {
    boolean clientBoolean(String key, boolean fallback);
    void putInt(String key, int value);
    void putBoolean(String key, boolean value);
    void putStream(ResourceId uid, byte[] bytes);
    byte[] encodeTrimmed();
}

interface NativeValueCodec {
    byte[] itemStack(Object nativeStack);
    byte[] component(Object nativeComponent);
    byte[] effectList(List<TimedNativeEffect> effects, EffectWireEra era);
}
```

Provider manifests contain neutral UIDs, registration ordinal, priority, wire era, and an applicability predicate/binding. Pure rows bind to explicit Bukkit types; reflective rows bind to validated live classes (`Class#isInstance`) and opaque native target accessors. This reproduces Jade's block + block-entity hierarchy merge where applicable without putting mapped class literals in shared bytecode. Distinct provider instances receive deterministic sequential wire IDs in manifest order; only successfully validated UIDs enter the handshake (subject to the 15.1.5 limitation above).

Primitive VarInt/bool/float/long/UTF framing can be JDK code tested against upstream bytes. Registry-sensitive `ItemStack`, `Component`, `MobEffectInstance`, `Identifier` where native registry semantics matter, request/response `CompoundTag`, and block-hit codecs remain native adapter operations. Native values are opaque `Object`s confined to the adapter call; common code never downcasts or serializes them through Bukkit.

### 7.4 Handle resolution and execution

- Resolve capabilities once per selected adapter initialization, with initialization disabled during class probes. Cache strongly typed wrapper objects around `MethodHandle`/`VarHandle`; perform no `Class.forName`, `getDeclaredMethod`, or field lookup per request.
- Check exact JVM method/field descriptors, static vs instance kind, raw return assignability, and enum/singleton identity. For private fields, use `MethodHandles.privateLookupIn` + `findVarHandle`/`findGetter`; do not use `Unsafe`. Craft/NMS packages are normally unnamed-module classpath code, but `InaccessibleObjectException`/security failures still fail that capability cleanly.
- Validate codec handles using known non-empty fixtures at startup where registries are ready (and again in qualification against upstream bytes). A non-null static field alone is insufficient.
- Invoke on the server/owning thread only. Release every Netty buffer in `finally`, including rejected requests and provider failures. Store no `BlockState`, native entity, level, or buffer beyond the request callback.
- Materialize at most one Bukkit `BlockState` per block request, lazily on first pure provider that needs it; use `BlockData` directly for hopper state and native targets directly for reflective providers. A denied command-block check must return before any `getState()` snapshot can copy command text. Do not take a separate snapshot per provider.

### 7.5 Lifecycle, threading, reload, commands, and update service

**Spigot/CraftBukkit threading.** Bukkit plugin-message callbacks are expected on the primary server thread, but enforce that assumption structurally. If a callback is not primary-thread, hand the immutable player UUID + payload copy to `Bukkit.getScheduler().runTask`, re-resolve the online player, and recheck session/rate/adapter generation before any world read. The Bukkit-family ownership facade requires primary thread for every block/entity/profile-cache access. Per-player “retired scheduler” behavior becomes an online/UUID/generation check on the single-thread scheduler. This does **not** implement Folia; Folia remains a separate family requiring region schedulers, movement/disconnect stress tests, and its threading evidence gate.

**Async work.** Only profile resolution and HTTP update checks run asynchronously, with bounded executors/queues and immutable inputs. They never touch Bukkit/NMS/world state off-thread. Completion delivery goes through the facade and is discarded if the adapter generation closed or player disconnected. Shutdown cancels tasks, invalidates generations, clears sessions/effect/profile state, unregisters channels/listeners, and closes buffers/executors without waiting on the server thread for network I/O.

**Resource reload.** Bukkit's official `ServerLoadEvent` fires after startup or reload (`STARTUP`/`RELOAD`), but it is not Paper's dedicated resources event. Use it as an invalidation trigger, and also compare the identity/generation of the live reloadable loot registry on the server thread at a cheap periodic check and before accepting a handshake after activity. Qualification must prove that the chosen holder/registry identity or native generation signal actually changes after `/minecraft:reload` on each exact family; if none is observable, that target needs an explicit native reload hook or remains unqualified. Command-preprocess events may be an optional hint only—they are cancellable and do not prove a reload succeeded. Rebuild synchronously on the server thread into an immutable snapshot, verify required anchors such as the stone table and tripwire rule for that Jade era, then atomically swap. Refresh already-connected clients with a fresh era-correct server handshake/ping only when the pinned client handler and visible-client tests prove unsolicited refresh works (as 26.4's `ServerHandshakePacket.handle` does). On rebuild/refresh failure, or for an era with no safe refresh path, suspend the adapter and clear sessions rather than retaining stale or empty data.

**Commands and output.** Declare `/jadebridge` and `jadebridge.admin` in `plugin.yml`; implement `status | providers | reload | update | debug [on|off]` with Bukkit `CommandExecutor`/`TabCompleter` and the same permission and behavior semantics. Use JUL and plain Bukkit sender messages in this artifact. A config reload retains the documented rule that rate-limit changes apply to new sessions unless intentionally versioned otherwise.

**Updates and release metadata.** Use the facade's exact MC version and `getDescription().getVersion()`, retain all existing URL/SemVer/HTTPS/cache validation, and add an explicit artifact/loader dimension. Do not guess Modrinth loader tags or offer a Paper artifact to Bukkit-family servers. Until matching Bukkit/Spigot/CraftBukkit release metadata is published and tested, manual `/jadebridge update` should report that no compatible release channel is configured rather than falling back to `paper`.

**Plugin reloads.** Avoid JVM-static mutable adapter state (`ShearableBlocks.blocks`, `EffectTimes.active`, `PlayerNames` static maps). Instance-scope all state to the selected adapter so disable/classloader replacement cannot leak old handles or sessions. Qualify normal stop/start and the server's supported reload path separately; unsupported third-party hot-loaders are not a compatibility promise.

### 7.6 Build and artifact controls

Add Bukkit-family Gradle modules without changing normal Paper release tasks:

- `compileOnly` exact era `spigot-api` with `transitive=false` (or an exact official Bukkit API artifact in a controlled repository), plus JDK; no Paperweight, Paper API, Adventure, SLF4J, Netty, CraftBukkit, or mapped server dependency on production compile classpaths.
- Descriptor-generation and upstream-codec fixture tools live in a separate qualification project. They may consume mappings/server fixtures, but their outputs are only small text descriptors and golden byte fixtures; no server classes enter plugin output.
- Verify every `.class` is major 65; there are no duplicate class entries; no multi-release/version-specific hidden classes; and no nested second-plugin descriptor/payload in the Bukkit artifact. Exact-server startup must also confirm acceptance of the outer `api-version: '1.21'` descriptor on every claimed 26.x family/revision.
- Scan both JAR entries and the **constant-pool reference kinds**. Forbid bundled `org/bukkit/**`, `org/spigotmc/**`, `io/papermc/**`, `net/minecraft/**`, `com/mojang/**`, `io/netty/**`, and server implementation packages; forbid symbolic class/method/handle/invokedynamic references to Craft/NMS/Netty/Paper while allowing intentional descriptor **string resources/Utf8 data**. A naive substring grep would reject valid descriptors, while an entry-only scan would miss accidental symbolic linkage.
- Enforce a third-party shading allow-list (for example relocated bStats only), common-Bukkit binary API checks across every era, reproducible JAR SHA-256 reporting, and no server/API JAR in Git. Confirm any distribution/licensing obligations independently; this note makes no legal clearance claim.

## 8. Qualification and evidence plan

### 8.1 Four distinct test levels

| Level | What proves it | What it does **not** prove |
| --- | --- | --- |
| Pure core unit tests | JDK/Bukkit-only API check; handshake/ping layouts; malformed bounds; sessions/rate/ownership facade; all 8 pure providers with mocks at the Bukkit boundary; neutral effect-clock event semantics | Actual Craft wrapper behavior, NMS codec bytes, or server loading |
| Upstream golden codec/descriptor tests | Small qualification-only harness uses the pinned Jade/vanilla codec to generate independent bytes and expected provider values; plugin adapter must match byte-for-byte and reject mutations/trailing data | Real plugin classloader/remapper or visible tooltip behavior. Same-codec round trips alone are explicitly insufficient. |
| Exact real-server black-box matrix | Same Bukkit-family JAR SHA-256 on separate clean Spigot **and** CraftBukkit fixtures; exact BuildTools/JAR/JDK; startup, descriptor self-test, reload, disable/restart, no linkage/buffer/thread errors; negative unsupported-build cells | Matching Jade-client UI unless a real client exchange is also run |
| Matching Jade client validation | Exact client/mod version and protocol; channel-order race, mismatch, representative block/entity requests, each advertised UID's visible value, permissions, reach, >99 storage, datapack reload | Sibling versions/families/builds or Folia threading |

Every provider needs positive, absent/zero, and malformed/authorization cases. Mandatory semantic cases include:

- hopper unpowered vs powered, full vs non-full/empty beehive, brewing zero/active;
- baby vs adult/age-locked applicability, tadpole cancelled metamorphosis reset, no zombie growth false positive;
- 26.1+ animal in love (`-1`), pre-26.1 positive-age-only behavior with no `-1` sentinel, positive breeding cooldown, 26.2 villager gate, allay `Integer.MAX_VALUE` exclusion;
- zombie-villager not converting vs converting;
- copper golem `-2L` waxed vs `-1L` unset and an actually empty `Unit` byte array;
- absorption 0 vs positive;
- cancelled potion event, non-overriding `CHANGED`, remove/reapply, invisible effects, and pre-plugin/NBT-loaded `(0,0)` clocks;
- double chest custom/default title, `ITEM_NAME`, locked/unresolved-loot/double/ender storage, hidden/clear-marker items, component-distinct stacks, count 99/100 and `__JadeCount`;
- non-op gamemaster-level permutations, creative/spectator lock behavior, and denied command/loot requests;
- cancelled `VillagerReplenishTradeEvent`, 0/1/2 restocks, armadillo drop/death conditions, sniffer memory expiry, trial spawner wrong state vs cooldown and disallowed level;
- datapack override that adds/removes a shearable block, nested/cyclic table bounds, and failed reload suspension;
- Jade 20 and 21 real/upstream block request captures specifically proving no block-state ID is consumed.

### 8.2 Evidence cell contents

Each proposed registry tuple retains the roadmap's separate **build, artifact, startup, shutdown, handshake, requests, visible behavior, threading** fields and adds the Bukkit coordinate/descriptor schema. Store outside Git or in small text metadata: server/plugin/JDK hashes, BuildTools and all four source commits, exact descriptor-resource hash, Jade version/commit, CI/manual evidence links, provider manifest, and failure/negative results. Server JARs and large captures stay out of Git.

The base 15-version catalogue × Spigot/CraftBukkit is **30 family/version cells**, not one “Bukkit” cell. Advertising historical 1.21.11 R0.1 in addition to current R0.2 adds separate cells for each advertised family. Unavailable or unsupplied fixtures stay blocked/excluded; no result transfers between Spigot and CraftBukkit, R0.1 and R0.2, neighboring Minecraft patches, or Paper.

## 9. Ordered implementation / rollout plan

### Phase B1 — Extract the neutral core without changing claims

1. Add the separate `plugin.yml` Bukkit entry point/facade, JUL/metadata/Bukkit commands, neutral `ResourceId`, instance-scoped sessions/effect/profile/shearable state, and oldest-common-API checks.
2. Split the 19 root tests into pure-core vs native-fixture tests so `TestEnv` and Paper/NMS do not leak into the core module.
3. Port JDK ping/handshake/trimming/rate code only with independent upstream golden fixtures; fix the Jade 20/21 block request layouts before declaring those eras reusable.
4. Keep all four normal Paper releases, the experimental Paper nested lane, and the 15 Paper registry entries unchanged as controls.

**Exit:** pure build/tests/package/API scans pass; no non-Paper tuple is enabled yet.

### Phase B2 — Prove one modern Mojang-named vertical slice on 26.4

Use the observed official 26.4 manifest revisions (or a newer explicitly re-pinned set) and exact permitted BuildTools-produced Spigot and CraftBukkit JARs on Java 25. Start with the mandatory native spine and all-or-nothing shearable reload snapshot. Then enable rows in three auditable batches:

| Batch | Rows | New risk retired |
| --- | --- | --- |
| B2a — pure providers | B2, B3, B5; E3, E4, E7, E9, E10 (**8**) | Java-21-on-Java-25 plugin loading, Bukkit wrapper semantics, basic block/entity requests, handshake ordering, pure UID/primitive values |
| B2b — native value/container spine | B1, B6, B7, B9, B10; E1, E2, E8, E11 plus B12 (**10**) | `Component`, NMS `ItemStack`/components, storage grouping/counts, profile/effect lifecycle, `ViewGroup` bytes |
| B2c — native timers/permissions/debug | B4, B8, B11, B13; E5, E6, E12 (**7**) | Private VarHandles, brain memory, live restock/spawner clocks, exact gamemaster gates, debug loot values |

**Exit per exact family/build:** common spine and enabled-row descriptors pass; clean startup/shutdown/reload; matching Jade 26.4 handshake and block/entity requests PASS; each advertised row has golden and visible-client evidence before full 25-row support is claimed. A partial batch remains explicitly partial and advertises only its validated UIDs.

### Phase B3 — Prove the mapping selector on both 1.21.11 layouts

Before backporting the whole catalogue, implement the same pinned Jade 21.1.6 contract for:

1. a permitted archived/exact 1.21.11 **R0.1** fixture at the audited BuildData/CraftBukkit mapping generation; and
2. current exact 1.21.11 **R0.2** build 4598 revisions on Java 21.

Generate separate descriptor resources and run the same wire/provider golden suite plus real-server/client gates. Include corrected `minecraft:redstone` and the corrected no-block-state Jade 21 request codec. If the historical R0.1 binary cannot be obtained through permitted means, leave it unqualified and record the blocker rather than substituting an unofficial or guessed JAR.

**Exit:** identical Bukkit-facing behavior with two disjoint native descriptor sets; no runtime alias guessing. This is the decisive test that the design is genuinely cross-mapping rather than merely Paper without Paper imports.

### Phase B4 — Backport one exact contract at a time

Proceed by coherent wire/provider cuts, not by copying one `PlatformCompat` everywhere:

- 1.21/Jade 15.1.5 (including its non-negotiable provider-list limitation), later 15.x, and 16.0.4 legacy ping layouts;
- 17–18 protocol 7 and the 1.21.5 block→block-entity registration change;
- 19 protocol 8 on both sides of the 19.2.0 effect cutoff;
- 20 protocol 9 and its new provider/UID/request-NBT contracts;
- 26.1.2, 26.2, and 26.3 with their individual hit, loot, breeding, restock, and trial-spawner gates.

Pin every intermediate Jade release and exact BuildTools fixture. Keep 1.21.2, 26.1, and 26.1.1 excluded unless new target research justifies adding them. Test any additional claimed host JDK separately; “Java 21+” is a floor, not proof for every newer JVM.

### Phase B5 — Release policy and other families

Only after exact-cell evidence passes should update metadata and release notes advertise Bukkit-family coordinates, with `artifactKind` keeping Paper and Bukkit downloads distinct. Purpur and Folia remain independent roadmap tracks: no Paper- or Bukkit-family evidence transfers to them, and Folia still requires the full multi-region threading gate.

## 10. Top risks

| Rank | Risk | Why it is material | Required mitigation / residual gate |
| ---: | --- | --- | --- |
| **1** | **Mapping-era, private-member, and reloadable-loot drift** | Same MC 1.21.11 has R0.1 mixed mapped names and R0.2 unobfuscated names; strings bypass javac checks; private fields and loot shapes changed even across 26.1–26.4; datapack reload replaces live registries. A wrong raw type or fallback can corrupt output or silently disable harvest behavior. | Finite generated descriptor sets keyed by MC + family + API revision + schema; exact JVM type checks and cached handles; no runtime alias guessing; real R0.1/R0.2 pilot; server-thread all-or-nothing reload snapshots; exact-build negative tests. Residual risk remains for every new server commit until qualified. |
| **2** | **Era-specific wire/semantic parity defects and missing visible-client proof** | Protocol 9 spans different requests/providers; the existing 20/21 decoders already contain an extra field; effect clocks are currently broken; storage/effect/loot/UID cutoffs are easy to “almost” match. Server startup and self-round-trip tests have repeatedly not implied Jade decode/tooltips. | Immutable per-release Jade pins; independent upstream/real-client golden bytes (not self-round trips); fix known defects before porting; per-row positive/negative/security cases; matching-client handshake/request/visible-tooltip evidence for every advertised contract. |
| **3** | **Cross-family lifecycle, packaging, Java-floor, and exact-build qualification** | Current lifecycle/commands/update/threading link Paper; newer Bukkit types can break old classloaders even without NMS; 26.x needs a JDK 25 compiler to emit Java 21 classes; Spigot and CraftBukkit have distinct loader/remapper/build evidence and moving BuildTools inputs. | Typed common facade; flat lazy uniquely named Java-21 adapters; oldest-common API and constant-pool checks; separate Paper packaging; zero bundled server classes; exact BuildTools/JAR/JDK SHA evidence on both families, reload/shutdown tests, default-denied registry and blocked missing fixtures. |

Secondary risks—reflective codec overhead/direct-buffer leaks, async profile-cache memory growth, malicious cyclic datapacks, and server `/reload` classloader leakage—are controlled by cached handles, strict `finally` release, bounded instance-scoped caches/traversal, and shutdown generation tests, but remain explicit qualification checks rather than assumptions.

## 11. Final feasibility boundary

The evidence supports proceeding with **HYBRID**, not a pure-Bukkit rewrite and not a remap toggle:

- **8 `PURE_BUKKIT` / 17 `REFLECTIVE` / 0 `PAPER_ONLY` / 0 `UNDETERMINED`** across all 25 rows;
- no provider requires a Paper-only gameplay API, but the shared Paper host layer must be replaced for this artifact;
- common NMS/Craft capabilities and 17 provider rows can be isolated behind exact, validated adapter descriptors without bundling or compiling against a server implementation;
- a Java 21 outer/core and Java 21 adapter bytecode can serve both Java 21 and Java 25 hosts, with era-appropriate compilers/API checks;
- the design is **research-complete for an implementation pilot**, while every Spigot/CraftBukkit runtime coordinate remains **unqualified and fail-closed** until its own build, artifact, lifecycle, handshake, request, and visible-provider gates pass.

## Appendix A: Complete literal server-touchpoint ledger

This lossless per-file expansion of §2.1 lists all **184 files** and **1,274 disjoint matching lines** at baseline `d4eda5fdb3c7b6fa01ffa0a27032806b68ee8359`. It scans every `git ls-files` path ending in `.java` or `.gradle`, line by line, for `net[.]minecraft`, `org[.]bukkit[.]craftbukkit`, `io[.]papermc[.]paper|com[.]destroystokyo[.]paper`, and `org[.]spigotmc`; no line matches two categories. Ranges are one-based and inclusive. Empty groups (`target26-test`, `bootstrap-test`) are omitted here but explicit in §2.1. This is the complete **literal** scan, not a claim that regexes capture inherited API linkage; §2.2 records that additional semantic coupling.

SHA-256 of the fenced ledger payload (including its final newline): `7c84c04632648eef21ae4949617ac95d33d7656cf387d029667f9c6ba16357c6`.

```text
GROUP core-main — 273 lines / 48 files
src/main/java/com/darkspirit69/jadebridge/JadeBridge.java  [Paper:18; NMS:262]
src/main/java/com/darkspirit69/jadebridge/JadeBridgeBootstrap.java  [Paper:4-6]
src/main/java/com/darkspirit69/jadebridge/Settings.java  [NMS:6]
src/main/java/com/darkspirit69/jadebridge/command/JadeBridgeCommand.java  [Paper:7-8]
src/main/java/com/darkspirit69/jadebridge/protocol/BlockRequest.java  [NMS:7-12]
src/main/java/com/darkspirit69/jadebridge/protocol/BlockRequestHandler.java  [NMS:15-20; CraftBukkit:22]
src/main/java/com/darkspirit69/jadebridge/protocol/EntityRequest.java  [NMS:7-11]
src/main/java/com/darkspirit69/jadebridge/protocol/EntityRequestHandler.java  [NMS:15-22; CraftBukkit:24]
src/main/java/com/darkspirit69/jadebridge/protocol/HandshakeHandler.java  [NMS:12-14; CraftBukkit:15]
src/main/java/com/darkspirit69/jadebridge/protocol/PrimitiveValue.java  [NMS:4-5]
src/main/java/com/darkspirit69/jadebridge/protocol/ReceiveData.java  [NMS:6-9]
src/main/java/com/darkspirit69/jadebridge/protocol/ServerHandshake.java  [NMS:7-12]
src/main/java/com/darkspirit69/jadebridge/provider/BlockContext.java  [NMS:3-13]
src/main/java/com/darkspirit69/jadebridge/provider/EntityContext.java  [NMS:3-11]
src/main/java/com/darkspirit69/jadebridge/provider/ItemCollector.java  [NMS:7-14]
src/main/java/com/darkspirit69/jadebridge/provider/ItemStorageProvider.java  [NMS:5-25]
src/main/java/com/darkspirit69/jadebridge/provider/JadeProvider.java  [NMS:3]
src/main/java/com/darkspirit69/jadebridge/provider/ProviderRegistry.java  [NMS:6-9]
src/main/java/com/darkspirit69/jadebridge/provider/VanillaProviders.java  [NMS:27-52,90]
src/main/java/com/darkspirit69/jadebridge/provider/ViewGroup.java  [NMS:7-10]
src/main/java/com/darkspirit69/jadebridge/provider/block/BeehiveProvider.java  [NMS:5-7]
src/main/java/com/darkspirit69/jadebridge/provider/block/BlockLootTableProvider.java  [NMS:7-12]
src/main/java/com/darkspirit69/jadebridge/provider/block/BrewingStandProvider.java  [NMS:6-9]
src/main/java/com/darkspirit69/jadebridge/provider/block/CommandBlockProvider.java  [NMS:5-7]
src/main/java/com/darkspirit69/jadebridge/provider/block/FurnaceProvider.java  [NMS:6-11]
src/main/java/com/darkspirit69/jadebridge/provider/block/HopperLockProvider.java  [NMS:5-7]
src/main/java/com/darkspirit69/jadebridge/provider/block/JukeboxProvider.java  [NMS:5-7]
src/main/java/com/darkspirit69/jadebridge/provider/block/LecternProvider.java  [NMS:5-7]
src/main/java/com/darkspirit69/jadebridge/provider/block/ObjectNameProvider.java  [NMS:5-15]
src/main/java/com/darkspirit69/jadebridge/provider/block/RedstoneProvider.java  [NMS:5-11]
src/main/java/com/darkspirit69/jadebridge/provider/block/ShelfProvider.java  [NMS:5-8]
src/main/java/com/darkspirit69/jadebridge/provider/block/TrialSpawnerProvider.java  [NMS:6-10]
src/main/java/com/darkspirit69/jadebridge/provider/entity/AnimalOwnerProvider.java  [NMS:6-13,77]
src/main/java/com/darkspirit69/jadebridge/provider/entity/EntityHealthProvider.java  [NMS:5-7]
src/main/java/com/darkspirit69/jadebridge/provider/entity/EntityLootTableProvider.java  [NMS:6-7]
src/main/java/com/darkspirit69/jadebridge/provider/entity/MobBreedingProvider.java  [NMS:6-10]
src/main/java/com/darkspirit69/jadebridge/provider/entity/MobGrowthProvider.java  [NMS:6-9]
src/main/java/com/darkspirit69/jadebridge/provider/entity/NextEntityDropProvider.java  [NMS:6-10]
src/main/java/com/darkspirit69/jadebridge/provider/entity/PetArmorProvider.java  [NMS:5-7]
src/main/java/com/darkspirit69/jadebridge/provider/entity/PlayerNames.java  [NMS:8-10]
src/main/java/com/darkspirit69/jadebridge/provider/entity/StatusEffectsProvider.java  [NMS:7-14]
src/main/java/com/darkspirit69/jadebridge/provider/entity/VillagerRestockProvider.java  [NMS:7-11]
src/main/java/com/darkspirit69/jadebridge/provider/entity/WaxedProvider.java  [NMS:5-7]
src/main/java/com/darkspirit69/jadebridge/provider/entity/ZombieVillagerProvider.java  [NMS:5-7]
src/main/java/com/darkspirit69/jadebridge/util/EffectTimes.java  [NMS:6-8; CraftBukkit:103]
src/main/java/com/darkspirit69/jadebridge/util/Nms.java  [NMS:5-7,30-32]
src/main/java/com/darkspirit69/jadebridge/util/ReachCheck.java  [NMS:5-7]
src/main/java/com/darkspirit69/jadebridge/util/ShearableBlocks.java  [NMS:8-20]
GROUP core-test — 42 lines / 10 files
src/test/java/com/darkspirit69/jadebridge/TestEnv.java  [NMS:3,23]
src/test/java/com/darkspirit69/jadebridge/protocol/BlockRequestTest.java  [NMS:12-22]
src/test/java/com/darkspirit69/jadebridge/protocol/EntityRequestTest.java  [NMS:9-13]
src/test/java/com/darkspirit69/jadebridge/protocol/HandshakeDeferTest.java  [NMS:19-20]
src/test/java/com/darkspirit69/jadebridge/protocol/PrimitiveValueTest.java  [NMS:8]
src/test/java/com/darkspirit69/jadebridge/protocol/ReceiveDataTest.java  [NMS:8-9]
src/test/java/com/darkspirit69/jadebridge/protocol/ServerHandshakeTest.java  [NMS:9-10]
src/test/java/com/darkspirit69/jadebridge/provider/ProviderRegistryTest.java  [NMS:8-18]
src/test/java/com/darkspirit69/jadebridge/provider/VanillaProvidersTest.java  [NMS:11]
src/test/java/com/darkspirit69/jadebridge/provider/ViewGroupTest.java  [NMS:10-14]
GROUP target26-main — 60 lines / 5 files
targets/mc26_1_2/src/main/java/com/darkspirit69/jadebridge/compat/PlatformCompat.java  [NMS:7-21]
targets/mc26_2/src/main/java/com/darkspirit69/jadebridge/compat/PlatformCompat.java  [NMS:7-21]
targets/mc26_3/src/main/java/com/darkspirit69/jadebridge/compat/PlatformCompat.java  [NMS:7-20]
targets/mc26_4/src/main/java/com/darkspirit69/jadebridge/adapter/mc26_4/Paper264Adapter.java  [Paper:17; NMS:19]
targets/mc26_4/src/main/java/com/darkspirit69/jadebridge/compat/PlatformCompat.java  [NMS:7-20]
GROUP compat121-main — 531 lines / 65 files
compat-mc1_21_0/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_0/Paper1210LegacyAdapter.java  [Paper:11; NMS:16-36,302,313; CraftBukkit:38-39]
compat-mc1_21_0/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_0/protocol/Jade15_1_5BlockRequestCodec.java  [NMS:4-10]
compat-mc1_21_0/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_0/protocol/Jade15_1_5EntityRequestCodec.java  [NMS:4-6]
compat-mc1_21_0/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_0/protocol/Jade15_1_5ResponseCodec.java  [NMS:4-9]
compat-mc1_21_0/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_0/protocol/Jade15_1_5ShearableBlockCollector.java  [NMS:11-28,78]
compat-mc1_21_1/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_1/Paper1211LegacyAdapter.java  [NMS:16-30; CraftBukkit:32]
compat-mc1_21_1/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_1/protocol/Jade15BlockRequestCodec.java  [NMS:6-12]
compat-mc1_21_1/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_1/protocol/Jade15BlockResponseCodec.java  [NMS:4-9]
compat-mc1_21_1/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_1/protocol/Jade15EntityRequestCodec.java  [NMS:6-8]
compat-mc1_21_1/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_1/protocol/Jade15EntityResponseCodec.java  [NMS:5-11]
compat-mc1_21_1/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_1/protocol/LegacyEntityProviderPolicy.java  [NMS:56]
compat-mc1_21_10/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_10/Paper12110Adapter.java  [NMS:17-36,182,195; CraftBukkit:38]
compat-mc1_21_10/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_10/protocol/Jade20BlockRequestCodec.java  [NMS:6-13]
compat-mc1_21_10/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_10/protocol/Jade20BlockResponseCodec.java  [NMS:4-9]
compat-mc1_21_10/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_10/protocol/Jade20EntityRequestCodec.java  [NMS:6-9]
compat-mc1_21_10/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_10/protocol/Jade20EntityResponseCodec.java  [NMS:5-11]
compat-mc1_21_10/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_10/protocol/LegacyEntityProviderPolicy.java  [NMS:56]
compat-mc1_21_11/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_11/Paper12111Adapter.java  [NMS:17-40,188,201; CraftBukkit:42]
compat-mc1_21_11/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_11/protocol/Jade21BlockRequestCodec.java  [NMS:6-13]
compat-mc1_21_11/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_11/protocol/Jade21BlockResponseCodec.java  [NMS:5-10]
compat-mc1_21_11/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_11/protocol/Jade21EntityRequestCodec.java  [NMS:6-9]
compat-mc1_21_11/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_11/protocol/Jade21EntityResponseCodec.java  [NMS:5-11]
compat-mc1_21_11/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_11/protocol/LegacyEntityProviderPolicy.java  [NMS:56]
compat-mc1_21_3/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_3/Paper1213LegacyAdapter.java  [NMS:17-35,176,189; CraftBukkit:37]
compat-mc1_21_3/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_3/protocol/Jade16BlockRequestCodec.java  [NMS:6-12]
compat-mc1_21_3/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_3/protocol/Jade16BlockResponseCodec.java  [NMS:4-9]
compat-mc1_21_3/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_3/protocol/Jade16EntityRequestCodec.java  [NMS:6-8]
compat-mc1_21_3/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_3/protocol/Jade16EntityResponseCodec.java  [NMS:5-11]
compat-mc1_21_3/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_3/protocol/LegacyEntityProviderPolicy.java  [NMS:56]
compat-mc1_21_4/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_4/Paper1214Adapter.java  [NMS:17-35,181,194; CraftBukkit:37]
compat-mc1_21_4/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_4/protocol/Jade17BlockRequestCodec.java  [NMS:6-12]
compat-mc1_21_4/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_4/protocol/Jade17BlockResponseCodec.java  [NMS:4-9]
compat-mc1_21_4/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_4/protocol/Jade17EntityRequestCodec.java  [NMS:6-8]
compat-mc1_21_4/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_4/protocol/Jade17EntityResponseCodec.java  [NMS:5-11]
compat-mc1_21_4/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_4/protocol/LegacyEntityProviderPolicy.java  [NMS:56]
compat-mc1_21_5/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_5/Paper1215Adapter.java  [NMS:17-35,181,194; CraftBukkit:37]
compat-mc1_21_5/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_5/protocol/Jade18BlockRequestCodec.java  [NMS:6-12]
compat-mc1_21_5/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_5/protocol/Jade18BlockResponseCodec.java  [NMS:4-9]
compat-mc1_21_5/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_5/protocol/Jade18EntityRequestCodec.java  [NMS:6-8]
compat-mc1_21_5/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_5/protocol/Jade18EntityResponseCodec.java  [NMS:5-11]
compat-mc1_21_5/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_5/protocol/LegacyEntityProviderPolicy.java  [NMS:56]
compat-mc1_21_6/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_6/Paper1216Adapter.java  [NMS:17-36,182,195; CraftBukkit:38]
compat-mc1_21_6/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_6/protocol/Jade19BlockRequestCodec.java  [NMS:6-12]
compat-mc1_21_6/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_6/protocol/Jade19BlockResponseCodec.java  [NMS:4-9]
compat-mc1_21_6/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_6/protocol/Jade19EntityRequestCodec.java  [NMS:6-8]
compat-mc1_21_6/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_6/protocol/Jade19EntityResponseCodec.java  [NMS:5-11]
compat-mc1_21_6/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_6/protocol/LegacyEntityProviderPolicy.java  [NMS:56]
compat-mc1_21_7/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_7/Paper1217Adapter.java  [NMS:17-36,182,195; CraftBukkit:38]
compat-mc1_21_7/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_7/protocol/Jade19BlockRequestCodec.java  [NMS:6-12]
compat-mc1_21_7/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_7/protocol/Jade19BlockResponseCodec.java  [NMS:4-9]
compat-mc1_21_7/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_7/protocol/Jade19EntityRequestCodec.java  [NMS:6-8]
compat-mc1_21_7/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_7/protocol/Jade19EntityResponseCodec.java  [NMS:5-11]
compat-mc1_21_7/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_7/protocol/LegacyEntityProviderPolicy.java  [NMS:56]
compat-mc1_21_8/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_8/Paper1218Adapter.java  [NMS:18-37,187,200; CraftBukkit:39]
compat-mc1_21_8/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_8/protocol/Jade19BlockRequestCodec.java  [NMS:6-12]
compat-mc1_21_8/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_8/protocol/Jade19BlockResponseCodec.java  [NMS:4-9]
compat-mc1_21_8/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_8/protocol/Jade19EntityRequestCodec.java  [NMS:6-8]
compat-mc1_21_8/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_8/protocol/Jade19EntityResponseCodec.java  [NMS:5-11]
compat-mc1_21_8/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_8/protocol/LegacyEntityProviderPolicy.java  [NMS:56]
compat-mc1_21_9/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_9/Paper1219Adapter.java  [NMS:17-36,182,195; CraftBukkit:38]
compat-mc1_21_9/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_9/protocol/Jade20BlockRequestCodec.java  [NMS:6-13]
compat-mc1_21_9/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_9/protocol/Jade20BlockResponseCodec.java  [NMS:4-9]
compat-mc1_21_9/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_9/protocol/Jade20EntityRequestCodec.java  [NMS:6-9]
compat-mc1_21_9/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_9/protocol/Jade20EntityResponseCodec.java  [NMS:5-11]
compat-mc1_21_9/src/main/java/com/darkspirit69/jadebridge/adapter/mc1_21_9/protocol/LegacyEntityProviderPolicy.java  [NMS:56]
GROUP compat121-test — 342 lines / 43 files
compat-mc1_21_0/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_0/protocol/Jade15_1_5RequestCodecTest.java  [NMS:10-21]
compat-mc1_21_0/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_0/protocol/Jade15_1_5ResponseCodecTest.java  [NMS:9-21,61-62]
compat-mc1_21_0/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_0/protocol/Jade15_1_5ShearableBlockCollectorTest.java  [NMS:9-15,43]
compat-mc1_21_1/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_1/protocol/Jade15BlockRequestCodecTest.java  [NMS:10-21]
compat-mc1_21_1/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_1/protocol/Jade15BlockResponseCodecTest.java  [NMS:9-14]
compat-mc1_21_1/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_1/protocol/Jade15EntityRequestCodecTest.java  [NMS:11-13]
compat-mc1_21_1/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_1/protocol/Jade15EntityResponseCodecTest.java  [NMS:12-21]
compat-mc1_21_10/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_10/protocol/Jade20BlockRequestCodecTest.java  [NMS:9-21]
compat-mc1_21_10/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_10/protocol/Jade20BlockResponseCodecTest.java  [NMS:7-11]
compat-mc1_21_10/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_10/protocol/Jade20EntityRequestCodecTest.java  [NMS:11-14]
compat-mc1_21_10/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_10/protocol/Jade20EntityResponseCodecTest.java  [NMS:12-21]
compat-mc1_21_11/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_11/protocol/Jade21BlockRequestCodecTest.java  [NMS:9-21]
compat-mc1_21_11/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_11/protocol/Jade21BlockResponseCodecTest.java  [NMS:9-13]
compat-mc1_21_11/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_11/protocol/Jade21EntityRequestCodecTest.java  [NMS:11-14]
compat-mc1_21_11/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_11/protocol/Jade21EntityResponseCodecTest.java  [NMS:12-21]
compat-mc1_21_3/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_3/protocol/Jade16BlockRequestCodecTest.java  [NMS:9-20]
compat-mc1_21_3/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_3/protocol/Jade16BlockResponseCodecTest.java  [NMS:7-11]
compat-mc1_21_3/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_3/protocol/Jade16EntityRequestCodecTest.java  [NMS:11-13]
compat-mc1_21_3/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_3/protocol/Jade16EntityResponseCodecTest.java  [NMS:12-21]
compat-mc1_21_4/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_4/protocol/Jade17BlockRequestCodecTest.java  [NMS:9-20]
compat-mc1_21_4/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_4/protocol/Jade17BlockResponseCodecTest.java  [NMS:7-11]
compat-mc1_21_4/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_4/protocol/Jade17EntityRequestCodecTest.java  [NMS:11-13]
compat-mc1_21_4/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_4/protocol/Jade17EntityResponseCodecTest.java  [NMS:12-21]
compat-mc1_21_5/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_5/protocol/Jade18BlockRequestCodecTest.java  [NMS:9-20]
compat-mc1_21_5/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_5/protocol/Jade18BlockResponseCodecTest.java  [NMS:7-11]
compat-mc1_21_5/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_5/protocol/Jade18EntityRequestCodecTest.java  [NMS:11-13]
compat-mc1_21_5/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_5/protocol/Jade18EntityResponseCodecTest.java  [NMS:12-21]
compat-mc1_21_6/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_6/protocol/Jade19BlockRequestCodecTest.java  [NMS:9-20]
compat-mc1_21_6/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_6/protocol/Jade19BlockResponseCodecTest.java  [NMS:7-11]
compat-mc1_21_6/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_6/protocol/Jade19EntityRequestCodecTest.java  [NMS:11-13]
compat-mc1_21_6/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_6/protocol/Jade19EntityResponseCodecTest.java  [NMS:12-21]
compat-mc1_21_7/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_7/protocol/Jade19BlockRequestCodecTest.java  [NMS:9-20]
compat-mc1_21_7/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_7/protocol/Jade19BlockResponseCodecTest.java  [NMS:7-11]
compat-mc1_21_7/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_7/protocol/Jade19EntityRequestCodecTest.java  [NMS:11-13]
compat-mc1_21_7/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_7/protocol/Jade19EntityResponseCodecTest.java  [NMS:12-21]
compat-mc1_21_8/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_8/protocol/Jade19BlockRequestCodecTest.java  [NMS:9-20]
compat-mc1_21_8/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_8/protocol/Jade19BlockResponseCodecTest.java  [NMS:7-11]
compat-mc1_21_8/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_8/protocol/Jade19EntityRequestCodecTest.java  [NMS:11-13]
compat-mc1_21_8/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_8/protocol/Jade19EntityResponseCodecTest.java  [NMS:12-21]
compat-mc1_21_9/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_9/protocol/Jade20BlockRequestCodecTest.java  [NMS:9-21]
compat-mc1_21_9/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_9/protocol/Jade20BlockResponseCodecTest.java  [NMS:7-11]
compat-mc1_21_9/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_9/protocol/Jade20EntityRequestCodecTest.java  [NMS:11-14]
compat-mc1_21_9/src/test/java/com/darkspirit69/jadebridge/adapter/mc1_21_9/protocol/Jade20EntityResponseCodecTest.java  [NMS:12-21]
GROUP bootstrap-main — 1 lines / 1 files
compat-bootstrap/build.gradle  [Spigot:23]
GROUP build — 25 lines / 12 files
build.gradle  [Paper:5,44,56]
compat-mc1_21_0/build.gradle  [Paper:3,13]
compat-mc1_21_1/build.gradle  [Paper:3,16]
compat-mc1_21_10/build.gradle  [Paper:3,16]
compat-mc1_21_11/build.gradle  [Paper:3,16]
compat-mc1_21_3/build.gradle  [Paper:3,16]
compat-mc1_21_4/build.gradle  [Paper:3,16]
compat-mc1_21_5/build.gradle  [Paper:3,16]
compat-mc1_21_6/build.gradle  [Paper:3,16]
compat-mc1_21_7/build.gradle  [Paper:3,16]
compat-mc1_21_8/build.gradle  [Paper:3,16]
compat-mc1_21_9/build.gradle  [Paper:3,16]
```
