"""Fetch pinned Android libraries and model files before opening the project."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil
import sys
import tarfile
import tempfile
import urllib.request


HERE = Path(__file__).resolve().parent
OUT = HERE.parent / ".echo-deps"
LOCK = json.loads((HERE / "dependencies.json").read_text(encoding="utf-8"))


def digest(file):
    h = hashlib.sha256()
    with file.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(block)
    return h.hexdigest()


def path(item):
    name = OUT / item["file"]
    if name.is_symlink() or OUT.resolve() not in name.resolve().parents:
        raise ValueError("Unexpected dependency path: " + str(name))
    return name


def valid(item):
    name = path(item)
    return name.is_file() and digest(name) == item["sha256"]


def install(src, item):
    dest = path(item)
    dest.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=OUT) as tmp:
        copied = Path(tmp) / "resource"
        with copied.open("wb") as output:
            shutil.copyfileobj(src, output)
        if digest(copied) != item["sha256"]:
            raise ValueError("SHA-256 mismatch: " + item["file"])
        copied.replace(dest)


def fetch(item):
    if valid(item):
        return
    if not item["url"].startswith("https://"):
        raise ValueError("Expected an HTTPS source")
    print("Downloading", item["file"], flush=True)
    request = urllib.request.Request(item["url"], headers={"User-Agent": "Echo-Android-build/1"})
    with urllib.request.urlopen(request, timeout=90) as response:
        if not response.geturl().startswith("https://"):
            raise ValueError("Unexpected redirect")
        install(response, item)


def prepare(entry):
    members = entry.get("members")
    if members and all(valid(m) for m in members):
        return
    fetch(entry)
    if not members:
        return
    # Only copy the four named streams, never paths or links from the archive.
    pending = {m["member"]: m for m in members}
    with tarfile.open(path(entry), "r|bz2") as archive:
        for info in archive:
            if info.name not in pending:
                continue
            if not info.isfile():
                raise ValueError("Expected a regular file: " + info.name)
            with archive.extractfile(info) as src:
                install(src, pending.pop(info.name))
            if not pending:
                break
    if pending:
        raise ValueError("Model archive incomplete")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Only check local build inputs, offline")
    opts = parser.parse_args()
    if OUT.is_symlink():
        raise ValueError("Expected a local .echo-deps directory")
    if not opts.check:
        OUT.mkdir(exist_ok=True)
        for entry in LOCK:
            prepare(entry)
    inputs = [m for e in LOCK for m in e.get("members", [e])]
    bad = [m["file"] for m in inputs if not valid(m)]
    if bad:
        raise ValueError("Missing or changed: " + ", ".join(bad))
    print(f"Verified {len(inputs)} Android dependencies.")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, tarfile.TarError) as error:
        sys.exit(f"Dependency preparation failed: {error}")
