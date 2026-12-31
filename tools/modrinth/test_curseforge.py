from pathlib import Path
import tempfile
import unittest

import curseforge
from publish import PublishError

CONFIG = {"project": 1, "environments": ["Client"], "loaders": {"fabric": "Fabric", "forge": "Forge"},
          "relations": {"api": "fabric-api"}}
VERSIONS = [{"id": 10, "name": "1.20", "gameVersionTypeID": 75125}, {"id": 11, "name": "1.20", "gameVersionTypeID": 615},
            {"id": 12, "name": "1.20", "gameVersionTypeID": 1}, {"id": 20, "name": "Fabric", "gameVersionTypeID": 68441},
            {"id": 21, "name": "Forge", "gameVersionTypeID": 68441}, {"id": 30, "name": "Client", "gameVersionTypeID": 75208}]


def entry(loader, dependencies=()):
    return {"filename": f"Mod {loader}.jar", "raw": b"", "sha512": loader, "payload": {
        "game_versions": ["1.20"], "loaders": [loader], "changelog": "Fixed things.", "version_type": "release",
        "dependencies": [{"project_id": p, "dependency_type": "required"} for p in dependencies]}}


class FakeCurseForge:
    def __init__(self):
        self.uploads, self.error = [], None

    def request(self, path):
        return VERSIONS

    def create(self, project, metadata, filename, raw):
        if self.error and self.uploads:
            raise self.error
        self.uploads.append((filename, metadata))
        return len(self.uploads)


class CurseForgeTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.record = Path(folder.name, "record.json")
        self.api = FakeCurseForge()
        self.entries = [entry("fabric", ["api"]), entry("ornithe"), entry("forge")]

    def publish(self, upload=True):
        curseforge.publish(self.entries, CONFIG, self.api, self.record, upload, log=lambda line: None)

    def test_uploads_supported_files_once_with_fabric_last(self):
        self.publish()
        self.publish()
        self.assertEqual(["Mod forge.jar", "Mod fabric.jar"], [name for name, _ in self.api.uploads])
        data = self.api.uploads[1][1]
        self.assertEqual([10, 20, 30], data["gameVersions"])
        self.assertEqual({"projects": [{"slug": "fabric-api", "type": "requiredDependency"}]}, data["relations"])

    def test_a_check_uploads_and_records_nothing(self):
        self.publish(upload=False)
        self.assertEqual([], self.api.uploads)
        self.assertFalse(self.record.exists())

    def test_continues_after_a_refused_file(self):
        self.api.error = PublishError("refused")
        self.api.error.refused = True
        with self.assertRaises(PublishError):
            self.publish()
        self.api.error = None
        self.publish()
        self.assertEqual(2, len(self.api.uploads))

    def test_stops_when_an_upload_got_no_answer(self):
        self.api.error = PublishError("timeout")
        with self.assertRaises(PublishError):
            self.publish()
        self.api.error = None
        with self.assertRaisesRegex(PublishError, "check on CurseForge.*Mod fabric.jar"):
            self.publish()
        self.assertEqual(1, len(self.api.uploads))


if __name__ == "__main__":
    unittest.main()
