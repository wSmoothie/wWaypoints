# UI, labels, rendering, and input

See the [architecture map](README.md), [contributing guide](../../CONTRIBUTING.md) and [data and storage](data-and-storage.md).

## Screen ownership

| Entry point | Responsibility boundaries |
| --- | --- |
| [`WaypointListScreen`](../../src/client/java/com/wwaypoints/client/screen/WaypointListScreen.java) | `WaypointList*` helpers own the tree, selection, drag/drop, fields, menus, rendering and undo. `WaypointListLayoutCacheModel` shares geometry across render and input. Rebuilds and fold frames invalidate it even when row counts match. |
| [`SettingsScreen`](../../src/client/java/com/wwaypoints/client/screen/SettingsScreen.java) | `Settings*Page`, lifecycle/navigation/render coordinators, search, row controls, and composer helpers own page behavior. |
| `PresetLibraryScreen` | Preset management, account sending and requests. Tab reveals preset row actions as it traverses the library. The library and Label Stylist share hosted `PresetBlockPropertiesScreen` and `PresetBlockPropertiesActions`. `BlockPropertiesEditSession` saves live slider edits after a gesture. |
| `TemplateEditorScreen` | Shared template library for structure editing, direct application, and integration placement callbacks. Both template lists preserve inline rename drafts through layout rebuilds. Clicking elsewhere while the field is scrolled out of view leaves the draft pending. |
| `SettingsImportPage` | Data controls; `SettingsBackupActions` owns backup/restore, while `ImportFromWorldScreen` owns saved-world copying. |
| `WaypointShareScreen` | One-time recipients and local/durable folder sharing flows with focused sharing helpers. |

`WaypointListMutationPolicy` guards Party and durable-folder previews and edits. Folder drops and adds use `canAddMemberToFolder`.
`WaypointListHoverDistance` is shared by list/map rows; folders and unrelated dimensions have no distance.
`WaypointUndoHistoryStore` resolves history by world, storage location, active dimension and
restore generation on each operation. The editor and map share these stacks. Gameplay edits and
dimension copies retire the changed dimension’s snapshots. External revisions still guard shared edits.
`WaypointListTickController` tracks pending edits across selection changes and queues them
after 250 ms idle or on close/removal. An intervening manager save covers earlier edits.
`WaypointListFoldActions` saves on click. Dragging a closing container removes temporary child rows.
Navigation reloads folds. Before input, reloads cancel drags and key capture, then rebind selections within a save or clear them across contexts.
`WaypointListSearchIndex` rechecks names and coordinates and releases cached labels on clear. Ctrl+F focuses list or map search.
Resizing keeps search focus and selection within a save. Enter and Select All use direct matches. Enter and Down protect drafts.

`ImportUiChrome` shares regular-weight frames and inherits the visible parent's scale.
Backup restore applies the setup immediately through `LiveBackupRestore` with recovery/rollback; templates retain file exchange and presets use account sharing.
`XaeroImportSession` owns usable-source selection, request generations and scan/import outcomes;
zero-count sources expose no form. `XaeroImportScreen` coordinates the flow, while
`XaeroImportAppearance` builds inline optional rows and `XaeroFormViewport` scrolls them
without changing text scale or footer geometry. Rebuilds retain field state/focus.
Saved-world selection supports mouse/arrow keys; empty/error states expose recovery actions.
Import services retain ownership of data mutation.

`Ui*` classes supply theme, buttons, sliders, dropdowns, viewport controls, texture buttons,
animation, tooltips, and popups. Reuse existing assets and native integer raster sizes.
`UiKeyActivation` centralizes action keys. Dropdowns stage arrow-key choices while open,
commit with Enter/Space and cancel on Escape/focus loss. Overflowing dropdown menus, the Settings navigation and content, Templates, and Stylist properties share scrollbar pointer geometry. The Template Import dialog captures wheel input before it reaches its parent list. Buttons, icon buttons and toggles
support focused activation. Waypoint rows and icon grids accept arrow navigation and Enter, while focused search keeps its first-match shortcut. Item pickers need world data on versions that bind default item components during login.

