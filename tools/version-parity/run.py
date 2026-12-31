"""Runs the version comparison script in one Minecraft version against a local vanilla server.

python tools/version-parity/run.py 1.8.9-ornithe --out build/version-parity/results [--java8 <java>] [--java <java>]

Run it where nobody is using the screen: under xvfb-run on Linux, or on a private desktop on Windows.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import time
import urllib.request

ROOT = Path(__file__).resolve().parents[2]
MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
GROUND = 200
# The same starting options everywhere, so a difference comes from the mod or the version.
OPTIONS = {"guiScale": "2", "lang": "en_us", "onboardAccessibility": "false", "skipMultiplayerWarning": "true",
           "joinedFirstServer": "true", "tutorialStep": "none", "pauseOnLostFocus": "false", "maxFps": "60",
           "renderDistance": "4", "simulationDistance": "5", "narrator": "0", "useNativeTransport": "false", "enableVsync": "false",
           "soundCategory_master": "0.0", "fullscreen": "false", "overrideWidth": "1280", "overrideHeight": "720"}


# x, z on the platform, then the block's current name and its 1.8.9 name and data. ParityScript marks each of them.
BLOCKS = [(-3, -3, "snow[layers=3]", "snow_layer 2"), (-2, -3, "soul_sand", "soul_sand"), (-1, -3, "brewing_stand", "brewing_stand"),
          (1, -3, "cactus", "cactus"), (3, -3, "oak_stairs[facing=east]", "oak_stairs 0"), (-3, 3, "smooth_stone_slab", "stone_slab 0"),
          (-1, 3, "oak_fence", "fence"), (1, 3, "enchanting_table", "enchanting_table")]


def fetch(url, sha1=None):
    with urllib.request.urlopen(url, timeout=60) as reply:
        data = reply.read()
    if sha1 and hashlib.sha1(data).hexdigest() != sha1:
        raise SystemExit("Damaged download: " + url)
    return data


def server_jar(minecraft, cache):
    jar = cache / f"server-{minecraft}.jar"
    if not jar.exists():
        entry = next(v for v in json.loads(fetch(MANIFEST))["versions"] if v["id"] == minecraft)
        download = json.loads(fetch(entry["url"], entry["sha1"]))["downloads"]["server"]
        cache.mkdir(parents=True, exist_ok=True)
        jar.write_bytes(fetch(download["url"], download["sha1"]))
    return jar


def start_server(minecraft, java, folder, port, cache):
    empty(folder)
    folder.mkdir(parents=True)
    (folder / "eula.txt").write_text("eula=true\n")
    old = minecraft == "1.8.9"
    (folder / "server.properties").write_text("\n".join([
        f"server-port={port}", "server-ip=127.0.0.1", "online-mode=false", "enforce-secure-profile=false", "white-list=false", "enforce-whitelist=false",
        f"level-type={'FLAT' if old else 'minecraft:flat'}", f"gamemode={'1' if old else 'creative'}", "level-seed=1",
        "spawn-monsters=false", "spawn-animals=false", "spawn-npcs=false", "generate-structures=false",
        "view-distance=4", "spawn-protection=0", "allow-flight=true", "motd=parity", ""]))
    return subprocess.Popen([java, "-Xmx768M", "-jar", str(server_jar(minecraft, cache)), "nogui"], cwd=folder,
                            stdin=subprocess.PIPE, stdout=open(folder / "out.log", "w"), stderr=subprocess.STDOUT,
                            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))


def empty(folder):
    """Old waypoints in the game folder would look like a difference, so give up rather than keep them."""
    for _ in range(20):
        shutil.rmtree(folder, ignore_errors=True)
        if not folder.exists():
            return
        time.sleep(1)
    raise SystemExit(f"{folder} is still in use.")


def text(path):
    return path.read_text(encoding="utf-8", errors="replace") if path.exists() else ""


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("target")
    parser.add_argument("--out", type=Path, default=ROOT / "build/version-parity/results")
    parser.add_argument("--java", default="java", help="Java for the server of a current Minecraft version")
    parser.add_argument("--java8", default="java", help="Java 8 for the 1.8.9 server")
    parser.add_argument("--port", type=int, default=25599)
    parser.add_argument("--minutes", type=int, default=25)
    args = parser.parse_args()
    minecraft, loader = args.target.rsplit("-", 1)
    out = (args.out / args.target).resolve()
    empty(out)
    out.mkdir(parents=True)

    run = ROOT / "run/version-parity" / args.target
    empty(run)
    (run / "mods").mkdir(parents=True)
    options = dict(OPTIONS)
    if minecraft == "1.8.9":
        options["lang"] = "en_US"
        options.pop("overrideWidth"), options.pop("overrideHeight")
    (run / "options.txt").write_text("".join(f"{k}:{v}\n" for k, v in options.items()))

    gradle = [str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")), "--no-daemon", "--console=plain",
              f"-Pwwaypoints.targets={args.target}", "-PwwaypointsParity=true", f"-PwwaypointsParityRun={run}"]
    flags = getattr(subprocess, "CREATE_NO_WINDOW", 0)
    for wait in (0, 60, 180, 300):
        time.sleep(wait)
        with open(out / "build.log", "w") as log:
            # Also fetches what the game itself needs, so that a refused download is retried here.
            built = subprocess.run(gradle + [f":{args.target}:versionParityJar", f":{args.target}:runClient", "--dry-run"],
                                   cwd=ROOT, stdout=log, stderr=log, creationflags=flags)
            if not built.returncode:
                built = subprocess.run(gradle + [f":{args.target}:versionParityJar"], cwd=ROOT, stdout=log, stderr=log, creationflags=flags)
        if not built.returncode or not re.search("Could not (resolve|GET|get resource)|was not found in any", text(out / "build.log")):
            break
    if built.returncode:
        print(text(out / "build.log")[-6000:])
        raise SystemExit("The comparison mod did not build.")
    if loader in ("forge", "neoforge"):
        shutil.copy(ROOT / f"build/version-parity/wwaypoints-version-parity-{args.target}.jar", run / "mods")

    server_folder = run.parent / f"server-{minecraft}-{loader}"
    server = start_server(minecraft, args.java8 if minecraft == "1.8.9" else args.java, server_folder, args.port, run.parent / "cache")
    end = time.time() + args.minutes * 60
    game = None
    try:
        while "Done (" not in text(server_folder / "out.log"):
            if server.poll() is not None or time.time() > end:
                raise SystemExit("The server did not start:\n" + text(server_folder / "out.log")[-3000:])
            time.sleep(1)

        def say(line):
            server.stdin.write((line + "\n").encode())
            server.stdin.flush()

        for rule in (("doDaylightCycle", "advance_time"), ("doWeatherCycle", "advance_weather"), ("doMobSpawning", "spawn_mobs")):
            for name in rule:
                say(f"gamerule {name} false")
        say("time set 6000")
        environment = dict(os.environ)
        game = subprocess.Popen(gradle + [f"-PwwaypointsParityOut={out}", f"-PwwaypointsParityPort={args.port}", f":{args.target}:runClient"],
                                cwd=ROOT, env=environment, stdout=open(out / "game.log", "w"), stderr=subprocess.STDOUT, creationflags=flags)
        joined = False
        while game.poll() is None and time.time() < end and not (out / "outcome.txt").exists():
            if not joined and "joined the game" in text(server_folder / "out.log"):
                joined = True
                time.sleep(3)
                say("tp @a 0 210 0")
                time.sleep(2)
                say(f"fill -3 {GROUND - 1} -3 3 {GROUND - 1} 3 {'stone' if minecraft == '1.8.9' else 'minecraft:stone'}")
                time.sleep(1)
                old = minecraft == "1.8.9"
                say(f"setblock 1 {GROUND - 2} -3 " + ("stone" if old else "minecraft:stone"))
                say(f"setblock 1 {GROUND - 1} -3 " + ("sand" if old else "minecraft:sand"))
                for x, z, name, old_name in BLOCKS:
                    say(f"setblock {x} {GROUND} {z} " + (old_name if old else "minecraft:" + name))
                # Facing the seeded waypoints, slightly up.
                say(f"tp @a 0.5 {GROUND} 0.5 180 -5")
            time.sleep(1)
        for _ in range(30):
            if game.poll() is not None:
                break
            time.sleep(1)
    finally:
        if game and game.poll() is None:
            if os.name == "nt":
                subprocess.run(["taskkill", "/F", "/T", "/PID", str(game.pid)], capture_output=True, creationflags=flags)
            else:
                game.kill()
        if server.poll() is None:
            try:
                server.communicate(b"stop\n", timeout=20)
            except (subprocess.TimeoutExpired, OSError):
                server.kill()
    outcome = text(out / "outcome.txt")
    print(args.target, outcome or "did not finish", flush=True)
    if outcome != "complete":
        print(text(out / "game.log")[-5000:])
        print(text(server_folder / "out.log")[-1500:])
        sys.exit(1)


if __name__ == "__main__":
    main()
