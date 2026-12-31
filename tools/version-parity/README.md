# Version comparison

Checks that wWaypoints looks and works the same in every Minecraft version and loader. One script
([ParityScript](../../src/parity/java/com/wwaypoints/dev/parity/ParityScript.java)) runs inside a real development client
on a local vanilla server. After every step it records the open window's widgets, the saved waypoints and a picture.

| File | Purpose |
| --- | --- |
| `run.py` | Plays the script in one target, for example `python tools/version-parity/run.py 1.8.9-ornithe --out results` |
| `compare.py` | Compares the results with 1.21.11 Fabric and writes a page with pictures side by side |
| `expected.json` | Differences that are meant to be there, each with the reason |
| `targets.py` | The list of targets for the GitHub workflow |

Starting a server means accepting the [Minecraft EULA](https://aka.ms/MinecraftEULA). Run it where nobody is using the
screen: under `xvfb-run` on Linux, or on a private desktop on Windows.

An unexpected difference fails the comparison. Fix it, or add it to `expected.json` with the reason. A window much blurrier
than in 1.21.11, or with a lighter or darker world behind it, fails too, if Pillow is installed. Other picture differences never do, because Minecraft's own font, items
and lighting change between versions, so look through them after visual changes.

The script calls the open window directly. It doesn't press real keys, share between two accounts or judge how something
feels. Drag a slider and scroll by hand, or with real mouse messages and a recording, after changing how input arrives. Released jars never contain it: the code in `src/parity` is only built with `-PwwaypointsParity=true`.

To cover a new window or action, add a step to `ParityScript`. It must not need Minecraft classes that only some versions
have; put those in `ParityGame`.