`ScreenPopupHost` initializes hosted screens through vanilla `Screen.init(...)` and forwards
attach/detach lifecycle while retaining the visible parent for nested popups.
Window resizing propagates through that parent chain before rebuilding the active popup. External hosts use `renderHostedContent` for popup styling.
Dropdown placement uses the active screen's logical dimensions to fit rows above or
below its trigger and keep rendering and input aligned at custom menu scales.
Modal rendering uses `GuiCompat.beginOverlay` before the backdrop to flush parent batches
and preserve the legacy GUI depth boundary. Preset, import and reset dialogs share the title-bar close affordance. Menu scale keeps bitmap text at a minimum of one physical pixel per font pixel, with compact frame layout and scrolling when space is limited.

`UiToast` holds up to four expiring, topic-scoped notices: a newer state replaces its
own topic without erasing unrelated invitations or restrictions. `UiToastRenderer`
draws popup-style cards with titles, wrapped bodies and existing 16-pixel UI assets,
respecting animation preferences. Standard cards match vanilla's 230 x 56 multiline
toast size, with compact paragraph gaps; longer text expands without clipping.
Registered `ToastOverlayMixin` draws once after
vanilla's toast pass in gameplay and menus, below its highest occupied slot. Reading
the slot extent also covers multiline toasts and gaps left by expired notices.
Notices never take focus or input.

Preferences > Notifications is built by `SettingsNotificationsPage`. `NotificationPreferences`
owns topic visibility and one shared 1?30 second popup duration, defaulting to 3 seconds.
`UiToast` filters presentation centrally; sharing delivery, polling and acknowledgement
continue when notices are hidden. Only popup notification categories appear here; ordinary
menu status text and chat/actionbar feedback retain their original behavior and timing.
The tab's generated monochrome bell is a native 16 x 16 transparent raster asset.
Each notification switch has a compact play button that triggers `NotificationPreview`'s
local sample, including while muted, without changing preferences or sharing state.

`SettingsNavigationModel` defines direct destinations grouped into Preferences, Waypoints,
Integrations and Data. Hoplite belongs to Preferences; Integrations contains only extension-provided pages, and an extension may name its own group heading instead (`SettingsExtensions.register(id, group, ...)`). General includes the Interface section; Sharing includes Shared folders. The retired editor-customization page is absent from navigation/search; existing
non-Stylist waypoint editing retains its legacy saved preference. Data has one combined destination for backups, imports, saves and resets. `SettingsSidebarViewport`
scrolls independently, clips navigation input and rendering, and reveals newly selected pages.
The preset library and primary Label Stylist keep their specialized content layouts. Popup
label editors (preset, per-waypoint and special labels) use a compact centered frame with
full-width composer content and no settings sidebar. The three columns share one frame drawn before content clipping. Properties scroll above fixed footer actions.
Search routes all data results to the combined Data page; Waypoint Presets and its editor properties are excluded from indexing and search scopes.
Settings use a centered, permanently windowed frame with sidebar search, a fixed breadcrumb,
one pane divider, and accent section titles close to their row cards. Option labels are bold
with separately spaced, subdued descriptions; measurement and rendering share the same text gap. Sidebar icons reuse the
established native 16-pixel gear, keyboard and import textures, with the existing paper airplane for Sharing and a monochrome Hoplite helmet.
Templates skip search indexing and initial
row movement. The main waypoint window has its own title-bar close action.

Settings search collection must be read-only: `SettingsComposerPanelBuilder` indexes static
entries before mutable composition preparation. `FactoryResetService` and settings reset
helpers delete owned data before rebuilding defaults/presets; failed deletion must not silently
write fresh defaults over a partial reset.

Row labels reserve space for an adjacent `SettingsRevertButton`, visible only when its
`DefaultSetting` differs from the default. Reverts use each control's normal mutation/save
handler; restricted toggles compare saved preferences separately from effective display.
The native reset icon gains a padded hover background without shifting labels or controls.
`SettingsComposerDefaults` resolves preset origins, source presets and special-label defaults
for row resets in each Stylist mode. The waypoint menu and main settings share scale and frame bounds through `UiMenuFrameLayout`. The Settings shortcut respects opening-animation preferences; Back (or Escape) returns to that menu, while Close exits to gameplay. All-settings reset remains in Data, preserving saved data and using the same three-second hold countdown as factory reset.

