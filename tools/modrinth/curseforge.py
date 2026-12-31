"""Upload the files of one GitHub release to CurseForge, using the same checks as publish.py.

CurseForge cannot list files that are still in review, so every upload is written to a
record. A re-run skips what the record holds and stops if an upload's result is unknown.
"""
import argparse
import json
import os
from pathlib import Path
import urllib.error
import urllib.request
import uuid

from publish import NoRedirect, PublishError, plan, require

API = "https://minecraft.curseforge.com/api"
# Bukkit and Addons repeat the Minecraft version names, but mods cannot use their ids.
OTHER_VERSION_TYPES = {1, 615}


class CurseForge:
    def __init__(self, token):
        self.token = token
        self.opener = urllib.request.build_opener(NoRedirect())

    def request(self, path, data=None, content_type=None):
        headers = {"User-Agent": "wSmoothie/wWaypoints release workflow", "X-Api-Token": self.token}
        if content_type:
            headers["Content-Type"] = content_type
        try:
            with self.opener.open(urllib.request.Request(API + path, data, headers), timeout=180) as response:
                return json.load(response)
        except urllib.error.HTTPError as error:
            problem = PublishError(f"CurseForge answered HTTP {error.code}: {error.read(500).decode('utf-8', 'replace')}")
            # A 4xx answer means the file was refused, anything else leaves the result open.
            problem.refused = 400 <= error.code < 500
            raise problem from None
        except (OSError, ValueError) as error:
            raise PublishError(f"No usable answer from CurseForge ({type(error).__name__}).") from None

    def create(self, project, metadata, filename, raw):
        boundary = uuid.uuid4().hex
        body = b"".join([
            f'--{boundary}\r\nContent-Disposition: form-data; name="metadata"\r\n\r\n'.encode(),
            json.dumps(metadata).encode(),
            f'\r\n--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{filename}"\r\n'
            "Content-Type: application/java-archive\r\n\r\n".encode(),
            raw, f"\r\n--{boundary}--\r\n".encode()])
        return self.request(f"/projects/{project}/upload-file", body, "multipart/form-data; boundary=" + boundary)["id"]


def metadata(entry, config, versions):
    payload = entry["payload"]
    ids = []
    for name in payload["game_versions"] + [config["loaders"][l] for l in payload["loaders"]] + config["environments"]:
        found = [v["id"] for v in versions if v["name"] == name and v["gameVersionTypeID"] not in OTHER_VERSION_TYPES]
        require(len(found) == 1, f"CurseForge has {len(found)} versions named {name}, expected one.")
        ids += found
    relations = [{"slug": config["relations"][d["project_id"]], "type": d["dependency_type"] + "Dependency"}
                 for d in payload["dependencies"]]
    return {"changelog": payload["changelog"], "changelogType": "markdown", "displayName": entry["filename"][:-4],
            "gameVersions": ids, "releaseType": payload["version_type"],
            **({"relations": {"projects": relations}} if relations else {})}


def publish(entries, config, api, record_path, upload, log=print):
    versions = api.request("/game/versions")
    supported = [e for e in entries if set(e["payload"]["loaders"]) <= set(config["loaders"])]
    for entry in entries:
        if entry not in supported:
            log(f"left out, CurseForge has no such loader: {entry['filename']}")
    # CurseForge offers the newest upload first, so the newest Fabric file goes last.
    order = [(e, metadata(e, config, versions)) for loader in ("forge", "neoforge", "fabric")
             for e in supported if e["payload"]["loaders"][0] == loader]
    require(len(order) == len(supported), "A loader is missing from the upload order.")
    record = json.loads(record_path.read_text()) if record_path.exists() else {}
    unknown = [e["filename"] for e, _ in order if record.get(e["sha512"], {}).get("state") == "started"]
    require(not unknown, "Nothing was uploaded. An earlier upload got no answer; check on CurseForge whether it is there: "
            + ", ".join(unknown))
    waiting = [(e, m) for e, m in order if e["sha512"] not in record]
    log(f"{len(order)} files checked, {len(order) - len(waiting)} already uploaded, {len(waiting)} to upload.")

    def save(entry, **state):
        record[entry["sha512"]] = {"file": entry["filename"], **state}
        record_path.write_text(json.dumps(record, indent=1))

    for number, (entry, data) in enumerate(waiting, 1):
        if upload:
            save(entry, state="started")
            try:
                file_id = api.create(config["project"], data, entry["filename"], entry["raw"])
            except PublishError as error:
                if getattr(error, "refused", False):
                    del record[entry["sha512"]]
                    record_path.write_text(json.dumps(record, indent=1))
                raise PublishError(f"{entry['filename']}: {error}") from None
            save(entry, state="uploaded", id=file_id)
        log(f"{'uploaded' if upload else 'would upload'} {number}/{len(waiting)}: {entry['filename']}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("release", type=Path)
    parser.add_argument("folder")
    parser.add_argument("record", type=Path)
    parser.add_argument("--upload", action="store_true", help="without this, only check")
    args = parser.parse_args()
    release = json.loads(args.release.read_text(encoding="utf-8"))
    changelog = release["body"].replace("\r\n", "\n").strip()
    require(not release["isDraft"] and changelog, "The GitHub release is a draft or has no changelog.")
    token = os.environ.get("CURSEFORGE_TOKEN", "").strip()
    require(token, "The CURSEFORGE_TOKEN secret is missing.")
    config = json.loads(Path(__file__).with_name("files.json").read_text(encoding="utf-8"))
    entries = plan(config, release["tagName"], changelog, "beta" if release["isPrerelease"] else "release", args.folder)
    publish(entries, config["curseforge"], CurseForge(token), args.record, args.upload)


if __name__ == "__main__":
    try:
        main()
    except PublishError as problem:
        raise SystemExit(f"Stopped: {problem}")
