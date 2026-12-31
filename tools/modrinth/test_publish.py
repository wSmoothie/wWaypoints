import io
import json
from pathlib import Path
import tempfile
import unittest
import zipfile

import publish

CONFIG = {"project": "p", "mod_id": "mod", "title": "Mod", "environment": "client_only", "groups": [
    {"name": "Fabric", "loaders": ["fabric"], "dependencies": {"api": "required"}, "files": {"1.20-1.20.1": ["1.20", "1.20.1"]}},
    {"name": "NeoForge", "loaders": ["neoforge"], "dependencies": {}, "files": {"1.20.1": ["1.20.1"]}}]}


def jar(files):
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w") as archive:
        for name, text in files.items():
            archive.writestr(name, text)
    return buffer.getvalue()


def fabric(version="1.0"):
    return jar({"fabric.mod.json": json.dumps({"id": "mod", "version": version})})


NEOFORGE = jar({"META-INF/mods.toml": '[[mods]]\nmodId="mod"\nversion="${file.jarVersion}"\n',
                "META-INF/MANIFEST.MF": "Implementation-Version: 1.0\r\nmod-Loader: neoforge\r\n"})


class FakeModrinth:
    def __init__(self, fail_at=None):
        self.versions, self.fail_at = [], fail_at

    def request(self, path):
        if path == "/tag/game_version":
            return [{"version": "1.20"}, {"version": "1.20.1"}]
        if path.startswith("/version/"):
            return next(v for v in self.versions if v["id"] == path.rsplit("/", 1)[1])
        return list(self.versions)

    def create(self, payload, filename, raw):
        if len(self.versions) == self.fail_at:
            raise publish.PublishError("connection lost")
        self.versions.append({**payload, "id": str(len(self.versions)), "files": [
            {"filename": filename, "hashes": {"sha512": publish.hashlib.sha512(raw).hexdigest()}}]})
        return self.versions[-1]


class PublishTest(unittest.TestCase):
    def plan(self, files, changelog="Fixed things."):
        with tempfile.TemporaryDirectory() as folder:
            for name, raw in files.items():
                Path(folder, name).write_bytes(raw)
            return publish.plan(CONFIG, "1.0", changelog, "release", folder)

    def entries(self, **options):
        return self.plan({"Mod.1.0.Fabric.1.20-1.20.1.jar": fabric(), "Mod.1.0.NeoForge.1.20.1.jar": NEOFORGE}, **options)

    def publish(self, entries, api, upload=True):
        publish.publish(entries, api, upload, log=lambda line: None)

    def test_uploads_everything_once(self):
        api = FakeModrinth()
        self.publish(self.entries(), api)
        self.publish(self.entries(), api)
        self.assertEqual(["Mod 1.0 Fabric 1.20-1.20.1.jar", "Mod 1.0 NeoForge 1.20.1.jar"],
                         [v["files"][0]["filename"] for v in api.versions])

    def test_continues_after_a_failed_upload(self):
        api = FakeModrinth(fail_at=1)
        with self.assertRaises(publish.PublishError):
            self.publish(self.entries(), api)
        api.fail_at = None
        self.publish(self.entries(), api)
        self.assertEqual(2, len(api.versions))

    def test_a_check_uploads_nothing(self):
        api = FakeModrinth()
        self.publish(self.entries(), api, upload=False)
        self.assertEqual([], api.versions)

    def test_refuses_a_different_file_for_a_published_version(self):
        api = FakeModrinth()
        self.publish(self.entries(), api)
        api.versions[0]["files"][0]["hashes"]["sha512"] = "other"
        with self.assertRaisesRegex(publish.PublishError, "file on Modrinth is different"):
            self.publish(self.entries(), api)

    def test_refuses_a_changed_changelog(self):
        api = FakeModrinth()
        self.publish(self.entries(), api)
        with self.assertRaisesRegex(publish.PublishError, "changelog"):
            self.publish(self.entries(changelog="Something else."), api)

    def test_reports_missing_unlisted_and_wrong_files_together(self):
        with self.assertRaises(publish.PublishError) as caught:
            self.plan({"Mod.1.0.Fabric.1.20-1.20.1.jar": fabric("0.9"), "Other.jar": fabric()})
        for part in ("says version ['0.9']", "missing from the release: Mod 1.0 NeoForge", "not listed in files.json: Other.jar"):
            self.assertIn(part, str(caught.exception))

    def test_refuses_a_jar_for_another_loader(self):
        with self.assertRaisesRegex(publish.PublishError, r"is for \['neoforge'\], expected \['fabric'\]"):
            self.plan({"Mod.1.0.Fabric.1.20-1.20.1.jar": NEOFORGE, "Mod.1.0.NeoForge.1.20.1.jar": NEOFORGE})


if __name__ == "__main__":
    unittest.main()
