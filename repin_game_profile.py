#!/usr/bin/env python3
"""Re-pin the Pokémon GO profile in a SilphMod checkout.

SilphMod gates startup on two things that must agree:
  * the game's versionName  (NativeCheckRunner.java)
  * the SHA-256 of the installed split_config.arm64_v8a.apk (GAME_SHA)

Upstream bumped only the versionName, so the pinned hash still belongs to the
older game build and every start fails with "Game library profile mismatch".
This script reads the hash of the game actually installed on your device and
writes it into the source, so both checks describe the same build.

Usage, from the repository root:

    python3 repin_game_profile.py --adb                 # read hash from the phone
    python3 repin_game_profile.py --sha <64 hex chars>  # use a hash you computed
    python3 repin_game_profile.py --adb --dry-run       # show the diff only

Options:
    --version 0.437.0        game versionName the app should require
    --code 2026110702        optional versionCode for the README table
    --app-only               do not touch README.md
    --root PATH              repository root (default: directory of this script)

It edits files in place, keeps no backups, and prints a unified diff. Undo with
`git checkout -- app README.md` if you do not like the result.
"""

import argparse
import difflib
import hashlib
import os
import re
import shutil
import subprocess
import sys
import tempfile

RUNNER = os.path.join("app", "src", "main", "java", "dev", "silphmod", "nativecheck", "NativeCheckRunner.java")
SERVICE = os.path.join("app", "src", "main", "java", "dev", "silphmod", "nativecheck", "CheckService.java")
README = "README.md"
GAME = "com.nianticlabs.pokemongo"
SPLIT = "split_config.arm64_v8a.apk"


def die(message):
    print("error: " + message, file=sys.stderr)
    sys.exit(1)


def run(command):
    result = subprocess.run(command, capture_output=True, text=True)
    if result.returncode != 0:
        die("command failed: %s\n%s" % (" ".join(command), (result.stderr or result.stdout).strip()))
    return result.stdout


def hash_from_device():
    """Return the SHA-256 of the installed arm64 split, read through adb."""
    if not shutil.which("adb"):
        die("adb is not on PATH; use --sha instead")
    listing = run(["adb", "shell", "pm", "path", GAME])
    split = None
    for line in listing.replace("\r", "").splitlines():
        line = line.strip()
        if line.startswith("package:") and line.endswith("/" + SPLIT):
            split = line[len("package:"):]
    if not split:
        die("no %s found for %s; is the game installed and is the device authorised?" % (SPLIT, GAME))
    print("device split: " + split)
    with tempfile.TemporaryDirectory() as tmp:
        target = os.path.join(tmp, SPLIT)
        run(["adb", "pull", split, target])
        with open(target, "rb") as handle:
            return hashlib.sha256(handle.read()).hexdigest()


def read(path):
    with open(path, "r", encoding="utf-8") as handle:
        return handle.read()


def write(path, text):
    with open(path, "w", encoding="utf-8", newline="") as handle:
        handle.write(text)


def patch_runner(root, sha):
    path = os.path.join(root, RUNNER)
    text = read(path)
    updated, count = re.subn(r'(GAME_SHA\s*=\s*")[0-9a-f]{64}(")', r"\g<1>%s\g<2>" % sha, text)
    if count != 1:
        die("expected exactly one GAME_SHA literal in %s, found %d" % (RUNNER, count))
    return path, text, updated


def patch_service(root, version):
    path = os.path.join(root, SERVICE)
    text = read(path)
    updated, count = re.subn(r'(Pok\u00e9mon GO )[0-9.]+( \u00b7 ARM64)', r"\g<1>%s\g<2>" % version, text)
    if count != 1:
        print("note: label in CheckService.java not changed (%d matches)" % count)
        return path, text, text
    return path, text, updated


def patch_readme(root, version, code):
    path = os.path.join(root, README)
    text = read(path)
    updated = re.sub(r'\| Game \| Original Pok\u00e9mon GO \*\*[0-9.]+\*\*(, `versionCode \d+`)? \|',
                     lambda _: "| Game | Original Pok\u00e9mon GO **%s**%s |" % (
                         version, (", `versionCode %s`" % code) if code else ""),
                     text, count=1)
    updated = updated.replace("profile 0.435.2", "profile " + version)
    updated = updated.replace("Pok\u00e9mon GO **0.435.2** profile", "Pok\u00e9mon GO **%s** profile" % version)
    if updated == text:
        print("note: README.md had nothing to update")
    return path, text, updated


def main():
    parser = argparse.ArgumentParser(description="Re-pin the Pokémon GO profile in a SilphMod checkout.")
    parser.add_argument("--sha")
    parser.add_argument("--adb", action="store_true")
    parser.add_argument("--version", default="0.437.0")
    parser.add_argument("--code")
    parser.add_argument("--app-only", action="store_true")
    parser.add_argument("--root", default=os.path.dirname(os.path.abspath(__file__)))
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    root = os.path.abspath(args.root)
    if not os.path.isfile(os.path.join(root, RUNNER)):
        die("%s is not a SilphMod checkout" % root)

    if args.sha and args.adb:
        die("pass either --sha or --adb, not both")
    if args.sha:
        sha = args.sha.strip().lower()
        if not re.fullmatch(r"[0-9a-f]{64}", sha):
            die("--sha must be 64 hex characters")
    elif args.adb:
        sha = hash_from_device()
    else:
        die("pass --adb to read the hash from the device, or --sha <hash>")

    print("pinned hash: " + sha)

    edits = [patch_runner(root, sha), patch_service(root, args.version)]
    if not args.app_only:
        edits.append(patch_readme(root, args.version, args.code))

    for path, before, after in edits:
        if before == after:
            continue
        diff = difflib.unified_diff(before.splitlines(True), after.splitlines(True),
                                    fromfile="a/" + os.path.relpath(path, root),
                                    tofile="b/" + os.path.relpath(path, root), n=1)
        sys.stdout.writelines(diff)
        if not args.dry_run:
            write(path, after)

    if args.dry_run:
        print("\ndry run: nothing written")
        return

    print("\nnext: ./gradlew :app:assembleDebug, then install the APK and start a mode.")
    print("the versionName gate is now %s; if the game changes again, rerun this script." % args.version)


if __name__ == "__main__":
    main()
