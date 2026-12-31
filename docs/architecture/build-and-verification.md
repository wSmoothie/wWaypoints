# Build, compatibility, and verification

Use this guide for target selection, loader integration, packaging, and test tooling.
Start with the [architecture map](README.md) and [contributing guide](../../CONTRIBUTING.md).
The checked-in scripts define the matrix; a listed target or passing compilation
does not establish that its runtime behavior was verified.

## Sources of truth

| Question | Authoritative source |
| --- | --- |
| Available nodes and loader buildscript routing | [settings.gradle.kts](../../settings.gradle.kts) |
| Active node, preprocessing, public collection tasks | [stonecutter.gradle.kts](../../stonecutter.gradle.kts) |
| Per-target mod/dependency versions | [stonecutter.properties.toml](../../stonecutter.properties.toml) |
| Compatibility groups and archive/metadata ranges | [compatibility-cohorts.gradle.kts](../../gradle/compatibility-cohorts.gradle.kts) |
| Gradle version and JVM defaults | [wrapper properties](../../gradle/wrapper/gradle-wrapper.properties), [gradle.properties](../../gradle.properties) |
| Runtime mixin registration and packaged release version | [build.mixin-resources.gradle.kts](../../build.mixin-resources.gradle.kts) |
| Push/PR checks | [build.yml](../../.github/workflows/build.yml) |

The active and version-control node is `1.21.11-fabric`. Shared handwritten source
is under `src/`; `versions/<target>/` contains target-generated source/build output.
Quilt selects Fabric source behavior through Stonecutter's `codeLoader` constant,
while retaining its own loader tag and development runtime.
Ornithe 1.8.9 also counts as Fabric there; its stand-in layer, source lists and
checks are described in [Minecraft 1.8.9](legacy-1.8.9.md).

Fabric targets with `deps.oneconfig` in `stonecutter.properties.toml` apply
`gradle/oneclient-compose.gradle.kts`, which preprocesses and compiles `src/oneclient/kotlin`
against the oldest supported OneConfig, PolyCompose and design-ui. Shared-jar anchors borrow
their cohort's OneConfig build (1.21 uses 1.21.1). These are compile-only copies without their
newer Loom stamp; neither is shipped or on the runtime classpath. OneConfig needs Fabric Loader
0.19.5 or newer: pass `-PwwaypointsOneClientDev=true` when launching a development client
with OneConfig, PolyPlus or PolyCompose in its mods folder.

Java toolchains are 17 before Minecraft 1.20.5, 21 from 1.20.5 through 1.21.11,
and 25 from 26.1 onward. Gradle uses the checked-in wrapper. Current defaults
enable configuration on demand, build caching, parallel execution, and a 3 GiB
daemon heap; configuration caching is disabled for loader-plugin compatibility.

## Choose targets explicitly

Set `-Pwwaypoints.targets=<nodes>` or `STONECUTTER_CI_TARGET` to narrow project
creation. The property takes precedence over the environment variable; both
accept comma, semicolon, or space separated nodes. Quote the entire property
argument in PowerShell. Settings always retain `1.20.6-fabric` and
`1.21.11-fabric` in addition to requested nodes.

Use explicit project task paths rather than an unqualified `test` or `build`:

```powershell
.\gradlew.bat '-Pwwaypoints.targets=1.21.11-fabric' ':1.21.11-fabric:test'
.\gradlew.bat '-Pwwaypoints.targets=1.21.11-fabric' ':1.21.11-fabric:build'
.\gradlew.bat '-Pwwaypoints.targets=1.21.11-forge' ':1.21.11-forge:check' ':1.21.11-forge:assemble'
.\gradlew.bat '-Pwwaypoints.targets=26.2-forge' ':26.2-forge:check' ':26.2-forge:buildAndCollect'
```

For a focused JUnit regression, add `--tests <fully-qualified-test-class>` to the
explicit target's `test` invocation, then run its relevant broader checks.
Select additional targets from API/version boundaries touched by the change;
the default Fabric client cannot verify a different loader or Minecraft version.

