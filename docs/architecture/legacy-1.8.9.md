# Minecraft 1.8.9 (Ornithe)

Use this guide when a change touches the `1.8.9-ornithe` node. Start with the
[architecture map](README.md) and [Build and verification](build-and-verification.md).

## Shape of the port

1.8.9 shares the one source tree. Its Minecraft API is too different for
Stonecutter conditions alone, so the node adds a **Mojang-shaped stand-in layer**:

| Piece | Where | Role |
| --- | --- | --- |
| Node and build | [build.ornithe.gradle.kts](../../build.ornithe.gradle.kts), `[ornithe."1.8.9"]` in [stonecutter.properties.toml](../../stonecutter.properties.toml) | Architectury Loom with ploceus (Feather gen2 mappings) and OSL; client and common sources compile together because 1.8.9 ships no server jar |
| Stand-ins | `src/legacy/java/com/wwaypoints/legacy` | Classes named and shaped like Mojang's (`GuiGraphics`, `Screen`, `Minecraft`, `Component`, `PoseStack`, `KeyMapping`, ...) over 1.8.9's own |
| Import mapping | the `1.8.9-ornithe` block in [stonecutter.gradle.kts](../../stonecutter.gradle.kts) | Rewrites Mojang and Fabric API imports to the stand-ins |
| Source lists | [legacy/included-sources.txt](../../legacy/included-sources.txt), [legacy/excluded-sources.txt](../../legacy/excluded-sources.txt), [legacy/shimmed-imports.txt](../../legacy/shimmed-imports.txt) | What the node compiles; everything except Mod Menu and the newer versions' mixins |
| 1.8.9 hooks | `src/legacy/java/com/wwaypoints/legacy/mixin`, [wwaypoints.legacy.mixins.json](../../src/legacy/resources/wwaypoints.legacy.mixins.json) | Ticks, world and HUD render events, chat, payloads, keys, plus 1.8.9 counterparts of the newer mixins (sign privacy, Controls order, notices) |
| Metadata | [src/legacy/resources/fabric.mod.json](../../src/legacy/resources/fabric.mod.json) | Entrypoints `WaypointsMod`, `LegacyBootstrap`, `WaypointsClient` |

Where a file needs genuinely different 1.8.9 code, it uses an `ornithe` Stonecutter
branch (`//? if !ornithe` / `elif ornithe`) instead of a stand-in; keep those narrow.

## Contracts the stand-ins keep

- **Coordinates and poses.** `GuiGraphics` mirrors its pose into the fixed-function GL
  matrix. Scissors take the rectangle in the current pose, like Mojang's since 1.21.4,
  and nested scissors intersect the transformed rectangles.
- **Camera.** `Camera.getPosition()` is the eye, like Mojang's. 1.8.9 draws the world
  relative to the feet, so the world render hook raises the GL origin by the eye height
  and fires before the hand pass (which resets the matrices).
- **Look of 1.21.11.** Widgets follow 1.21.11, not 1.20.1: text boxes draw inside their bounds, can centre their text and
  invert selected text. `LegacyScreenHost` draws `renderBackground` before each window, so a window that dims the world
  itself must override it on 1.8.9 too.
- **Outlines.** `ScreenLines` draws them as rectangles measured in screen pixels, like the newer line shader. GL's own lines
  are thinner on a slant and sink into the ground. Before the first outline of a frame the world hook adds the depth of
  water, ice and stained glass, which 1.8.9 doesn't keep.
- **Label letters.** `GlyphInk` reads which pixels a letter fills from the active font picture.
- **Drawing order.** `GuiGraphics` turns the depth test off, so later drawing covers earlier drawing; items turn it on for
  themselves only. `SymbolGlyphs` draws the arrows, dashes and other symbols 1.8.9's pixel font lacks: add any new symbol
  used in the mod's own text there and to `legacy_symbols.png`.
- **Text.** 1.8.9 chat text converts to the shared `Component` and back run by run,
  keeping colours, formats, click events, every tooltip and shift-click text; section-sign codes become styles.
- **Item opacity.** 1.8.9's item renderer forces opaque colours, so a faded item icon
  is drawn into a scratch framebuffer and composited at its alpha (`ItemOpacity`),
  like the newer versions' `LegacyItemAlphaRenderer`. Translucent text turns blending
  on, and `GuiGraphics.finish()` hands back the GL colour and blend state it found.
