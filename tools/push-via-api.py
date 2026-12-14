#!/usr/bin/env python3
"""用 GitHub Git Data API 把本地 HEAD 推送到远端（本机无法直连 github.com 时的替代方案）。

    set GH_TOKEN=ghp_xxx   (或在 bash: export GH_TOKEN=...)
    python tools/push-via-api.py [owner/repo]

行为：
  1. 读取远端 refs/heads/main 当前 commit（没有则视为空仓库）
  2. 把本地 `git ls-files -s` 的全部文件做成新 tree
  3. 若远端树与本地一致则不做任何事
  4. 否则创建 commit，并把 main 指过去（快进，不 force，除非本地是重写）

限制：只同步文件内容，不保留本地多条提交历史（远端每次是一个新快照提交）。
"""

import base64
import json
import os
import subprocess
import sys
import urllib.error
import urllib.request

API = "https://api.github.com"
REPO = sys.argv[1] if len(sys.argv) > 1 else "litejokee/wallrotator"
TOKEN = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
if not TOKEN:
    sys.exit("缺少环境变量 GH_TOKEN")


def api(path, method="GET", payload=None, raw=False, base=None):
    url = (base or API) + path
    data = None
    headers = {
        "Authorization": "Bearer " + TOKEN,
        "Accept": "application/vnd.github+json",
        "X-GitHub-Api-Version": "2022-11-28",
        "User-Agent": "wallrotator-push-script",
    }
    if payload is not None:
        data = json.dumps(payload).encode()
        headers["Content-Type"] = "application/json"
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=120) as r:
            body = r.read()
            return body if raw else (json.loads(body) if body else None)
    except urllib.error.HTTPError as e:
        detail = e.read().decode(errors="replace")
        sys.exit(f"{method} {path} -> {e.code}\n{detail}")


def git(*args):
    return subprocess.run(["git", *args], check=True, capture_output=True).stdout


def collect_files():
    out = git("ls-files", "-s", "-z").decode()
    files = []
    for rec in out.split("\0"):
        if not rec:
            continue
        meta, path = rec.split("\t", 1)
        mode = meta.split()[0]
        mode = "100755" if mode == "100755" else "100644"
        with open(path, "rb") as f:
            files.append((path, mode, f.read()))
    return files


def main():
    print(f"仓库：{REPO}")

    remote_sha = None
    try:
        ref = api(f"/repos/{REPO}/git/ref/heads/main")
        remote_sha = ref["object"]["sha"]
        print(f"远端 main：{remote_sha[:8]}")
    except SystemExit:
        print("远端 main：不存在（首次推送）")

    files = collect_files()
    print(f"本地文件：{len(files)} 个")

    entries = [
        {"path": p, "mode": m, "type": "blob",
         "content": base64.b64encode(b).decode()} for p, m, b in files
    ]
    tree = api(f"/repos/{REPO}/git/trees", "POST",
               {"tree": entries})
    print(f"新 tree：{tree['sha'][:8]}")

    if remote_sha:
        remote_commit = api(f"/repos/{REPO}/git/commits/{remote_sha}")
        if remote_commit["tree"]["sha"] == tree["sha"]:
            print("远端已是最新，无需提交")
            return

    msg = git("log", "-1", "--pretty=%B").decode().strip() or "sync"
    uid = api("/user")["id"]
    ident = {
        "name": "litejokee",
        "email": f"{uid}+litejokee@users.noreply.github.com",
        "date": git("log", "-1", "--pretty=%aI").decode().strip(),
    }
    parents = [remote_sha] if remote_sha else []
    commit = api(f"/repos/{REPO}/git/commits", "POST",
                 {"message": msg, "tree": tree["sha"],
                  "parents": parents, "author": ident, "committer": ident})
    print(f"新 commit：{commit['sha'][:8]}  {msg.splitlines()[0]}")

    if remote_sha:
        api(f"/repos/{REPO}/git/refs/heads/main", "PATCH",
            {"sha": commit["sha"]})
    else:
        api(f"/repos/{REPO}/git/refs", "POST",
            {"ref": "refs/heads/main", "sha": commit["sha"]})
    print("已更新 refs/heads/main")
    print(f"https://github.com/{REPO}")


if __name__ == "__main__":
    main()
