# Data and storage

Read this for waypoint fields, hierarchy, defaults, saved data, and import/export.
Start with the [architecture map](README.md) and [contributing guide](../../CONTRIBUTING.md).
Paths below are relative to the repository root; class names identify owners, not a complete file inventory.

## In-memory model

[`Waypoint`](../../src/client/java/com/wwaypoints/client/Waypoint.java) is the persisted item envelope.
It owns stable IDs, coordinates, color, icon, display/label mode, hidden/locked state,
render overrides, preset/composition state, and special waypoint metadata.
Rendering caches are transient. A null, negative, or NaN override can mean inheritance;
do not normalize every such value into an explicit default.

| Item | Backing data and behavior |
| --- | --- |
| `NORMAL` | One block position and its properties. |
| `CLUMP` | `ClumpData` stores member names, colors, icons and model shapes. Its position revision and lazy X/Z bounds and highest Y belong to that instance. Use its mutators so center and list refreshes observe edits. |
| `GROUP` | `GroupData` stores ordered member IDs and distance-collapse behavior. |
| `FOLDER` | `FolderData` stores ordered organizational membership and navigation keybindings; it has no world geometry. |

[`WaypointManager`](../../src/client/java/com/wwaypoints/client/WaypointManager.java)
owns the item list, ID indexes, and backing maps. Use its operations for structural changes:
direct membership edits can leave parent indexes, averages, order, or cleanup inconsistent.
The manager delegates container operations, visibility/locks, clump state, sorting, and cleanup
to `WaypointContainerOperations`, `WaypointContainerVisibility`, `WaypointClumpState`,
`WaypointSortService`, and `WaypointManagerCleanup`. `WaypointProximityOrder` calculates a group’s
nearest member once per sort. Saved order includes all members, while the list uses only
visible matches for that query and player position.
Mutating callers must arrange persistence through `WaypointsClient.saveWaypoints()`.

`WaypointFolderHierarchy` enforces one folder parent, cycle rejection, and at most two
folder levels. Top-level folders can contain subfolders; subfolders cannot contain folders.
System, durable shared, Party, and shared-draft roots remain top-level.
`SystemFolderService` owns special folder creation/reconciliation.
Visibility, locking and navigation consult the same bounded folder parent index without
materializing a path per row. A focused navigation scope can expose
an otherwise hidden container. Do not replace these queries with a single item's flag.
`replaceAll(...)` validates group owners and members before replacing folder parents.
Valid empty groups and clumps survive reload. Removal requires the live object and drops
its ID before ungrouping so deleting a member cannot reattach it to a folder.

## Location and dimension lifecycle

[`WorldContextResolver`](../../src/client/java/com/wwaypoints/client/WorldContextResolver.java)
separates local save-folder identity, server identity, Realms identity, and LAN profiles.
`WaypointsClient` selects `WaypointStorage.WorldLocation`, loads a dimension into the manager,
and saves/flushes during location transitions, disconnect, and shutdown.
Editor dimension selection and projected render dimensions are separate from the player's
current dimension; inspect `WaypointDimensionProjectionService` when changing that behavior.

`RealmConnectionContext` supports selected Realm identity across address changes.
The generated mixin descriptor currently omits `RealmsMainScreenMixin`, despite the source
descriptor listing it; do not assume selected-name capture is active in packaged clients.
Without captured context, resolution falls back to the available server name/address.
`LanWorldSession` pins a profile for the connection; `LanWorldIdentity` combines advertised
host information with a biome-seed fingerprint through 26.3. From 26.4 the login
packet omits that seed. The advertised host and world name identify the profile,
so renames change the key and same-named worlds on one host share it. Unnamed
connections require explicit selection. `LanWorldProfileStore` persists aliases.
LAN profiles use `Worlds/Servers/lan_<UUID>`; aliases live in `config/lan-world-profiles.json`.
Old address saves are copied through staging with backups, preserving the originals.
Ambiguous copies of the same host/seed require explicit profile selection.

[`ModPaths`](../../src/client/java/com/wwaypoints/client/ModPaths.java) owns path names and sanitization:

```text
<game directory>/wwaypoints/
  config/wwaypoints.json
  config/wwaypoints_label_presets.json
  config/wwaypoints_templates.json
  config/Custom Icons/
  Worlds/Singleplayer/<save-folder>/<namespace_dimension>.json
  Worlds/Servers/<sanitized-address-or-profile>/<namespace_dimension>.json
  Worlds/Realms/<sanitized-realm-name>/<namespace_dimension>.json
```

Capitalized `Worlds` is current; lowercase `worlds`, flat files, and older world folders
remain migration/read locations. Stable paths, IDs, JSON keys, and mod identity are contracts.
`WaypointStoragePaths` handles dimension names and migration candidates, including custom dimensions.

## Storage boundary and recovery

