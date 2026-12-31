"""Upload the files of one GitHub release to Modrinth.

Every file is checked before the first upload. Files that are already on Modrinth
are compared and skipped, so a run that stopped halfway can simply be run again.
"""
import argparse
import hashlib
import io
import json
import os
from pathlib import Path
import re
import time
import tomllib
import urllib.error
import urllib.request
import uuid
import zipfile

API = "https://api.modrinth.com/v2"


class PublishError(Exception):
    pass


def require(condition, message):
    if not condition:
        raise PublishError(message)


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args):
        raise PublishError("Modrinth redirected the request, so the token was not sent on.")


class Modrinth:
    def __init__(self, token, sleep=time.sleep):
        self.token, self.sleep = token, sleep
        self.opener = urllib.request.build_opener(NoRedirect())

    def request(self, path, data=None, content_type=None, private=False):
        headers = {"User-Agent": "wSmoothie/wWaypoints release workflow"}
        # Reading is public, so the token only goes out with uploads.
        if private:
            headers["Authorization"] = self.token
        if content_type:
            headers["Content-Type"] = content_type
        for attempt in range(4):
            try:
                with self.opener.open(urllib.request.Request(API + path, data, headers), timeout=120) as response:
                    return json.load(response)
            except urllib.error.HTTPError as error:
                # A 429 is refused before anything is created, so waiting and repeating is safe.
                if error.code == 429 and attempt < 3:
                    wait = error.headers.get("Retry-After") or error.headers.get("X-Ratelimit-Reset") or "60"
                    self.sleep(min(int(wait), 120) + 1 if wait.isdigit() else 61)
                    continue
                detail = error.read(500).decode("utf-8", "replace")
                raise PublishError(f"Modrinth answered HTTP {error.code} for {path}: {detail}") from None
            except (OSError, ValueError) as error:
                raise PublishError(f"No usable answer from Modrinth for {path} ({type(error).__name__}). "
                                   "Run the workflow again; uploaded files are recognised and skipped.") from None

    def create(self, payload, filename, raw):
        boundary = uuid.uuid4().hex
        body = b"".join([
            f'--{boundary}\r\nContent-Disposition: form-data; name="data"\r\n'
            "Content-Type: application/json\r\n\r\n".encode(),
            json.dumps(payload).encode(),
            f'\r\n--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{filename}"\r\n'
            "Content-Type: application/java-archive\r\n\r\n".encode(),
            raw, f"\r\n--{boundary}--\r\n".encode()])
        return self.request("/version", body, "multipart/form-data; boundary=" + boundary, private=True)

    def check_token(self, payload):
        """Send a draft upload without its file. Modrinth checks the token, then refuses the upload."""
        payload = {**payload, "version_number": "token-check", "status": "draft"}
        body = ('--x\r\nContent-Disposition: form-data; name="data"\r\nContent-Type: application/json\r\n\r\n'
                + json.dumps(payload) + "\r\n--x--\r\n").encode()
        try:
            self.request("/version", body, "multipart/form-data; boundary=x", private=True)
        except PublishError as error:
            require("at least one file" in str(error), f"The Modrinth token was not accepted. {error}")
            return
        raise PublishError("Modrinth accepted an upload without a file. Look for a draft named token-check.")


def inspect(raw, mod_id):
    """Return the version each loader's metadata inside the jar gives for the mod."""
    with zipfile.ZipFile(io.BytesIO(raw)) as jar:
        names = set(jar.namelist())
        text = lambda name: jar.read(name).decode("utf-8-sig")
        manifest = text("META-INF/MANIFEST.MF").replace("\r\n", "\n").replace("\n ", "") \
            if "META-INF/MANIFEST.MF" in names else ""
        found = {}
        if "fabric.mod.json" in names:
            data = json.loads(text("fabric.mod.json"))
            ornithe = any(d == "osl" or d.startswith("osl-") for d in data.get("depends", {}))
            found["ornithe" if ornithe else "fabric"] = [(data["id"], data["version"])]
        if "quilt.mod.json" in names:
            data = json.loads(text("quilt.mod.json"))["quilt_loader"]
            found["quilt"] = [(data["id"], data["version"])]
        for loader, name in (("forge", "META-INF/mods.toml"), ("neoforge", "META-INF/neoforge.mods.toml")):
            if name not in names:
                continue
            data = tomllib.loads(text(name))
            # Early NeoForge used Forge's file name; 1.20.1 names its loader in the manifest instead.
            if any(d.get("modId") == "neoforge" for d in data.get("dependencies", {}).get(mod_id, [])) \
                    or re.search(rf"^{mod_id}-loader: neoforge\s*$", manifest, re.I | re.M):
                loader = "neoforge"
            found[loader] = [(m["modId"], m["version"]) for m in data["mods"]]
    result = {}
    for loader, mods in found.items():
        versions = [version for name, version in mods if name == mod_id]
        require(len(versions) == 1, f"{loader} metadata does not name {mod_id} exactly once.")
        if versions[0] == "${file.jarVersion}":
            versions = re.findall(r"^Implementation-Version: (.+?)\s*$", manifest, re.M)
        result[loader] = versions[0] if versions else None
    return result


