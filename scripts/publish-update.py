#!/usr/bin/env python3
"""Publish the DustSpeak in-app-update mirror + index.

What it does, in order:
  1. Hash the release APK and write update/index.json in this repo
     (version, notes, size, sha256, GitHub + mirror download URLs).
     The index rides to main with the normal push; the app reads
     it through jsDelivr and falls back to the GitHub API when the
     index cannot be read.
  2. Force the `mirror` branch to a single parentless commit that
     contains only dustspeak.apk, so jsDelivr can serve the APK
     from https://cdn.jsdelivr.net/gh/15482105zl-wq/DustSpeak@mirror/dustspeak.apk
     (reachable where GitHub itself is not). Every release
     replaces the branch wholesale; history never grows.
  3. Purge the jsDelivr cache for the mirror APK and the index.

Usage (from the repo root, after building the signed APK):
  python3 scripts/publish-update.py \
      --apk ~/workspace/dustspeak/builds/DustSpeak-1.0.15.apk \
      --version-name 1.0.15 --version-code 10015 \
      --notes "更新说明"

  --dry-run      only write update/index.json, touch nothing remote
  --skip-mirror  write the index and purge, do not push the mirror
  --skip-purge   do not purge jsDelivr
  --purge-only   only purge (e.g. again after main + Release are up)

Release order that keeps every address valid:
  publish-update.py -> push main -> create Release + upload APK
  -> publish-update.py --purge-only -> verify mirror download hash.
"""
import argparse
import base64
import hashlib
import json
import os
import subprocess
import sys
import urllib.request

REPO = "15482105zl-wq/DustSpeak"
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MIRROR_URL = (
    "https://cdn.jsdelivr.net/gh/15482105zl-wq/DustSpeak"
    "@mirror/dustspeak.apk"
)
PURGE_URLS = [
    "https://purge.jsdelivr.net/gh/15482105zl-wq/DustSpeak"
    "@mirror/dustspeak.apk",
    "https://purge.jsdelivr.net/gh/15482105zl-wq/DustSpeak"
    "@main/update/index.json",
]
GH = [
    "env", "PYTHONPATH=/opt/muse/skills/custom-connector-setup/bin",
    os.path.expanduser("~/workspace/skills/github/bin/gh-api"),
]


def gh(method, path, body=None, ok_fail=False):
    inp = json.dumps(body) if body is not None else None
    r = subprocess.run(
        GH + [method, path], input=inp,
        capture_output=True, text=True, timeout=300,
    )
    if r.returncode != 0:
        if ok_fail:
            return None
        print(f"FAIL {method} {path} rc={r.returncode}\n"
              f"{r.stdout[:800]}\n{r.stderr[:800]}", file=sys.stderr)
        sys.exit(1)
    return json.loads(r.stdout) if r.stdout.strip() else {}


def purge():
    for url in PURGE_URLS:
        try:
            req = urllib.request.Request(
                url, headers={"User-Agent": "DustSpeak-publish"})
            with urllib.request.urlopen(req, timeout=30) as resp:
                print("purge", url, resp.status,
                      resp.read()[:200].decode("utf-8", "ignore"))
        except Exception as e:  # cache also expires on its own
            print("purge failed (non-fatal)", url, e)


def push_mirror(apk_path, version_name):
    raw = open(apk_path, "rb").read()
    blob = gh("POST", f"/repos/{REPO}/git/blobs", {
        "content": base64.b64encode(raw).decode(),
        "encoding": "base64",
    })
    print("mirror blob", blob["sha"], len(raw), "bytes")
    # No base_tree, no parents: the branch is always exactly one
    # commit holding only dustspeak.apk.
    tree = gh("POST", f"/repos/{REPO}/git/trees", {
        "tree": [{
            "path": "dustspeak.apk", "mode": "100644",
            "type": "blob", "sha": blob["sha"],
        }],
    })
    commit = gh("POST", f"/repos/{REPO}/git/commits", {
        "message": f"DustSpeak {version_name} mirror apk",
        "tree": tree["sha"],
        "parents": [],
    })
    print("mirror commit", commit["sha"])
    ref = gh("PATCH", f"/repos/{REPO}/git/refs/heads/mirror",
             {"sha": commit["sha"], "force": True}, ok_fail=True)
    if not ref:
        ref = gh("POST", f"/repos/{REPO}/git/refs", {
            "ref": "refs/heads/mirror", "sha": commit["sha"],
        })
    print("mirror ref", ref["object"]["sha"])


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk")
    ap.add_argument("--version-name")
    ap.add_argument("--version-code", type=int)
    ap.add_argument("--notes", default="")
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--skip-mirror", action="store_true")
    ap.add_argument("--skip-purge", action="store_true")
    ap.add_argument("--purge-only", action="store_true")
    args = ap.parse_args()

    if args.purge_only:
        purge()
        return
    if not (args.apk and args.version_name and args.version_code):
        ap.error("--apk, --version-name and --version-code are required")

    apk_path = os.path.expanduser(args.apk)
    raw = open(apk_path, "rb").read()
    sha256 = hashlib.sha256(raw).hexdigest()
    index = {
        "versionName": args.version_name,
        "versionCode": args.version_code,
        "notes": args.notes,
        "downloadUrl": (
            f"https://github.com/{REPO}/releases/download/"
            f"v{args.version_name}/DustSpeak-{args.version_name}.apk"
        ),
        "mirrorDownloadUrl": MIRROR_URL,
        "fileSize": len(raw),
        "sha256": sha256,
    }
    index_path = os.path.join(ROOT, "update", "index.json")
    os.makedirs(os.path.dirname(index_path), exist_ok=True)
    with open(index_path, "w", encoding="utf-8") as f:
        json.dump(index, f, ensure_ascii=False, indent=2)
        f.write("\n")
    print("wrote", index_path)
    print(json.dumps(index, ensure_ascii=False, indent=2))

    if args.dry_run:
        print("dry run: nothing pushed, nothing purged")
        return
    if not args.skip_mirror:
        push_mirror(apk_path, args.version_name)
    if not args.skip_purge:
        purge()


if __name__ == "__main__":
    main()