[`WaypointStorage`](../../src/client/java/com/wwaypoints/client/WaypointStorage.java)
orchestrates loading and save preparation. `WaypointStorageV10Reader` converts the current
item schema; the storage facade also accepts older object/array representations.
`WaypointStorageSerializer` builds JSON; `WaypointStorageWriter` owns replacement and backup I/O.
`WaypointSaveQueue` serializes prepared saves on one worker and flushes before loading.
Prepare the detached JSON snapshot on the client thread; do not enqueue mutable game objects
or write an alternate dimension serializer from a screen.

Recovery checks the primary, `.bak`, timestamped backups, and `.pre-v11.bak`, including when
the primary is absent. An explicit empty array is valid. Blank files, scalars and objects
without a readable waypoint array must fall through to recovery. If an existing dimension
and all its backups are unreadable, the writer refuses to replace it with the empty fallback.
`WaypointBackupStore` owns rotating dimension backup discovery and retention.
The writer fully decodes each staged save. `WaypointSaveValidation` can reuse a successful
validation for matching SHA-256 contents during rotation. It retains no models or paths.
Recovery and normal loads always read from disk. `loadForUpdate` distinguishes new destinations
from unreadable ones. `WaypointFileEdit` compares the destination's original content digest
under the writer lock before a copy or import can replace it. Selection, history and
navigation change only after a confirmed write.
`AtomicJsonFile` provides shared atomic replacement for other owned JSON stores.
`SaveMigration` preserves a safety copy in `wwaypoints_old` before large legacy migrations.

The current dimension schema is `wwaypoints.dimension`:

- Format 10 keeps expanded items in `items`.
- Format 11 places compact clumps in `v11Clumps`, leaves other/untouched explicit items in
  `items`, and uses `itemOrder` to restore combined order.
- Loaded clumps retain original JSON plus a normalized comparison snapshot. Unrelated saves
  reuse that JSON. New or changed eligible clumps compact. Undo snapshots may share the
  read-only baseline. Only the serializer sees its trees and each save gets an independent copy.
- `ClumpCuboidCodec` merges identical member properties into inclusive cuboids; runtime
  members remain expanded. Decoder bounds/overlap checks are mandatory.
- Existing explicit clumps outside compact limits remain explicit. A first compact save
  preserves `.pre-v11.bak`. After recovery the writer copies the damaged primary's bytes
  before replacement if that backup is absent. Old-mod downgrade is unsupported.

The [format-11 specification](../waypoint-format-v11.md) is the detailed authority for
encoding, migration, safety limits, and local versus wire layouts. Do not duplicate its full schema here.
Sharing uses a separate compact projection inline in wire `items`; that must not change
the local migration baseline or persist a recipient's display preferences.

## Global settings, presets, and templates

