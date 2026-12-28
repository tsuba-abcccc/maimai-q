#!/usr/bin/env python3
"""Build the public project site from a release commit. Never touch a venue's queue site."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import tarfile
import tempfile

ROOT = Path(__file__).resolve().parents[1]
ORIGIN = "https://maimaiq.abcccc.top"
DIRECTORY = "/var/www/maimaiq-site"


def output(*cmd):
    return subprocess.check_output(cmd, cwd=ROOT, text=True).strip()


def check_downloads(version, entry, assets, html):
    tag = "v" + version
    if entry["version"] != version or entry["tag"] != tag:
        raise ValueError("请先在 project-site/content/releases.json 顶部填写当前版本")
    downloads = [name for _, name in entry["downloads"]]
    for kind in ("local", "player", "terminal", "management"):
        if not any(re.fullmatch(r"maimai-Q-" + re.escape(version) + r"-\d+-" + kind + r"\.apk", f) for f in downloads):
            raise ValueError("发布页缺少当前版本的安装包 " + kind)
    if f"maimai-q-{version}.tar.gz" not in downloads:
        raise ValueError("发布页缺少当前版本的机厅发布包")
    for name in downloads:
        href = f'https://github.com/tsuba-abcccc/maimai-q/releases/download/{tag}/{name}'
        if name not in assets or f'href="{href}"' not in html:
            raise ValueError("发布页下载链接与附件不符 " + name)


def build(work, ref):
    paths = ["project-site", "docs/branding", "public-site/public", "public-site/src/queue/OperationIcon.vue"]
    subprocess.run(["git", "archive", "--format=tar", "-o", work / "source.tar", ref, *paths], cwd=ROOT, check=True)
    subprocess.run(["tar", "-xf", work / "source.tar"], cwd=work, check=True)
    site = work / "project-site"
    subprocess.run(["node", "build.mjs"], cwd=site, env=dict(os.environ, TZ="Asia/Shanghai"), check=True)
    entry = json.loads((site / "content/releases.json").read_text())[0]
    return site / "dist", entry


def target():
    value = os.getenv("MAIMAI_Q_PROJECT_SITE_TARGET") or subprocess.run(
        ["git", "config", "--get", "maimaiq.projectSiteTarget"], cwd=ROOT, text=True, stdout=subprocess.PIPE
    ).stdout.strip()
    if not value or value.startswith("-") or not re.fullmatch(r"[\w.@-]+", value):
        raise ValueError("请先配置项目网站的 SSH 地址，见 docs/deploy.md")
    return value


def sync(dist, host, version):
    ssh = ["ssh", "-o", "BatchMode=yes", "-o", "ConnectTimeout=10", host]
    archive = dist.parent / "public.tar.gz"
    with tarfile.open(archive, "w:gz") as bundle:
        for path in sorted(dist.rglob("*")):
            if path.is_symlink():
                raise ValueError("网站产物中不应包含符号链接")
            if path.is_file():
                bundle.add(path, arcname=path.relative_to(dist))
    digest = hashlib.sha256(archive.read_bytes()).hexdigest()
    # Prepare and verify the new tree before touching dist. Both renames stay on one volume.
    remote = f"""
set -eu
cd {DIRECTORY}
test -s dist/index.html
work=$(mktemp -d .publish.XXXXXXXX)
trap 'rm -rf "$work"' EXIT
cat > "$work/site.tar.gz"
echo "{digest}  $work/site.tar.gz" | sha256sum -c - >/dev/null
mkdir "$work/dist"
tar --no-same-owner -xzf "$work/site.tar.gz" -C "$work/dist"
test -s "$work/dist/index.html"
test -s "$work/dist/versions/index.html"
chmod -R a+rX "$work/dist"
if diff -qr dist "$work/dist" >/dev/null; then echo unchanged; exit 0; fi
backup="dist-before-{version}-$(date +%Y%m%d%H%M%S)"
test ! -e "$backup"
mv dist "$backup"
if ! mv "$work/dist" dist; then mv "$backup" dist; exit 1; fi
echo "$backup"
"""
    with archive.open("rb") as data:
        backup = subprocess.check_output(ssh + [remote], stdin=data, text=True).strip()
    print("原站备份", backup, flush=True)
    for page in ("", "versions/"):
        expected = (dist / page / "index.html").read_bytes()
        actual = subprocess.check_output(["curl", "-fsSL", "--max-time", "25", "--retry", "2",
                                          ORIGIN + "/" + page + "?release=" + version])
        if actual != expected:
            raise RuntimeError("公网页面和本地构建不同，请核对缓存及上方备份 " + page)
    print("已核对项目网站首页和版本页", ORIGIN + "/versions/")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("action", choices=["check", "sync"])
    parser.add_argument("version")
    args = parser.parse_args()
    version = args.version
    if not re.fullmatch(r"\d+\.\d+\.\d+", version):
        parser.error("版本号要写成 X.Y.Z")
    host = target()
    publish = args.action == "sync"
    tag = "v" + version
    ref = "refs/tags/" + tag if publish else "HEAD"
    with tempfile.TemporaryDirectory() as temp:
        dist, entry = build(Path(temp), ref)
        if publish:
            # Never overwrite the site by replaying an older release.
            current = json.loads(output("gh", "release", "view", "--repo", "tsuba-abcccc/maimai-q",
                                        "--json", "tagName,assets,isDraft,isPrerelease"))
            if current["tagName"] != tag or current["isDraft"] or current["isPrerelease"]:
                raise ValueError("仅同步 GitHub 最新正式版本")
            assets = {item["name"] for item in current["assets"] if item["state"] == "uploaded"}
        else:
            assets = {item.name for item in (ROOT / "output" / ("release-" + version)).iterdir() if item.is_file()}
        check_downloads(version, entry, assets, (dist / "versions/index.html").read_text())
        if publish:
            sync(dist, host, version)


if __name__ == "__main__":
    main()
