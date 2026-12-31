"""Restore the embedded runtime from a local WebHub release without running it."""
import argparse
import hashlib
import os
from pathlib import Path
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
NAME = "windows_amd64.tar.gz"
SHA256 = "16e70884f2c690f5dd7daf035d080fbbe986a06b68f8e99cf77e065ef60e6035"
SIZE = 209965006


def restore(jar, target):
    target.parent.mkdir(exist_ok=True, parents=True)
    if target.exists():
        with target.open("rb") as current:
            if hashlib.file_digest(current, "sha256").hexdigest() != SHA256:
                raise SystemExit("Existing archive differs. Move it aside before restoring.")
        return
    with zipfile.ZipFile(jar) as source:
        entry = source.getinfo("webhub-natives/" + NAME)
        if entry.file_size != SIZE:
            raise SystemExit("Unexpected runtime size. Use the Beta 1 JAR.")
        with tempfile.TemporaryDirectory(dir=target.parent) as tmp:
            archive = Path(tmp) / NAME
            digest = hashlib.sha256()
            with source.open(entry) as src, archive.open("xb") as dst:
                while data := src.read(1024 * 1024):
                    digest.update(data)
                    dst.write(data)
            if digest.hexdigest() != SHA256:
                raise SystemExit("Runtime checksum mismatch.")
            os.link(archive, target)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    target = ROOT / "native" / NAME
    restore(parser.parse_args().jar, target)
    print("Verified", target)
