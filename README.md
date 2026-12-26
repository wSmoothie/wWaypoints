# wWaypoints

Client-side Minecraft waypoints mod for Fabric, Quilt, NeoForge, and Forge.

- **Downloads:** [Modrinth](https://modrinth.com/mod/wwaypoints)
- **Support & Issues:** [Discord](https://discord.gg/xpWYbftpgk)
- **Patreon:** [wSmoothie](https://www.patreon.com/cw/wSmoothie)

## Features

- **Waypoints & organization:** Single-block waypoints, multi-block clumps, groups, and two-level folders, managed in a dedicated editor with search, undo, and import/export.
- **Custom labels:** Per-waypoint and preset-based label styling via the Label Stylist.
- **Creation tools:** Quick-create painting, templates, death waypoints, and chat coordinate capture.
- **Sharing:** Automatic account verification using your signed-in Minecraft account (no Patreon required for basic sharing). Optional Patreon membership unlocks durable shared folders, Party Folder hosting, and expanded one-time sharing.
- **Server policies:** Honors connection-scoped `wwaypoints:policy` restrictions from servers running `wUtilities` (the entire mod, plus the sneak and sign features in wTrapping) without overwriting local preferences.

## Supported Platforms

| Loader | Minecraft versions |
| --- | --- |
| Fabric | 1.20 – 1.21.11, 26.1 – 26.4.1 |
| Quilt | 1.20 – 1.21.11, 26.1 – 26.3 (shared Fabric/Quilt artifact) |
| NeoForge | 1.20.1 – 1.21.11, 26.1 – 26.4.1 |
| Forge | 1.20 – 1.20.4, 1.20.6, 1.21 – 1.21.1, 1.21.3 – 1.21.11, 26.1 – 26.4.1 |

On 26.4 and 26.4.1, Fabric API requires Fabric Loader 0.20.0 or newer. Quilt Loader 0.30.2 provides 0.19.5.

Java requirements follow Minecraft: Java 17 (`1.20`–`1.20.4`), Java 21 (`1.20.5`–`1.21.11`), and Java 25 (`26.1`+).

## Building & Development

This project uses a unified [Stonecutter](https://stonecutter.kikugie.dev/) matrix (default development target: `1.21.11-fabric`). Pass `-Pwwaypoints.targets=<target>` to avoid configuring the full matrix for local builds:

```powershell
# Run tests or build a single target
.\gradlew.bat '-Pwwaypoints.targets=1.21.11-fabric' ':1.21.11-fabric:test'
.\gradlew.bat '-Pwwaypoints.targets=1.21.11-fabric' ':1.21.11-fabric:build'

# Build all distribution cohort JARs into build/cohorts
.\gradlew.bat buildCohorts
```

Launch the default development client:

```powershell
.\gradlew.bat '-Pwwaypoints.targets=1.21.11-fabric' ':1.21.11-fabric:runClient'
```

See [CONTRIBUTING.md](CONTRIBUTING.md) to get started and the [architecture guide](docs/architecture/README.md) for how the code is organized.

## License

wWaypoints is licensed under the [GNU Affero General Public License v3.0](LICENSE), with an additional permission for combining it with Minecraft, mod loaders and other mods. That permission does not cover closed-source clients. Forks need their own name and icon, and must keep the wWaypoints attribution. See [NOTICE.md](NOTICE.md).

The online sharing service is hosted separately and is not part of this repository. Only official wWaypoints releases may connect to it without written permission.
