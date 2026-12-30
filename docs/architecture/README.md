# wWaypoints architecture

This is the map of the codebase. It explains which part owns what and links to a
guide for each subsystem. Read the guide for the area you are changing, then check
it against the source, which is always authoritative.

See [CONTRIBUTING.md](../../CONTRIBUTING.md) for build steps and project rules.

## Scope and source layout

wWaypoints is a client mod for Fabric/Quilt, NeoForge, and Forge. Its major systems
are waypoint hierarchy/storage, creation and automation, labels/world rendering,
editing/settings/import/export, authenticated sharing/Party Folders, and optional
integrations. `wwaypoints` is the stable mod ID and saved-data root.

| Location | Responsibility |
| --- | --- |
| [`src/main/java/com/wwaypoints/`](../../src/main/java/com/wwaypoints) | Common initialization, native loader adapters, policy protocol, render bridges |
| [`src/client/java/com/wwaypoints/`](../../src/client/java/com/wwaypoints) | Client composition root and shared feature implementation |
| [`client/screen/`](../../src/client/java/com/wwaypoints/client/screen) | Screens, page builders, input/layout models, editor actions and widgets |
| [`client/label/`](../../src/client/java/com/wwaypoints/client/label) | Compositions, presets, HUD projection and label rendering |
| [`client/sharing/`](../../src/client/java/com/wwaypoints/client/sharing) and [`client/hoplite/`](../../src/client/java/com/wwaypoints/client/hoplite) | Backend transport/sync and native Hoplite party evidence |
| [`client/compat/`](../../src/client/java/com/wwaypoints/client/compat), [`client/mixin/`](../../src/client/java/com/wwaypoints/client/mixin) | Narrow Minecraft-version and optional-mod adaptations |
| [`src/oneclient/kotlin/`](../../src/oneclient/kotlin) | Optional OneClient (design-ui/Compose) windows that replace classic screens while Match OneClient is on |
| [`src/test/java/`](../../src/test/java), [`src/nativeRenderTest/`](../../src/nativeRenderTest) | Unit/source-contract tests and opt-in native-client parity fixtures |
| [`scripts/`](../../scripts), [`gradle/`](../../gradle), [`tools/`](../../tools) | Release packaging and shared build configuration |

The shared client package also contains focused model, storage, geometry, creation,
input, policy and lifecycle owners. Search their filenames/classes as needed;
the guide deliberately does not inventory every helper.

## Runtime lifecycle

[`WaypointsMod`](../../src/main/java/com/wwaypoints/WaypointsMod.java) owns common
initialization and logging. [`WaypointsClient`](../../src/client/java/com/wwaypoints/WaypointsClient.java)
is the runtime facade/composition root used by each native loader entrypoint.

1. Startup loads/migrates config, presets, templates and icons through
   `StartupStateService`, then registers commands, key mappings, rendering and events.
2. Loader events dispatch ticks to focused creation/input, death/Hoplite,
   server-transfer and sharing services. Root screens and the facade orchestrate;
   feature rules stay in their responsibility-specific owners.
3. Join resolves world location and dimension, loads a `WaypointStorage.LoadResult`,
   replaces manager state, restores navigation and starts connection-scoped services.
4. Dimension changes and detected server transfers save/flush the previous context
   before replacing state; Party sync has explicit begin/finish transition boundaries.
5. `saveWaypoints()` filters transient Party IDs, snapshots local data and folded
   state, queues persistence and signals sharing. Manager mutation alone does not save.
6. Disconnect/shutdown flush local saves and reset world-scoped services. Menu account
   connectivity has its own tick path; the sharing guide explains reset boundaries.

[`GuiWarmup`](../../src/client/java/com/wwaypoints/client/GuiWarmup.java) runs off that same
tick, two seconds in, so the first screen open does not define several hundred classes at
once. A background daemon thread loads them with initialization disabled; the client
thread then runs static initializers for the UI packages only, in sub-millisecond slices,
once a world is loaded and no screen is open. The class list is the generated resource
`assets/wwaypoints/gui-warmup-classes.txt`; names after its `#load-only` line are loaded
but never initialized, because initializing a service would start work the session may
never need. Mixin classes are excluded — the loader must be the only thing that loads
them. The whole thing is a best-effort optimization: a missing or stale list, or a class
that fails to load, degrades to the previous load-on-demand behavior.

## Subsystem map

### Domain and persistence

