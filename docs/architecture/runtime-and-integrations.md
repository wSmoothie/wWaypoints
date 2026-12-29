# Runtime and integrations

Use this guide for creation, keybindings, automatic markers, server restrictions
and optional integrations. Start at the [architecture map](README.md); editor/data
rules live in [data and storage](data-and-storage.md) and
[UI and rendering](ui-and-rendering.md). Party membership is covered separately in
[sharing and Hoplite](sharing-and-hoplite.md).

Paths below are relative to `src/client/java/com/wwaypoints/client/` unless linked.

## Ownership and creation flow

| Owner | Responsibility |
| --- | --- |
| `WaypointTargetingService`, `StandingWaypointSupport` | Shared interaction/standing position and native collision support |
| `QuickWaypointController` | Fresh press/hold state, create/remove and clump painting |
| `PresetQuickWaypointService` | Preset-bound key creation, scopes and preset application |
| `WaypointCreationService`, `WaypointSettingsResolver` | Preset-based initialization and effective inherited/overridden values |
| `WaypointTemplateService`, `WaypointTemplates` | Relative structures, rotation and naming |
| `WaypointMenuContextService`, `QuickCreateNavigationService` | Creation within logical navigation scope |
| `ModKeybindings`, `WaypointKeybindHandler`, `FolderNavigationKeybindService` | Registration and focused action dispatch |

Menu/keybind creation reuse position and preset rules. New items enter manager
operations, receive configured appearance, resolve navigation/Party placement where
applicable, and save through `WaypointsClient.saveWaypoints()`. Quick presses and delete-all
confirmations retain the initiating save and dimension. After a switch, a held key must
be released before it can edit the new save. Painting retires menu undo on mutation.