Sections are always expanded; stored `ModConfig.collapsedSettingsSections` keys are inert
compatibility data. `SettingsShellRenderer` owns section card geometry. Standalone and paired switches share the
far-right edge, with compact pencil menu buttons immediately to their left. `SettingsExtrasPage`
owns Extras: its isolated master card keeps the switch anchored; while off, only the opt-in and padded red warning appear. Enabling hides the warning and reveals a separate options card. Keybinds omits its Extras section while off. Extras
contains Hold Sneak and Toggle Sneak bindings, then a card-integrated Advanced row; `SettingsToggleSneakDisclosure` owns its animated reveal, scroll bounds and hidden-input gating.
Search indexes collapsed Advanced options only while Extras is enabled and expands Advanced on navigation; Keybinds links open the inline controls. Search presents all
ranked matches as standard clickable rows grouped by destination, with compact arrow actions
and a scope filter. Short queries match word prefixes rather than description substrings. Enter
opens the best match while the search field has focus; Escape clears the query. Search deduplicates menu shortcuts and navigates to the owning control rather than building
a second inline editor. The preset library uses responsive name/preview/action geometry shared by standalone and embedded
library views; narrow rows place actions below the name to preserve readable labels. Embedded
preset and template cards share the content gutter. `TemplateStructureModel` reads stored block
and clump offsets and captured shape boxes. `TemplateStructureCamera` defaults to yaw 130,
pitch 25, with labels off; its optional automatic mode uses top-down for a single Y layer
or scores oblique angles for separation and fit. `TemplateStructureDrawing` unions
coplanar faces into translucent shapes with antialiased outlines; `TemplateStructureRaster` creates
bounded high-resolution thumbnails without a loaded world. `TemplateStructurePreview` caches
geometry and GPU textures, releasing invalidated/evicted textures. Large structures aggregate the full
extent. Template cards center their controls, separate bold names from subdued dimensions, and
use `TemplateGroupPresetPicker` for immediate group-preset selection in both list surfaces.
Its dropdown options show fitted live compositions through `LabelPresetPreviewRenderer`, shared
with preset library cards; each option uses the actual group name, color and icon while
library cards retain their generic samples. Preset names remain separate from samples.
`PresetLibraryBlockPreviewRenderer` reads effective block opacity/color and caches bounded antialiased cube thumbnails from `PresetLibraryBlockPreviewRaster` at the current GUI/menu display scale, scaling the configured outline weight with the cube so resizing preserves its proportions without enlarged logical-pixel scanlines.
`UiActionContent` centers native icons and text for action buttons/dropdown headers.
`TemplateStructureLabels` projects up to four cached member label styles over the expanded
structure, including block-only members without changing saved visibility. The group label
belongs only to an explicitly collapsed preview. Camera experiments use launch-only
`TemplatePreviewDevState`.

## Label model and resolution

`WaypointLabelAnchor` shares base positions, model bounds, configured height resolution and dynamic
player-eye height between the HUD and the optional wWorld Map adapter. Label height must not change the stored waypoint position or ground-level actions.

The modern label type is `Waypoint.LabelType.STYLIST`. Serialized `TEXT`, `ICON`, and
`INITIAL` values remain compatibility inputs; removing them requires a deliberate migration.
`label/compose/LabelComposition` owns ordered icon, text, distance, and shape layers plus
group offset. Elements/`ElementStyle` own visibility, transforms, appearance, and angle rules.
`label/preset/LabelGlobals` holds whole-label behavior and scale curves.

[`LabelPresetStore`](../../src/client/java/com/wwaypoints/client/label/preset/LabelPresetStore.java)
is the registry authority. `WaypointLabelPresetService` applies preset IDs, composition, and
block properties; default application copies composition but clears waypoint globals.
Detached edits can create per-waypoint snapshots. Do not assume every preset property is either always copied or always live.

[`LabelPresetResolver`](../../src/client/java/com/wwaypoints/client/label/preset/LabelPresetResolver.java) centralizes the distinction:

- Stored composition prefers the waypoint snapshot, then special-feature appearance,
  source preset, and global config fallback.
- Stored globals prefer waypoint globals, then special-feature globals and source-preset
  globals. There is no per-type creation-default fallback.
