"""Compares version comparison results and writes a report.

python tools/version-parity/compare.py <results folder> [--base 1.21.11-fabric] [--out report]

Exits with 1 when a version differs from the base in a way expected.json does not allow.
Pictures are for review, because Minecraft's own font, items and lighting differ between versions; only a blurred window
counts as a difference, and only when Pillow is installed.
"""
import argparse
from concurrent.futures import ProcessPoolExecutor
import functools
import html
import json
from pathlib import Path
import re
import shutil
import sys

HERE = Path(__file__).resolve().parent
# Stored values that are new on every run.
VOLATILE = re.compile(r"(createdAt|updatedAt|modifiedAt|savedAt|timestamp|lastUsed)", re.I)
ID = re.compile(r"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")


def load(path):
    return json.loads(path.read_text(encoding="utf-8")) if path.exists() else None


def stable(value, ids=None):
    """Replaces random IDs by the order they appear in and drops times."""
    ids = {} if ids is None else ids
    if isinstance(value, dict):
        return {stable(k, ids): stable(v, ids) for k, v in value.items() if not VOLATILE.search(k)}
    if isinstance(value, list):
        return [stable(v, ids) for v in value]
    if isinstance(value, str):
        return ID.sub(lambda m: ids.setdefault(m.group(), f"id-{len(ids) + 1}"), value)
    return value


def differences(base, other, path=""):
    if isinstance(base, dict) and isinstance(other, dict):
        for key in list(base) + [k for k in other if k not in base]:
            yield from differences(base.get(key, "(missing)"), other.get(key, "(missing)"), f"{path}.{key}".lstrip("."))
    elif isinstance(base, list) and isinstance(other, list):
        for i in range(max(len(base), len(other))):
            yield from differences(base[i] if i < len(base) else "(missing)", other[i] if i < len(other) else "(missing)", f"{path}[{i}]")
    elif base != other:
        yield path, base, other


def named(items):
    """Lists with names compare by name, so one missing entry is one difference."""
    result = {}
    for item in items:
        key = item if isinstance(item, str) else item.get("name", "")
        result[key] = item
    return result


def widgets(screen):
    """Widgets by type and text, numbered when several look the same."""
    result, seen = {}, {}
    for widget in screen.get("widgets", []):
        if not widget.get("visible", True):
            continue
        key = f"{widget['type']} \"{widget.get('text', '')}\""
        seen[key] = seen.get(key, 0) + 1
        result[key if seen[key] == 1 else f"{key} #{seen[key]}"] = widget
    return result