- **Input.** 1.8.9 reads input once a tick; `LegacyScreenHost.handleFrameInputs` reads it every frame while one of our
  windows is open, or drags and scrolling move 20 times a second. Keys are GLFW-numbered at the edge; `KeyMapping` wraps 1.8.9 key bindings
  and keeps a Mojang-style click count. `Options.keyMappings` follows 1.8.9's binding
  list when something else replaces it. `options.txt` stores bindings as numeric LWJGL
  codes (`0` is unbound), so code that reads the file directly (`BackupKeybindings`,
  `SneakKeybindMigration`) accepts both forms on this node. Backups move both ways: newer
  versions leave a 1.8.9 backup's key codes out, and 1.8.9 converts named keys to codes.
- **Items.** 1.8.9 keeps colours and wood types in metadata; `Item` carries it, and the
  registry maps flattened ids (`minecraft:red_wool`) both ways through
  `LegacyItemVariants` (renamed items such as `web`/`cobweb` included; lookups try a rename
  before the name, since `snow`, `melon` and `nether_brick` changed meaning), so saved and
  shared icons read the same on every version. A block's
  item comes from its state (`BlockItemCompat`), not `Block.asItem()`. A state read through
  `Level.getBlockState` remembers where it was read, because a double plant's upper half
  only names its plant through the half below it, and a skull its kind and a banner its colour through the block entity.
- **Meanings, not just names.** A stand-in must keep Mojang's meaning: `isWindowActive()`
  is window focus (`Display.isActive()`, not 1.8.9's in-game `focused`);
  `hasPermissions` asks the integrated server, since 1.8.9 servers don't send the level;
  `Level.clip` honours `ClipContext.Block` (COLLIDER skips foliage). Commands sent to the
  server must use 1.8.9 syntax (no `execute in ... run`).
- **Identity.** `User.getProfileId()` is never null; a session without a UUID gets the
  offline UUID, as 1.8.9's own server does.
- **Current server.** Joining by address (the `--server` launch option) leaves 1.8.9 without a
  server list entry, so `ConnectScreenMixin` notes the address and `getCurrentServer()` returns it.
  A left server's queued packets still run on the client thread; `ServerWaypointRuntime.isLate`
  spots those API calls by their missing connection.
- **LAN worlds.** 1.8.9 never receives the seed, so a LAN world is known by its host and name, as from 26.4.
- **Network switches.** A proxy logs in again on the same connection; `ClientLoginMixin` reports that as another join.
- **HUD.** `HudRenderCallback` also fires when F1 hides the game's HUD, because newer versions keep the labels.
- **Death location.** 1.8.9 servers don't send it; the client notes the death and
  publishes it on respawn, the order newer servers use.

## Resources

OSL's resource loader exposes the mod's assets; the jar bundles it and the OSL modules
it needs. The build writes `pack.mcmeta` with pack format 1, converts the JSON language
files to 1.8.9 `.lang` files, and ships `release-version.txt` and the GUI warmup list
through [build.mixin-resources.gradle.kts](../../build.mixin-resources.gradle.kts)
(its newer-version mixin configuration is removed).

## Not applicable on 1.8.9

Extras (`ExtraFeatures.enabled` is always false; the page and its keys are not added), Realms, Hoplite (1.21 servers; its settings page is hidden), anvil text privacy (item names are
plain strings) and Mod Menu. Limits of 1.8.9 itself: two actions on one key run only one of them, arrow keys don't move
between widgets, files can't be dropped on the window, and Teleport shows in Creative because servers don't send
permission levels.

## Verification

- `:1.8.9-ornithe:compileJava` and `:1.8.9-ornithe:test` with
  `-Pwwaypoints.targets=1.8.9-ornithe`. The shared unit tests run against the 1.8.9
  build; [legacy/excluded-tests.txt](../../legacy/excluded-tests.txt) and
  [legacy/excluded-test-methods.txt](../../legacy/excluded-test-methods.txt) list the few
  that cover newer-only features or read newer Minecraft classes.
- `:1.8.9-ornithe:runClient -Pwwaypoints.devWorld=<name>` opens a flat creative world on
  start. With that property, `LegacyDevProbe` reads commands from
  `run/1.8.9-ornithe/rig189/cmd.txt` (clicks, right-clicks, holds and drags with the real
  cursor, typing, key presses, screenshots, state, fps, window resize, dimension change, a
  one-frame draw trace, the icon item a block gives, every item id as icons save it) so a
  script can exercise the client. It and `LegacyDevWorld` live in `com.wwaypoints.legacy.dev`, which the
  jar task leaves out; `LegacyDevHooks` loads them only in a dev run with that property.
- `LegacySourceListTest` fails until a new shared class is listed as built or left out on 1.8.9.
- [tools/version-parity](../../tools/version-parity/README.md) plays the same script here and in 1.21.11 and compares them.
- A passing compile or test run does not establish runtime behavior; check the changed
  screens or rendering in the 1.8.9 client, as for any other node.