Grounded, non-sneaking block-model creation uses collision support within the
player's block column; unsupported positions/other modes retain their height fallback.
`StandingWaypointSupportTest` checks geometry; native snow-state parity requires
the `snow` scenario in the [native rendering harness](build-and-verification.md#verification-layers).

Sneaking quick-create first checks `FloatingWaypointRemoval` for a visible, in-scope
normal waypoint or open-clump member before the world block hit. Successful removal
consumes that press; it must not create or paint behind the removed item. Locks and
scope still apply. Menu/preset targeting remains a separate caller.

User-created ordinary waypoints/clumps may route into the editable Party's username
folder through sharing services. Automatic death, supply-drop and Auto Pick markers
retain their own placement. Preserve this distinction for new creation paths;
see `QuickWaypointSharingTest` and `QuickWaypointControllerTest`.

## Automatic markers and chat

`ChatCoordinateService` parses coordinates; `ChatWaypointIntegration` decorates
messages and routes coordinates to the ordinary prefilled create UI.
`ChatListenerCoordsMixin` uses `compat/ChatCompat` to distinguish server system
messages from overlays/local output across Minecraft versions. User chat/local
feedback must not become authoritative Hoplite membership evidence.

`DeathWaypointRuntime` owns observation, dimensions and lifecycle;
`DeathWaypointService` owns identification, style, visibility and limits.
Changed authoritative last-death location can establish a death when the client
misses its screen/tick. Join adopts existing location as the baseline; occupied
positions use a nearest free cell. `SystemFolderService` owns death/Hoplite folders.

`HopliteWaypointRuntime` coordinates `HopliteSupplyDropService`,
`HopliteAutoPickService` and `HopliteWaypointStyle`. Temporary marker appearance
and cleanup are distinct from `hoplite/` Party membership reconciliation.

## Input and add-ons

Toggle Sneak, sign-popup suppression, Nick Hider and hidden potion HUD icons live in the
separate wTrapping mod, which requires wWaypoints. `addon/AddonHooks` gives add-ons key
registration, client ticks and hotbar text without loader-specific code; its ticks run before
the server policy gate, so add-ons check `ServerFeaturePolicy` themselves. Add-on pages use
`SettingsExtensions`, and notices use `UiToast`.

wWaypoints alone decides compatibility. `assets/wwaypoints/wtrapping-versions.txt` holds the
supported wTrapping versions, for example `>=0.1.0 <0.3.0`; edit it when a release changes what
wTrapping uses. `addon/WTrappingVersions` applies it to downloads, and wTrapping calls it at startup.
wTrapping names no wWaypoints version and stays off when the class is missing or refuses it, so it
is safe beside releases that still have Extras. Ship that class only in the release that removes them.

`addon/ExtrasHandoff` keeps the former Extras choices. `ConfigStorage.load` captures them, with
their key bindings from `options.txt`, into `wwaypoints/config/extras-for-wtrapping.json`
before the removed fields are dropped. It writes only for players who had Extras on, and only
once. wTrapping imports the file.

For those players `addon/WTrappingInstaller` downloads wTrapping from Modrinth to `<game>/mods`,
once: a removed or switched-off copy is not put back, and a failed download is retried on the
next start. `addon/WTrappingDownload` accepts only files of `PROJECT_ID` with a matching
checksum whose metadata names a supported wTrapping version.
On Fabric, `fabric/WTrappingEarlyLoader` waits for this at `preLaunch`, ten seconds at most, and
adds the jar and its mixin config to the running loader, so it works in that same start. It
relies on loader internals; on any failure wTrapping loads on the next start. That session's
mod list lacks wTrapping, so its assets come from the built-in pack in its own jar. Forge and
NeoForge fix their mods earlier: `addon/ExtrasMove` downloads in the background and asks for one restart.
The classes that run at `preLaunch` must not touch Minecraft classes.

While wTrapping is not running, `ExtrasMove` gives a player whose normal sneak key was moved
to the old Toggle Sneak key that key back once, after a recovery copy of `options.txt`, and
shows one notice. wTrapping reverses this on import. Backups from before the move get the same repair.

`KeybindModifierGuard` records input-time modifier/capture metadata, consumes
accepted clicks and drains rejected ones. Shift stays unblocked. Quick-create
clicks and holds also allow the configured Sneak key as the sole blocking modifier.
One add-on key set through `AddonHooks.acceptModifiers` accepts held modifiers but still requires fresh presses and
honors text capture. Raw held-key paths use blocking/capture guards.
Release/reset paths clear metadata so old presses cannot replay later.

`compat/FlashbackInputCompat` optionally reads Flashback ImGui keyboard capture
through reflection, including the relocated package. Its editor may capture typing
without opening a Minecraft screen. Captured held actions stay blocked until release;
absent optional mods preserve ordinary gameplay.

Focused regressions: `KeybindModifierGuardTest`,
`ExtrasHandoffTest`, `WTrappingInstallerTest`, `FloatingWaypointRemovalTest`,
`StandingWaypointSupportTest`, `DeathWaypointServiceTest`,
`DeathWaypointPlacementTest`, `ChatCoordinateServiceTest` and
`ChatSystemMessageCompatibilityTest`.

## Server feature policy

`SignTextPrivacy` and `SignTextPrivacyMixin` prevent sign getters from resolving
wWaypoints translation/keybind components, including siblings and translation
arguments. Both filtered and ordinary text retain missing-key/fallback behavior;
stored sign data and other namespaces remain unchanged. This protection is
independent of sign-popup suppression or server feature policy. An explicit
development launch can bypass it with both `wwaypoints.exposeTranslationKeys`
and `wwaypoints.devCommands`; the fast launcher's `-ExposeTranslationKeys` switch
sets these for one process only. Ordinary launches retain protection.
`AnvilTextPrivacyMixin` reuses the same filter before item names become editor
strings, covering automatic rename prefill and the unchanged-name comparison.

[`WaypointsPolicyPayload`](../../src/main/java/com/wwaypoints/protocol/WaypointsPolicyPayload.java)
defines optional `wwaypoints:policy`: version byte followed by an unsigned Minecraft
VarInt mask. [`WaypointsFeature`](../../src/main/java/com/wwaypoints/protocol/WaypointsFeature.java)
assigns stable bits for the entire mod (`0x01`), sneak (`0x02`) and sign (`0x04`)
modifications, and wTrapping (`0x08`). The last three restrict wTrapping features. Unassigned bits do not gate features. Malformed/unsupported payloads
retain the last valid policy.

Native loader adapters register the optional payload; `ServerFeaturePolicy` owns
connection state/listeners. `WaypointsClient.acceptServerPolicy()` invokes
`ServerPolicyEnforcement` immediately. Disconnect/join resets policy. This is
cooperative enforcement; modified clients can ignore it.

- The entire-mod bit gates ticks, commands, screens and rendering. Blocked input is
  consumed before the tick gate to prevent replay when restrictions lift.
- wTrapping applies the sneak, sign and wTrapping bits. wWaypoints shows their notices only
  while wTrapping is installed.
- Effective restrictions never overwrite player configuration.

`ServerPolicyFeedback` owns styled, lock-icon notices when effective restrictions
change or a disabled-mod action is attempted. Duplicate policies stay quiet;
lifting restrictions clears only their own notice. Feedback remains available
with the entire mod disabled and does not change saved preferences.
`WUtilityCommandRegistrar` keeps `/wutility`
available while restricted. `WUtilityRestrictions` shares names with the Dev page;
process-local Dev restrictions add to the server mask and cannot lift it. Only an
authorized Dev settings instance stays available to undo local restrictions.

Use `ServerFeaturePolicyTest`, `ServerPolicyFeedbackTest`,
`PolicyChannelCompatibilityTest` and `SettingsDevPageTest` for focused checks.

## Optional integrations and compatibility boundaries

`ClientCommandRegistrar` is the shared command owner; loader entrypoints adapt
dispatcher/events. `/dev` is opt-in via launch-only `wwaypoints.devCommands`.
`dev/DeveloperPreviewState` affects presentation only; `screen/SettingsDevPage`
owns instance authorization. Previews must not grant auth, billing consent or access.

### OneConfig and OneClient

On Fabric, `OneConfigSettingsEntry` registers the wWaypoints mod tree through
`oneconfig:config`. From Minecraft 1.21, except 1.21.2-3, Kotlin Compose sources in
`src/oneclient/kotlin` (built by `gradle/oneclient-compose.gradle.kts`) are loaded
reflectively only when OneConfig is present. `canMatchOneClient` hides the Theme option
when they did not load. `OneClientPages` lists one marker
setting per settings section, and Mods > Waypoints shows them as tabs (General,
Keybinds, Sharing, Presets, Hoplite, Data). A `SettingRowDecorator` replaces each
marker with rows from OneConfig's UI kit (`OneClientRows`). OneClient draws each
section's header and card, so these pages add nothing to the OneClient sidebar.
Rows write through the classic helpers (`SettingsBackupActions`, `SettingsResetActions`,
sharing and party services), offer Reset to default from the row context menu, and
recompose only when `OneClientPageRefresh`'s snapshot of the displayed state changes.
Without the Compose classes the tree falls back to plain page links.
OneClient's on/off switch for wWaypoints gates features through `allowsMod()` like a
server ban, but only `serverAllowsMod()` closes screens: settings stay reachable and
world/dimension tracking continues so imports reach the current save.

With Match OneClient selected in Interface, the Waypoints key and window controls
open `OneClientWaypointScreen` instead of `WaypointListScreen`. That screen is a
`OneConfigComposeScreen` that uses OneClient's 1391x700 dp window and fit scale,
blur and active theme, including custom and Minecraft pixel themes. Like the
classic menu, it is a single page without scrolling: a list on the left; then
name and coordinates, the Label and Block Display panels side by side, and the
editor footer. Creating at a targeted block, label styling, templates, presets
and folder arrangement still open the classic screens over OneClient. Classic
screens always keep the wWaypoints palette.

wWorld Map consumes `SettingsExtensions`, `ScreenPopupHost`, `WaypointMapListPanel`,
common public controls and the world-render surface. Keep
`WaypointWorldRenderer.renderDefault(...)` unambiguous for its mixin target.
wWaypoints must run without wWorld Map; inspect the sibling's integration adapter
when changing this boundary instead of assuming old internal APIs are externally used.

`WaylandCursorRecoveryService` owns platform cursor recovery.
`RealmConnectionContext`, `LanWorldSession`, `WorldContextResolver` and
`ServerTransferService` own world identity; consult storage rules before changing it.
`ClientDimensionUtils` reuses the resolved dimension text while Minecraft's dimension ID
matches the last lookup. World and server transitions have their own lifecycle checks.

Mixins remain narrowly scoped native input/render/chat hooks.
[`build.mixin-resources.gradle.kts`](../../build.mixin-resources.gradle.kts) generates
the authoritative runtime list. Source JSON edits alone do not enable a hook;
compare configuration and processed resources. The build guide records registration
gaps and target-specific bridges.

## Verification

Run focused unit/source-contract tests before the affected target's broader checks.
One client is sufficient for creation, input and policy checks. Test changed
input and hover coordinates at a non-default UI scale. For multiplayer checks,
use distinct accounts as described in [build and verification](build-and-verification.md).
