"""Prints the GitHub job matrix: `quick` compares 1.8.9 with the base, `all` covers every target in settings.gradle.kts."""
import json
from pathlib import Path
import re
import sys

settings = (Path(__file__).resolve().parents[2] / "settings.gradle.kts").read_text(encoding="utf-8")
targets = ["1.8.9-ornithe"]
for function in ("fabric", "quilt", "neoForge", "forge"):
    targets += [f"{version}-{function.lower()}" for version in re.findall(rf'^\s+{function}\("([\d.]+)"\)', settings, re.M)]
# Quilt has no loader new enough for these yet, so the game cannot start.
targets = [t for t in targets if t not in ("26.4-quilt", "26.4.1-quilt")]
if sys.argv[1] == "quick":
    targets = ["1.8.9-ornithe", "1.21.11-fabric"]
elif sys.argv[1] != "all":
    targets = sys.argv[1].split(",")
print(json.dumps([{"target": t, "java": "25" if t.startswith("26.") else "21"} for t in targets]))