`WaypointManager` owns items and clump/group/folder membership. `Waypoint` preserves
stable IDs and serialized fields; clumps contain blocks, groups contain logical
members, and folders provide a two-level hierarchy. Storage, import normalization,
backup recovery, world identity and configuration have dedicated owners.

Read [Data and storage](data-and-storage.md) for save paths,
V10/V11 migration, backups, templates, clipboard/import/export and tests.
The [V11 specification](../waypoint-format-v11.md) owns detailed file/wire examples
and compression limits.

### Screens, labels and rendering

`WaypointListScreen` and `SettingsScreen` coordinate focused page/action helpers.
Primary and detached Label Stylist flows share composition/preset rules. Projection,
visibility, world geometry and native rendering bridges remain separate from layout.
Vanilla tooltip anchoring uses screen coordinates after custom scaling.

Read [UI and rendering](ui-and-rendering.md) for editor ownership,
resolved label state, highlight passes, assets and compatibility tests.

### Creation, input and integrations

Menu/keybind creation reuse targeting/preset services. Quick-create painting,
templates, death markers, chat coordinates and temporary Hoplite markers have
separate owners. Input guards preserve modifier/text-capture semantics; server
policy gates effective behavior without rewriting saved preferences.

Read [Runtime and integrations](runtime-and-integrations.md) for
these flows, optional wWorld Map/Flashback integration, policy and mixin boundaries.

### Sharing and Hoplite parties

Authentication, transport, account events, discovery, one-time delivery, durable
folders and transient Party state are distinct responsibilities. REST carries
authoritative data/writes; event revisions request scoped refreshes. Native Hoplite
membership evidence and backend membership must be reconciled. Local Party copies
are excluded from ordinary waypoint persistence.

Read [Sharing and Hoplite](sharing-and-hoplite.md) for lifecycle,
permissions, consent, retry/revision rules and tests.

### Build, loaders and verification

This checkout uses one Stonecutter matrix, with `1.21.11-fabric` as the default
development target. [`settings.gradle.kts`](../../settings.gradle.kts) declares nodes/build
scripts; [`stonecutter.properties.toml`](../../stonecutter.properties.toml) declares target
properties; [`stonecutter.gradle.kts`](../../stonecutter.gradle.kts) owns swaps/release anchors.
Use explicit, filtered target tasks.

Read [Build and verification](build-and-verification.md) for native
loader/resource/mixin contracts, collection, test limitations and launches.
`1.8.9-ornithe` runs the shared code through Mojang-shaped stand-ins in `src/legacy`;
read [Minecraft 1.8.9](legacy-1.8.9.md) before changing them.
Compilation, automated tests, startup, visual inspection and hands-on behavior are
separate results. Documentation-only edits need documentation checks.

## Where to start for a change

| Task | First owners | Related surfaces |
| --- | --- | --- |
| Item fields/hierarchy/saves | `Waypoint`, `WaypointManager`, storage reader/serializer/writer | Imports, backups, templates, sharing codecs |
| Creation styles/overrides | `ModConfig`, `ConfigStorage`, `WaypointCreationService`, `WaypointSettingsResolver` | Settings, presets, detached editing, migrations |
| Labels/presets | `label/compose`, `LabelPresetStore`, `WaypointLabelPresetService` | Both Stylist flows, HUD resolution, import/export |
| Highlights/visibility | `WaypointWorldRenderer`, geometry/render helpers | Labels, native render phases, depth/composite tests |
| List/settings interactions | Matching `WaypointList*` or `Settings*` helper | Undo/live rebuild, search, popups, coordinate spaces |
| Creation/input | `QuickWaypointController`, targeting/preset services, `KeybindModifierGuard` | Menu/preset flows, locks, scope, Party routing |
| Sharing/discovery | `WaypointSharingService`, auth/account stream, focused sharing service | Backpressure, revisions, policy, UI completion guards |
| Hoplite Party behavior | `HoplitePartyIntegration`, roster/state helpers, `PartySyncService` | Native evidence, invites, edit authority, epochs |
| Server restrictions | `ServerFeaturePolicy`, `ServerPolicyEnforcement`, `WaypointsPolicyPayload` | Payload adapters, ticks, keys, commands, settings, rendering |
| Loader/version changes | Selected build script, `compat`, generated mixin configuration | Processed metadata, tests and matching isolated client |

Keep new feature documentation at the same architectural depth as its neighbors:
update the owning section, link specialized specifications/tests, and remove obsolete
explanations. Recent bug history and generated diagnostics belong outside this map.