## Matrix and distribution artifacts

The matrix currently declares 102 nodes: 26 Fabric, 26 Quilt, 25 NeoForge, 24 Forge,
and Ornithe 1.8.9. The public collection tasks name 55 anchors across 16 combined
Fabric/Quilt, 17 NeoForge and 22 Forge artifacts.
Recalculate these counts from the scripts when the matrix changes.

Fabric/Quilt and NeoForge use compatibility cohorts. The anchor is the oldest
member; it advertises the cohort's Minecraft range and supplies the collected
public artifact. Other members remain independent verification targets.
Minecraft 1.21.4 uses a separate anchor because its native pose-aware scissor
must not load the earlier clipping backport. NeoForge 1.20.3 and 1.20.4 also use
separate anchors because their networking APIs differ.
Quilt nodes do not emit an additional collected artifact. Keep 26.4 and 26.4.1
Quilt compile/test-only while Quilt exposes Fabric Loader 0.19.5 and their Fabric API
requires 0.20.0; exclude both from Quilt release listings. NeoForge 1.20 and Forge 1.20.5
and 1.21.2 have no published matching loader coordinate. Do not infer a target exists from
a version number. Forge shares 26.1–26.1.2; all three loaders build 26.4.1 separately.
Native loader versions in `stonecutter.properties.toml` are also the players' minimum.

`buildAndCollect` writes distribution JARs into `build/cohorts`; `buildCohorts` collects all of them.
Neither runs `test` or `check`; run those separately. [build-cohorts-fast.ps1](../../scripts/build-cohorts-fast.ps1)
iterates narrowed anchor builds (`-Targets`/`-Loader` limit it) and runs [`verifySharedJar`](../../gradle/shared-jar-references.gradle.kts),
which links a multi-version jar's Minecraft/loader references and exact mixin targets against every
cohort member; name all members in `-Pwwaypoints.targets`. CI runs it for `1.21.6-fabric` only. It skips Fabric API,
bare-name hooks, reflection and behavior, so a pass does not replace launching the shared jar.
`cleanCohorts` removes collected output; `cleanVersionBuilds` keeps it but removes version builds.

Publishing a GitHub release runs [modrinth.yml](../../.github/workflows/modrinth.yml), which uploads its jars to Modrinth
with the release text as changelog; a pre-release becomes a beta. Attach every jar before publishing.
[files.json](../../tools/modrinth/files.json) lists each jar's Minecraft versions, loaders and dependencies, so update it in
the same change that adds, removes or splits a public artifact. A missing, unlisted or mismatched jar stops the run before
any upload. Re-running a failed run skips files already on Modrinth. Starting the workflow by hand only checks a release.
[curseforge.yml](../../.github/workflows/curseforge.yml) does the same for CurseForge, except Ornithe, which CurseForge has no
loader for. It keeps its own upload record, so after a failure re-run that job instead of starting a new run.

The opt-in [compact bundle packager](../../tools/universal-bundle/README.md)
adds three experimental JARs: shared Fabric/Quilt, Forge, and NeoForge.
`scripts/build-compact-bundles.ps1` discovers exact coverage from input metadata,
includes a dedicated NeoForge 1.20.4 payload, exports loader API classpaths through
`gradle/universal-bundle-classpaths.init.gradle`, and compiles the narrow bootstrap.
`tools/universal-bundle/` owns checked content deduplication/dictionary compression,
deterministic reconstruction and root upload descriptors. Review loader hooks and
native/gameplay qualification separately; each bundle advertises its own exact coverage.

Public filenames include the mod version, loader, and Minecraft version/range.
Fabric filenames also serve Quilt. Always select the loader's distribution task:

| Target family | Buildscript | Distribution namespace/task |
| --- | --- | --- |
| Fabric/Quilt | [build.fabric.gradle.kts](../../build.fabric.gradle.kts) | `loomx.modJar`; intermediary before 26.x, native names on unobfuscated targets |
| NeoForge before 26.x | [build.neoforge.gradle.kts](../../build.neoforge.gradle.kts) | `remapJar` |
| NeoForge 26.x | [build.neoforge26.gradle.kts](../../build.neoforge26.gradle.kts) | native `jar` |
| NeoForge 1.20.1 | [build.forge.gradle.kts](../../build.forge.gradle.kts) | legacy fork coordinates, Forge packages, `remapJar` |
| Forge 1.21.5, 1.21.10, 1.21.11 | [build.forge2111.gradle.kts](../../build.forge2111.gradle.kts) | ForgeGradle source recompilation; official runtime names, `jar` |
| Other Forge before 26.x | [build.forge.gradle.kts](../../build.forge.gradle.kts) | Architectury Loom, `remapJar` |
| Forge 26.x | [build.forge26.gradle.kts](../../build.forge26.gradle.kts) | no-remap Loom, native `jar`; identity mappings for development bootstrap only |

## Metadata and native boundaries

Architectury Loom is build tooling; Architectury API is not a runtime dependency.
Native event/entrypoint owners live in `com.wwaypoints.fabric`, `.neoforge`, and
`.forge`. `client.compat.LoaderPlatform` isolates paths and optional-mod detection.
Keep actual domain behavior shared and loader glue inside these boundaries.

Fabric/Quilt artifacts contain `fabric.mod.json` and a generated `quilt.mod.json`.
[shared-loader-metadata.gradle.kts](../../gradle/shared-loader-metadata.gradle.kts)
derives Quilt metadata from the expanded Fabric descriptor and validates both
archives, initializer classes, and referenced resources during packaging.
Keep Fabric `main`/`client` initializer keys; QSL `init`/`client_init` require
different interfaces. Quilt development keeps dependency JARs intact and mirrors
Loom's `fabric.*` launch properties into Quilt's `loader.*` properties.
26.3+ compile classpaths pin the shared scalar Mixin annotation ABI; the runtime
loaders retain their own supplied Mixin. `SharedMixinAnnotationCompatibilityTest`
inspects generated descriptor-selected bytecode rather than Java source alone.

NeoForge 1.20.2–1.20.4 emits legacy `META-INF/mods.toml`, including both dependency
fields required across FML generations. Later targets use `neoforge.mods.toml`;
26.2+ uses `iconFile`, earlier versions `logoFile`. Forge uses `mods.toml` and
explicit mixin launch/manifest registration. Main/client inputs are combined on
native loaders; special Forge targets merge output directories for mod discovery.
NeoForge 1.20.1 uses Forge source/mixin hooks, a native `forge` dependency and
`WWaypoints-Loader: neoforge` in its manifest. Runtime identity uses the native
Forge group; the compact bootstrap reads the named FML module's manifest before
game classes load. Later NeoForge targets retain their own packages and SPIs.

[resource-pack-metadata.gradle.kts](../../gradle/resource-pack-metadata.gradle.kts)
owns `pack.mcmeta` expansion. Preserve its loader-specific 1.21.9–1.21.11 format
transition handling; a plausible common numeric range can trigger native warnings.

`build.mixin-resources.gradle.kts` generates the runtime descriptor into main
resources and writes `assets/wwaypoints/release-version.txt` from `mod.version`.
The client-resource JSON is a source template, not the runtime registration list.
Compare both when changing a hook; inspect processed resources for the target.
Mixin language compatibility is distinct from the Java classfile target:
Forge 1.20.6 declares `JAVA_17`, Forge 26.x `JAVA_21`, despite newer toolchains.