- Scale-curve resolution deliberately prefers source-preset globals over a waypoint's
  stored globals so preset curve changes can propagate to bound waypoints.
- Effective display resolution can apply receiver-only appearance via
  `ReceivedLabelAppearanceService`; persistence/transport use canonical stored appearance.

Primary Label Stylist means `SettingsScreen.Page.WAYPOINTS_LABEL_STYLIST` for global/default
editing. Secondary Label Stylist means `SettingsScreen.waypointLabelStylist(...)` and
`detachedStylistActive()` for a specific waypoint. Changes to preset application, colors, reset, block properties, preview, and undo must work in both modes. `SettingsDetachedStylistBase` lets a synced change reach the open detached editor, except in layers the player changed.

## HUD label pipeline

[`WaypointOverlayLabelRenderer`](../../src/client/java/com/wwaypoints/render/WaypointOverlayLabelRenderer.java)
selects visible items, projects camera-relative positions into the HUD, resolves fade/scale,
and dispatches label drawing/focus behavior. `WaypointOverlayFocusState` owns selection/focus state.
`LabelProjection` and `LabelScaleMath` keep projection/scaling math shared.
The renderer uses the render manager, including projected dimensions, rather than baking HUD
coordinates into stored waypoints. Labels must update with the camera every frame.
With `useBlockModel`, `WaypointLabelAnchor` uses the highlight shape cache's live/stored
bounds: horizontal union center and highest model top, retaining the existing unit-cube
height-offset clearance. Collapsed groups average those member anchors; dynamic Y and coordinate-based visibility/fade rules remain independent of model anchoring.
`GnetumCompat` disables optional Gnetum caching for this HUD element through its own API; without that mod it is a no-op.

`render/LabelCompositionRenderer` coordinates layout and draw helpers: `LabelCompositionLayoutEngine`, `LabelCompositionDrawEngine`, `LabelCompositionIconDraw`,
and `LabelCompositionShapeDraw`. `TextInkMetrics`/`TextInkBounds` measure visible glyph bounds;
font advance/line height are fallback spacing, not visible pixels. `FirstLetterIconMath` and `ShapeMaskRenderer` own first-letter/mask geometry.

`WaypointLabelGraphics` delegates item resolution/clipping to vanilla. Modern submitted-item alpha uses `GuiItemAlphaCaptureMixin`/`GuiRendererItemAlphaMixin`;
older targets use `LegacyItemAlphaRenderer`/`LegacyItemAlphaComposite` with a reusable target.
Do not increase Minecraft's global GUI item-atlas base size to improve one label: its native texel/output relationship is shared by all items and enchantment glint.
Texture source regions and output dimensions remain distinct in the GUI compatibility facades.

## World highlight pipeline

[`WaypointWorldRenderer`](../../src/client/java/com/wwaypoints/client/WaypointWorldRenderer.java)
renders block fills, outlines, and connections through loader/version world callbacks. Outlines are sorted by render type to limit draw calls.
Only split passes inspect transparent hosts after distance and group culling. `GameRendererPostCompositeFillMixin` supplies post-Iris fills.
`WaypointSettingsResolver` combines defaults and overrides. World and HUD passes share
projected navigation but compute group distances separately. Check both for visibility changes.

`BlockModelRenderPass` indexes owners in `getWaypointAt` order and reuses models for one draw.
`BlockModelHighlightShapeCache` releases live shapes on world changes and disconnect. Saved models stay on their waypoints.
`BlockModelHighlightGeometry` draws single boxes directly. `BlockModelSurface` shares local faces and
edges of standalone models. Clump joins use `BlockModelClumpBoundary` and `ClumpModelOutline`.
`ClumpInteriorSupports` removes enclosed legs. `ClumpCubeHighlightGeometry` handles cube clumps.
`WorldBlockIconService` and screen helpers resolve block icons separately.

Version glue belongs in `compat`, native loader adapters, and narrow mixins:

- `CompatVertex` finalizes legacy vertices; `WaypointBlockRenderTypes` resolves legacy
  line-render-type width versus modern per-vertex width.