`ModConfig` holds client-wide settings and explicit migration fields.
[`ConfigStorage`](../../src/client/java/com/wwaypoints/client/ConfigStorage.java) owns defaults,
sanitization, legacy migration, settings JSON, and backup recovery.
Former Extras settings are moved to a file for wTrapping; see
[runtime and integrations](runtime-and-integrations.md#input-and-add-ons).
`WaypointCreationService` initializes ordinary creation from the preset library fallback;
keybound creation uses its bound preset through `PresetQuickWaypointService`.
`WaypointCreationStyle` is an unsaved editor draft, initialized from preset block properties;
there are no configurable global/per-type creation defaults. The retired JSON keys
`singleWaypointDefaults`, `clumpDefaults`, `groupDefaults`, `defaultsMode` and `clumpEditDefault`
are retained only as opaque compatibility payloads when reading/writing old settings files.
They do not affect creation, label rendering or preset selection. `WaypointSettingsResolver`
resolves effective global/per-item rendering; existing explicit item properties remain authoritative.

`LabelPresetStore` owns the format-1 preset registry, stable IDs, built-in origins/reset,
customization, and migrations. `WaypointLabelPresetService` owns application and source IDs;
`LabelPresetColorService` centralizes color transitions. See [label resolution](ui-and-rendering.md#label-model-and-resolution)
before changing how stored snapshots and live preset globals interact.
Optional `originColorRule`/`originFixedColorRgb` retain the independent Color reset baseline;
copies start from the copied color policy; preset sharing and complete backups carry that baseline.
Older custom saves use their current color as the recoverable baseline; built-ins restore Random.
The full Reset Preset action continues to reset composition/globals only.

`WaypointTemplates` owns reusable relative group/clump structures and facing rotation.
`WaypointTemplateService` captures/applies them; `WaypointTemplatesStorage` persists the library.
Templates, presets, custom icons, pinned icons, and UI preferences are client-wide, not world data.
Any field change must check defaults, per-waypoint editing, presets, templates, config migration,
serialization, import/export, and sharing where that field travels.

## Backups, transfers, and save management

`FullBackupArchive` writes a bounded, checksummed ZIP envelope containing all worlds,
settings, built-in preset modifications, templates, palettes, save labels and original
custom icons. Explicit path/content rules exclude authentication and transport state.
The envelope allows at most 10,000 files, 64 MiB per file and 512 MiB total expanded data;
checksums, portable paths and staging validation are independent of embedded save formats.
`BackupKeybindings` adds mod-owned, hold-sneak and preset binding entries from Minecraft's
options, using the same `PresetKeyNames` rules as registration. After native mappings
register, restored entries merge into the destination's complete options file and
Minecraft reloads it; other controls and audio/video preferences are kept. The pending
snapshot is consumed once, and an exact options recovery copy stays outside replaced data.
`LiveBackupRestore` closes editors, flushes current saves, retires sharing callbacks and
uses `FullBackupRestore` for a journaled disk swap with an external recovery ZIP and
exact original tree. Device-local files excluded from archives stay on this device.
Before commit it replaces config, presets, templates, image/palette caches and native
mod/preset mappings, clears menu state and reloads the active world storage context.
Preset acceptance runs on the client thread and rejects obsolete restore generations.
Quick-create painting controllers and cross-screen waypoint undo history also retire by generation.
Reload failure restores the original tree and reloads it; native options also roll back.
`FullBackupRestore.beforeLoad` retains crash recovery before stores load: interrupted
pre-commit operations roll back/retry, while committed cleanup resumes at startup.
Partial/corrupt previous setups retain raw recovery copies; complete valid recovery
archives can be restored normally. Archives do not change embedded persisted formats.

`.wwaypoint` file/clipboard exchange is retired. `screen/ImportExportDataService`
now owns only saved-world copy/merge operations, using `WorldCopyDimensionCodec`
to preserve native snapshots and avoid repeating legacy label migrations. Copies drain
pending saves and retire undo history for each file written. Reload and undo checks compare
dimension filenames because catalog IDs can lose underscores or slashes. Merges skip unchanged destinations.
Replacement rejects duplicate destination paths before writing any dimension.
Missing files use the normal recovery order in that dimension. An unreadable primary stops the merge.
Only explicit replacement can proceed without a readable original or recovery file, after verifying
a separate byte-for-byte backup of the damaged file.
Templates retain free `.wtemplate` import/export. Presets use consent-based account
sharing; full backups include the complete library. Clipboard waypoint batches still
use `WaypointClipboard` and `WaypointClipboardImportService` for in-game editing.
`importers/xaero` owns Xaero parsing and import application; its session/form helpers
keep source eligibility and asynchronous UI outcomes separate from data mutation.
`XaeroImportTarget` pins the chosen save and keeps folds and navigation. The writer serializes
staging with queued saves and rechecks the destination, queued saves and delayed edits
before replacement. List edits, opacity drags and quick painting can precede a queued save.
The import publishes confirmed changes on the client thread per written dimension.
A later failure leaves already written dimensions in place. Each dimension builds a temporary
lookup for incoming positions with the normal-before-clump priority of `getWaypointAt`.
`WaypointManager.batchCreation` defers automatic creation sorting until the batch ends.

`WaypointSaveCatalog` discovers recognized modern/legacy saves and backup-only saves independently
of Minecraft's world/server lists. It backs Manage Saves and Import From Another World.
`WaypointSaveLabels` stores display names in `config/world-save-labels.json` without changing lookup IDs.
`WaypointSaveManagement` rejects active-save deletion and moves confirmed deletions/backups to
`Deleted Saves` for recovery; it does not delete Minecraft worlds.

Creation targeting, keybind/painting state, chat coordinates, death markers and temporary
Hoplite markers are covered in [runtime and integrations](runtime-and-integrations.md).
Those paths reuse the defaults, manager and persistence boundaries described here.

## Focused regression pointers

Tests are under `src/test/java/com/wwaypoints/client`, unless a subpackage is shown:

- Model/hierarchy: `WaypointManagerVisibilityTest`, `WaypointFolderHierarchyTest`,
  `WaypointManagerEmptyGroupTest`, `WaypointManagerFolderAddPolicyTest`, `WaypointNestedFolderSharingTest`.
- Storage/recovery: `FullBackupArchiveTest`, `WaypointStorageV11Test`, `ClumpCuboidCodecTest`, `WaypointSaveQueueTest`,
  `SaveMigrationTest`, `RealmWorldContextTest`, `LanWaypointRecoveryTest`, `LanWorldProfileStoreTest`.
- Save tools/import: `WaypointSaveCatalogTest`, `WaypointSaveManagementTest`, `WaypointSaveLabelsTest`,
  `screen/ImportExportV11Test`, `screen/ImportExportSaveCatalogTest`, `screen/ImportExportRestoreFailureTest`,
  `screen/TemplateImportExportServiceTest`, `importers/xaero/XaeroImportSessionTest`.
- Creation/appearance: `QuickWaypointControllerTest`, `StandingWaypointSupportTest`,
  `FloatingWaypointRemovalTest`, `DeathWaypointServiceTest`, `DeathWaypointPlacementTest`,
  `WaypointLabelPresetServiceTest`, `LabelPresetColorServiceTest`, `WaypointDimensionProjectionServiceTest`.

These are navigation pointers, not a claim of verification for the current task.