Important generated gates include legacy font/scissor/render hooks, item-alpha
and post-composite hooks from 1.21.6, Fabric/Quilt world rendering at 1.21.9,
Forge world bridges at 1.21.3/1.21.5, frame/HUD bridges at 1.21.6/1.21.7,
Forge submit rendering from 26.2, and the late world hook on every 26.2 loader.
From 26.1, Stonecutter routes GUI and player-face calls on every loader through
`GuiGraphics26` and `PlayerFaceRenderer26` in the mod's own package. Shipping
replacement classes under `net.minecraft` can collide with other mods at load time.
26.3+ preprocessing adapts RenderPearl names and SDL input. Related shims include
`GLFW26`, `SdlInputCompat`, `NumericKeyInput`, and `NativeFileDialogCompat`.
26.4 uses Blaze3D pipeline and vertex types again. GUI draws use `GuiPipeline`,
`GuiCompat` scopes logical mouse coordinates to each extractor call, and
`TextureCompat` registers reloadable image providers.

Current source-template/generator discrepancy: Forge scissor gates differ between the
two files. The generated descriptor wins; this is an existing implementation gap, not a
verified active hook or a correction made by this audit.

## Verification layers

Documentation-only changes need no Gradle build or client launch.

Unit tests under `src/test/java` cover models, storage/migrations, UI state/math,
sharing logic, and compatibility contracts. Metadata checks inspect processed
descriptors/assets; source/bytecode contracts prove a narrower property than
native rendering. The backend version-header test must remain enforced.

NeoForge 1.21.1 and 1.21.3+ use matching official `junit-fml` bootstraps from
[neoforge-unit-tests.gradle.kts](../../gradle/neoforge-unit-tests.gradle.kts).
They load real classes/assets as a test-only game library, omit client mod
entrypoint metadata, and isolate loader files under target build output.
That directory preserves root-relative source-contract fixtures: client Java,
language JSONs, toast icons and the mixin build script. Read Minecraft bytecode
through its owning class/module rather than the test module.
Pre-1.21.9 members also use
[neoforge-legacy-unit-tests.gradle.kts](../../gradle/neoforge-legacy-unit-tests.gradle.kts).
Ordinary Forge JUnit checks do not replace native block-state initialization.

The opt-in [native rendering harness](../../gradle/native-render-test.gradle.kts)
creates `nativeRenderTestJar` only with `-PwwaypointsNativeRenderTest=true`.
It packages a separate development mod under `build/native-render-test/mods`;
release source sets exclude it. GUI scenarios reset the selected profile, so use
disposable isolated profiles. The `snow` scenario checks initialized native block
states at the title screen. Scenario assertions, pixel analysis, and visual review
are separate gates.

Reaching the title screen does not verify world/HUD mixin execution, widget
behavior, or multiplayer synchronization.

[tools/version-parity](../../tools/version-parity/README.md) opens every window and repeats the same actions in real games,
then compares widgets, saved waypoints, keybinds, commands and defaults with 1.21.11 Fabric. The `version parity` workflow
compares 1.8.9 on every change, and every target when started with `all` or from a `parity/` branch.

CI currently builds twenty-two targets: the six native boundaries `1.20.1-forge`,
`1.20.1-neoforge`, `1.20.3-neoforge`, `1.20.4-neoforge`, `26.3-forge`, and
`26.3-neoforge`, plus `1.8.9-ornithe`, `1.20.5-quilt`, `1.21.6-fabric`, `1.21.11-fabric`, `1.21.11-forge`, `26.2-forge`,
`26.3-fabric`, `26.3-quilt`, and all four targets each for 26.4 and 26.4.1. It runs target `build` tasks and captures JARs;
it is neither a full-matrix build nor a real-client smoke test.

## Running a development client

Launch a target with its Gradle run task:

```powershell
.\gradlew.bat '-Pwwaypoints.targets=1.21.11-fabric' ':1.21.11-fabric:runClient'
```

Sharing needs a signed-in Minecraft account. Sharing changes need two clients with
different accounts and separate game directories.

`gradle/development-tools.gradle.kts` reads optional launch-only system properties
from `dev/client.properties`. That file is not part of the repository and never
affects packaged jars. For example, `wwaypoints.devCommands=true` enables `/dev`.

Compilation, tests, startup, visual checks and hands-on behavior are separate results.
Passing one does not establish the others.
