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

需要的环境变量：
  GITHUB_TOKEN   GitHub 访问令牌（需要对本仓库 Contents 的读写权限），
                 脚本优先用它直接调用 GitHub API 推送 mirror 分支。
                 没设 GITHUB_TOKEN 时改用本机已登录的 gh CLI；
                 两者都没有时脚本会中文提示并退出。
                 --dry-run 和 --purge-only 不需要任何凭据。

Usage (from the repo root, after building the signed APK):
  GITHUB_TOKEN=<token> python3 scripts/publish-update.py \
      --apk path/to/DustSpeak-<version>.apk \
      --version-name <version> --version-code <code> \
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
import shutil
import subprocess
import sys
import urllib.error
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
def gh(method, path, body=None, ok_fail=False):
    """Call the GitHub API.

    Preferred: GITHUB_TOKEN env var, direct HTTPS call.
    Fallback: the gh CLI if installed and logged in.
    Neither available: clear Chinese message and exit.
    """
    token = os.environ.get("GITHUB_TOKEN", "").strip()
    if token:
        data = json.dumps(body).encode() if body is not None else None
        req = urllib.request.Request(
            f"https://api.github.com{path}", data=data, method=method,
            headers={
                "Authorization": f"Bearer {token}",
                "Accept": "application/vnd.github+json",
                "X-GitHub-Api-Version": "2022-11-28",
                "Content-Type": "application/json",
                "User-Agent": "DustSpeak-publish",
            },
        )
        try:
            with urllib.request.urlopen(req, timeout=300) as resp:
                text = resp.read().decode("utf-8", "ignore")
            return json.loads(text) if text.strip() else {}
        except urllib.error.HTTPError as e:
            detail = e.read().decode("utf-8", "ignore")[:800]
            if ok_fail:
                return None
            print(f"失败 {method} {path} HTTP {e.code}\n{detail}",
                  file=sys.stderr)
            sys.exit(1)
        except urllib.error.URLError as e:
            if ok_fail:
                return None
            print(f"失败 {method} {path} 网络错误：{e}", file=sys.stderr)
            sys.exit(1)
    gh_cli = shutil.which("gh")
    if gh_cli:
        cmd = [gh_cli, "api", "--method", method, path.lstrip("/")]
        inp = None
        if body is not None:
            cmd += ["--input", "-"]
            inp = json.dumps(body)
        r = subprocess.run(cmd, input=inp, capture_output=True,
                           text=True, timeout=300)
        if r.returncode != 0:
            if ok_fail:
                return None
            print(f"失败 {method} {path} rc={r.returncode}\n"
                  f"{r.stdout[:800]}\n{r.stderr[:800]}", file=sys.stderr)
            sys.exit(1)
        return json.loads(r.stdout) if r.stdout.strip() else {}
    print("缺少 GitHub 凭据：请先设置环境变量 GITHUB_TOKEN"
          "（需要对本仓库 Contents 的读写权限），"
          "或安装并登录 gh CLI 后再运行。", file=sys.stderr)
    sys.exit(1)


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