@functools.lru_cache(maxsize=None)
def sharpness(path):
    """How much fine detail a picture has, or None without Pillow. A blurred window has far less than a readable one."""
    try:
        from PIL import Image, ImageFilter, ImageStat
    except ImportError:
        return None
    with Image.open(path) as picture:
        width, height = picture.size
        # The middle holds the window; the world and the hotbar around it differ between versions.
        middle = picture.crop((width // 4, height // 5, width * 3 // 4, height * 4 // 5)).convert("L")
        return ImageStat.Stat(middle.filter(ImageFilter.FIND_EDGES)).mean[0]


def backdrop(path, world):
    """How bright the world beside a window is, next to the same world with no window open. None without Pillow."""
    try:
        from PIL import Image, ImageStat
    except ImportError:
        return None

    def brightness(file):
        with Image.open(file) as picture:
            width, height = picture.size
            return ImageStat.Stat(picture.crop((width // 100, height // 4, width // 10, height * 3 // 4)).convert("L")).mean[0]
    return brightness(path) / max(1.0, brightness(world))


def compare(base_folder, folder):
    found = []
    base, other = load(base_folder / "inventory.json"), load(folder / "inventory.json")
    if not base or not other:
        return [("inventory", "", "recorded" if base else "missing", "recorded" if other else "missing")]
    for part in ("defaults", "keybinds", "commands", "textWidths", "letterInk", "keyNames"):
        a, b = base.get(part, {}), other.get(part, {})
        if part in ("keybinds", "commands"):
            a, b = named(a), named(b)
        found += [(part, path, x, y) for path, x, y in differences(a, b)]
    a = {s["name"]: s for s in load(base_folder / "steps.json") or []}
    b = {s["name"]: s for s in load(folder / "steps.json") or []}
    for name in list(a) + [n for n in b if n not in a]:
        if name not in a or name not in b:
            found.append((name, "step", "done" if name in a else "missing", "done" if name in b else "missing"))
            continue
        x, y = a[name], b[name]
        for key in ("result", "error"):
            if x.get(key) != y.get(key):
                found.append((name, key, x.get(key), y.get(key)))
        sx, sy = dict(x["screen"]), dict(y["screen"])
        wx, wy = widgets(sx), widgets(sy)
        sx.pop("widgets", None), sy.pop("widgets", None)
        found += [(name, "screen." + p, m, n) for p, m, n in differences(sx, sy)]
        found += [(name, p, m, n) for p, m, n in differences(wx, wy)]
        if sx.get("class") != "none":
            p, q = (sharpness(f / "screenshots" / s["picture"]) for f, s in ((base_folder, x), (folder, y)))
            if p and q and q < p * 0.6:
                found.append((name, "picture", "sharp", f"blurred, {q / p:.0%} of the detail"))
            if "world" in a and "world" in b:
                p, q = (backdrop(f / "screenshots" / s["picture"], f / "screenshots" / world["picture"])
                        for f, s, world in ((base_folder, x, a["world"]), (folder, y, b["world"])))
                if p is not None and q is not None and abs(p - q) > 0.08:
                    found.append((name, "backdrop", f"{p:.0%} as bright as the world", f"{q:.0%}"))
        found += [(name, "saved." + p, m, n) for p, m, n in differences(stable(x.get("saved")), stable(y.get("saved")))]
    return found


def rule_for(rules, target, item):
    where, path, _, _ = item
    for rule in rules:
        if re.fullmatch(rule["target"], target) and re.fullmatch(rule["where"], where) and re.fullmatch(rule["what"], path):
            return rule
    return None


def short(value):
    value = value if isinstance(value, str) else json.dumps(value, ensure_ascii=False)
    return value if len(value) <= 220 else value[:217] + "..."


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("results", type=Path)
    parser.add_argument("--base", default="1.21.11-fabric")
    parser.add_argument("--out", type=Path)
    args = parser.parse_args()
    out = args.out or args.results / "report"
    shutil.rmtree(out, ignore_errors=True)
    out.mkdir(parents=True)
    rules = load(HERE / "expected.json") or []
    base = args.results / args.base
    if (base / "outcome.txt").read_text() != "complete":
        raise SystemExit(f"{args.base} did not finish, so there is nothing to compare with.")
    failed, summary = False, []
    folders = sorted(p for p in args.results.iterdir() if (p / "build.log").exists() and p.name != args.base)
    with ProcessPoolExecutor(max_workers=6) as pool:
        compared = list(pool.map(functools.partial(compare, base), folders))
    for folder, found in zip(folders, compared):
        outcome = (folder / "outcome.txt").read_text() if (folder / "outcome.txt").exists() else "did not finish"
        unexpected = [f for f in found if not rule_for(rules, folder.name, f)]
        bad = bool(unexpected) or outcome != "complete"
        failed |= bad
        summary.append((folder.name, outcome.splitlines()[0], len(unexpected), len(found) - len(unexpected)))
        (out / f"{folder.name}.json").write_text(json.dumps(
            [dict(zip(("where", "what", "base", "here"), f)) for f in unexpected], indent=1, ensure_ascii=False), encoding="utf-8")
        steps_a = {s["name"]: s for s in load(base / "steps.json") or []}
        rows = ["<!doctype html><meta charset=utf-8><title>", folder.name, "</title><style>body{font:14px sans-serif;margin:24px}",
                "img{width:48vw}td{padding:2px 8px;border-top:1px solid #ccc;vertical-align:top}</style><h1>",
                f"{folder.name} compared with {args.base}</h1><p>{len(unexpected)} different, {len(found) - len(unexpected)} expected</p>"]
        by_step = {}
        for item in unexpected:
            by_step.setdefault(item[0], []).append(item)

        def table(items):
            for _, what, a, b in items:
                rows.append(f"<tr><td>{html.escape(what)}<td>{html.escape(short(a))}<td>{html.escape(short(b))}")
        for part in ("inventory", "defaults", "keybinds", "commands", "textWidths", "letterInk", "keyNames"):
            if by_step.get(part):
                rows.append(f"<h2>{part}</h2><table>")
                table(by_step[part])
                rows.append("</table>")
        for step in load(folder / "steps.json") or []:
            rows.append(f"<h2 id={step['name']}>{html.escape(step['name'])}</h2><table>")
            table(by_step.get(step["name"], []))
            rows.append("</table>")
            if step["name"] in steps_a:
                for name, picture in ((args.base, steps_a[step["name"]]["picture"]), (folder.name, step["picture"])):
                    rows.append(f"<img loading=lazy src='../{name}/screenshots/{picture}'> ")
        (out / f"{folder.name}.html").write_text("".join(rows), encoding="utf-8")
    lines = [f"Compared with {args.base}", "", "| Version | Run | Different | Expected |", "| --- | --- | --- | --- |"]
    lines += [f"| {n} | {o} | {u} | {e} |" for n, o, u, e in summary]
    (out / "summary.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print("\n".join(lines))
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