- `RenderPipelineBuilderCompat` supplies depth comparison/bias, including reversed depth.
- `LevelRendererLateWaypointMixin` hooks the 26.2 late pass; `WaypointLateWorldRenderer` owns GPU buffer cleanup.
- In 26.3, `MultiBufferSource` routes highlights to the solid phase under Improved Transparency, retaining depth testing and alpha blending.
- Fabric callbacks change across supported releases; registering a manager alone does
  not register a render hook. Forge pose contracts also vary by target.

Check native adapters and focused compatibility tests before moving a render callback or
changing matrices, pipelines, batching, or descriptors. Rendering bugs can be silent.

## OneClient native windows

With Match OneClient enabled, `MinecraftNativeScreenRouteMixin` asks `NativeScreenRoutes` to replace
classic screens with design-ui windows from `src/oneclient/kotlin`. `OneClientRoutes` maps classes to
factories. Returning null keeps the classic screen, including placement workflows with external callbacks.
Native windows use classic sizing helpers and write through the shared models and services.
`OneClientHostScreen` gives every version the same render and input methods; keep Minecraft version
differences there or in `client/compat`, not in windows. From 26.2 the route hook targets `Gui`.

`McPreviewOverlay` draws game previews in clipped Compose bounds after the Compose pass.
`McPreviewLayer` hides lower slots behind dialogs. Item icons use PolyCompose `McItemIcon`.
`UiToast` forwards notices through the OneConfig notification sink while native UI is active.

## Coordinates, tooltips, and native input

`UiScale`, `CompatScreen`, `InputCompat`, and screen coordinators translate native input
into logical menu coordinates. Keep logical hit tests separate from screen-space tooltip anchors.
`GuiCompat.tooltip` receives actual screen mouse coordinates after restoring the menu pose;
`LegacyGuiTooltip` preserves vanilla's final tooltip pass on older targets. Verify changed hover text at non-1.0 menu scale and near the right/bottom edges.
`UiDropdownPointer` retains logical menu coordinates while hiding the pointer from background
rendering. `UiDropdown` captures input through its closing animation; screen controllers route
clicks/scrolls before field commits or navigation, and cancel background drags on release.
Tooltip queues suppress background tooltips during capture while retaining vanilla placement and appearance.

`LegacyGuiTextureBlit` scopes blending/tint for older native blits; scissor compatibility
accounts for pose transforms and loader module boundaries, only for wWaypoints and
mods with a `SettingsExtensions` page (`PoseScissorScreens`): others scale their own clips before 1.21.4.
`SdlInputCompat`, `GLFW26`, `NumericKeyInput`, and `NativeFileDialogCompat` adapt 26.3
SDL input/dialogs while retaining older native behavior and persisted key names.

Keybinding guards, Toggle Sneak and server feature-policy ownership are covered in
[runtime and integrations](runtime-and-integrations.md). UI controls display effective
restriction state without rewriting player preferences; input/render boundaries also enforce policy, so disabled controls alone are insufficient.

## Public integration and verification pointers

`SettingsExtensions`, `ScreenPopupHost`, shared public UI controls, and `WaypointMapListPanel`
are intentional wWorld Map integration surfaces. `WaypointWorldRenderer.renderDefault(...)`
is also a deliberate mixin target. Keep wWaypoints functional without wWorld Map installed.

Focused tests under `src/test/java/com/wwaypoints` include:

- `render/WaypointOverlayLabelRendererTest`, `render/WaypointLabelAlphaCompatibilityTest`.
- `client/WaypointLineWidthContractTest`, `client/ItemAtlasResolutionCompatibilityTest`,
  `client/BlockModelClumpBoundaryTest`, `client/ClumpModelOutlineTest`, `client/ClumpInteriorSupportsTest`.
- `client/screen/WaypointListHitGeometryTest`, `client/screen/WaypointListMutationPolicyTest`,
  `client/screen/SettingsComposerPanelBuilderContractTest`, `client/FactoryResetServiceTest`.
- `client/compat/LegacyGuiTooltipCompatibilityTest`, `client/compat/SdlInputCompatibilityTest`,
  `client/KeybindModifierGuardTest`, `client/ToggleSneakUseItemMixinCompatibilityTest`.

Automated contracts/compilation do not prove visual appearance. Inspect changes in game,
including a non-default UI scale, before calling them finished.