def plan(config, version, changelog, channel, folder):
    """Match the downloaded files to files.json and check all of them."""
    downloaded = {path.name: path for path in Path(folder).glob("*.jar")}
    entries, problems = [], []
    for group in config["groups"]:
        for suffix, games in group["files"].items():
            filename = f"{config['title']} {version} {group['name']} {suffix}.jar"
            # GitHub replaces spaces in asset names with dots.
            path = downloaded.pop(filename.replace(" ", "."), None)
            if path is None:
                problems.append(f"missing from the release: {filename}")
                continue
            raw = path.read_bytes()
            try:
                found = inspect(raw, config["mod_id"])
                expected = set(group["loaders"]) | set(group.get("omit_loaders", []))
                require(set(found) == expected, f"is for {sorted(found)}, expected {sorted(expected)}")
                require(set(found.values()) == {version}, f"says version {sorted(map(str, set(found.values())))}")
            except (PublishError, zipfile.BadZipFile, KeyError, ValueError) as error:
                problems.append(f"{filename}: {error}")
                continue
            entries.append({"filename": filename, "raw": raw, "sha512": hashlib.sha512(raw).hexdigest(), "payload": {
                "project_id": config["project"], "name": f"{config['title']} {version}", "version_number": version,
                "version_type": channel, "changelog": changelog, "game_versions": games, "loaders": group["loaders"],
                "dependencies": [{"project_id": p, "version_id": None, "dependency_type": t, "file_name": None}
                                 for p, t in group["dependencies"].items()],
                "featured": False, "status": "listed", "environment": config["environment"],
                "file_parts": ["file"], "primary_file": "file"}})
    problems += [f"not listed in files.json: {name}" for name in downloaded]
    require(not problems, "Nothing was uploaded.\n" + "\n".join(problems))
    require(len({entry["sha512"] for entry in entries}) == len(entries), "Two files are identical.")
    return entries


def verify(remote, entry):
    payload, name = entry["payload"], entry["filename"]
    for key in ("project_id", "name", "version_number", "version_type", "status", "environment"):
        require(remote.get(key) == payload[key], f"{name}: {key} on Modrinth is {remote.get(key)!r}.")
    require((remote.get("changelog") or "").replace("\r\n", "\n").strip() == payload["changelog"],
            f"{name}: the changelog on Modrinth is different.")
    for key in ("game_versions", "loaders"):
        require(set(remote[key]) == set(payload[key]), f"{name}: {key} on Modrinth are {remote[key]}.")
    links = lambda items: {(d["project_id"], d["dependency_type"]) for d in items}
    require(links(remote["dependencies"]) == links(payload["dependencies"]), f"{name}: dependencies differ.")
    files = remote["files"]
    require(len(files) == 1 and files[0]["filename"] == name and files[0]["hashes"]["sha512"] == entry["sha512"],
            f"{name}: the file on Modrinth is different.")


def existing(entry, versions):
    payload = entry["payload"]
    matches = [v for v in versions if any(f["hashes"]["sha512"] == entry["sha512"] for f in v["files"]) or (
        v["version_number"] == payload["version_number"] and set(v["loaders"]) & set(payload["loaders"])
        and set(v["game_versions"]) & set(payload["game_versions"]))]
    require(len(matches) <= 1, f"{entry['filename']}: several Modrinth versions already cover this.")
    if matches:
        verify(matches[0], entry)
    return bool(matches)


def publish(entries, api, upload, log=print):
    project = entries[0]["payload"]["project_id"]
    known = {tag["version"] for tag in api.request("/tag/game_version")}
    unknown = {game for entry in entries for game in entry["payload"]["game_versions"]} - known
    require(not unknown, f"Modrinth does not know Minecraft {sorted(unknown)}.")
    versions = api.request(f"/project/{project}/version")
    waiting = [entry for entry in entries if not existing(entry, versions)]
    log(f"{len(entries)} files checked, {len(entries) - len(waiting)} already on Modrinth, {len(waiting)} to upload.")
    for number, entry in enumerate(waiting, 1):
        if upload:
            created = api.create(entry["payload"], entry["filename"], entry["raw"])
            verify(api.request("/version/" + created["id"]), entry)
        log(f"{'uploaded' if upload else 'would upload'} {number}/{len(waiting)}: {entry['filename']}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("release", help="JSON from: gh release view --json tagName,body,isPrerelease,isDraft")
    parser.add_argument("folder", help="folder with the release's jars")
    parser.add_argument("--upload", action="store_true", help="without this, only check")
    args = parser.parse_args()
    release = json.loads(Path(args.release).read_text(encoding="utf-8"))
    require(not release["isDraft"], "The GitHub release is still a draft.")
    changelog = release["body"].replace("\r\n", "\n").strip()
    require(changelog, "The GitHub release has no changelog.")
    token = os.environ.get("MODRINTH_TOKEN", "").strip()
    require(token or not args.upload, "The MODRINTH_TOKEN secret is missing.")
    config = json.loads(Path(__file__).with_name("files.json").read_text(encoding="utf-8"))
    entries = plan(config, release["tagName"], changelog, "beta" if release["isPrerelease"] else "release", args.folder)
    api = Modrinth(token)
    if token and not args.upload:
        api.check_token(entries[0]["payload"])
        print("The Modrinth token is accepted for uploads.")
    publish(entries, api, args.upload)


if __name__ == "__main__":
    try:
        main()
    except PublishError as problem:
        raise SystemExit(f"Stopped: {problem}")
