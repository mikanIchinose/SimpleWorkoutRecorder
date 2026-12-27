#!/usr/bin/env python3
"""依存の更新で変わった版と、そのリリースノートを集める。

  collect.py --base origin/main --head FETCH_HEAD   更新の材料を artifacts/dependency-review/ に書く
  collect.py --check                                 HEAD の依存がすべて登録済みで、URL と source を読めるか確かめる

head の内容は git からデータとして読むだけで、作業ツリーに展開も実行もしない。
読みに行くのは、この版の release-notes.json にある URL と GitHub のリポジトリ、AndroidX の CL を持つ git だけ。
"""
import argparse
import hashlib
import html.parser
import json
import os
import pathlib
import re
import subprocess
import sys
import unicodedata
import urllib.error
import urllib.parse
import urllib.request

sys.dont_write_bytecode = True
import changelists
import github
from clone import NoRange

SKILL = pathlib.Path(__file__).resolve().parent.parent
OUT = "artifacts/dependency-review"
MAX_DOWNLOAD = 8_000_000
MAX_NOTE = 2_000_000
MAX_PATCH = 200_000

MAVEN = re.compile(r"^\s*-\s+([\w.-]+:[\w.-]+):([\w.+-]+):?\s*$", re.M | re.A)
PROJECT = {
    "kotlin": re.compile(r"^\s+kotlin:\s*\n\s+version:\s*[\"']?([\w.+-]+)", re.M | re.A),
    "lightbuild": re.compile(r"^lightbuild:\s*\n\s+version:\s*[\"']?([\w.+-]+)", re.M | re.A),
}
USES = re.compile(r"^\s*(?:-\s+)?uses:\s*[\"']?([\w-]+/[\w.-]+)(?:/[\w./-]+)?@([\w./-]+)[\"']?(?:[ \t]+#[ \t]*([\w.+-]+))?", re.M | re.A)
IMAGE = re.compile(r"\b([a-z0-9.-]+\.[a-z]+(?:/[\w.-]+)+):([\w.-]+)@sha256:([0-9a-f]{64})", re.A)
NPM = re.compile(r"\bnpm (?:install|i|exec)\b[^\n]*?\s((?:@[\w.-]+/)?[\w.-]+)@([\w.+-]+)", re.A)
WORKFLOW = {
    "java-jdk": re.compile(r"^\s*java-version:\s*[\"']?([\w.+-]+)", re.M | re.A),
    "node": re.compile(r"^\s*node-version:\s*[\"']?([\w.+-]+)", re.M | re.A),
    "android-cli": re.compile(r"^\s*ANDROID_CLI_VERSION:\s*[\"']?([\w.+-]+)", re.M | re.A),
}
LOCKED = re.compile(r"^  - ([\w.-]+:[\w.-]+):([\w.+-]+)\s*$", re.M | re.A)


def git(*args):
    return subprocess.run(["git", *args], check=True, capture_output=True).stdout.decode("utf-8", "replace")


def read_dependencies(ref):
    """ref にある依存を {id: {"versions": {(版, 固定値)}, "files": {パス}}} で返す。2 つめは resolved.deps の全依存。"""
    direct, locked = {}, {}

    def add(name, version, pin, path):
        entry = direct.setdefault(name, {"versions": set(), "files": set()})
        entry["versions"].add((version, pin))
        entry["files"].add(path)

    for path in git("ls-tree", "-r", "-z", "--name-only", ref).split("\0"):
        name = path.rsplit("/", 1)[-1]
        is_workflow = path.startswith(".github/") and name.endswith((".yml", ".yaml"))
        if name not in ("lightbuild.yaml", "project.lightbuild.yaml", "resolved.deps") and not is_workflow:
            continue
        text = git("show", f"{ref}:{path}")
        if name == "resolved.deps":
            # dependencies: より後ろには、選ばれなかった版も載っている
            for dep, version in LOCKED.findall(text.split("\ndependencies:", 1)[0]):
                locked.setdefault(dep, set()).add(version)
        elif name == "lightbuild.yaml":
            for dep, version in MAVEN.findall(text):
                add(dep, version, None, path)
        elif name == "project.lightbuild.yaml":
            for dep, pattern in PROJECT.items():
                for version in pattern.findall(text):
                    add(dep, version, None, path)
        else:
            for dep, ref_, label in USES.findall(text):
                pinned = re.fullmatch(r"[0-9a-f]{40}", ref_)
                add(dep, (label or "版の記載なし") if pinned else ref_, ref_ if pinned else None, path)
            for dep, version, digest in IMAGE.findall(text):
                add(dep, version, digest, path)
            for dep, version in NPM.findall(text):
                add(dep, version, None, path)
            for dep, pattern in WORKFLOW.items():
                for version in pattern.findall(text):
                    add(dep, version, None, path)
    return direct, locked


def show(versions):
    return ", ".join(sorted(f"{v} ({pin[:7]})" if pin else v for v, pin in versions)) or None


def check_pin(name, versions):
    """版の名前は PR が書いたコメントにすぎないので、固定した SHA がその tag を指すかを確かめる。"""
    pinned = [(v, pin) for v, pin in versions if pin]
    if not pinned:
        return None
    if any(len(pin) != 40 for _, pin in pinned):
        return "unchecked"
    for version, sha in pinned:
        try:
            refs = subprocess.run(
                ["git", "ls-remote", f"https://github.com/{name}", f"refs/tags/{version}", f"refs/tags/{version}^{{}}"],
                check=True, capture_output=True, timeout=30, env={**os.environ, "GIT_TERMINAL_PROMPT": "0"},
            ).stdout.decode()
        except (subprocess.SubprocessError, OSError):
            return "unchecked"
        if sha not in re.findall(r"^[0-9a-f]{40}", refs, re.M | re.A):
            return "mismatch"
    return "ok"


def numbers(version):
    found = re.search(r"\d+(?:\.\d+)*", version or "")
    return tuple(int(n) for n in found.group().split(".")) if found else None


def newest(versions):
    """リリースノートの範囲に使う版。SHA の数字を版と読み違えないよう、固定値は見ない。"""
    return max((n for n in (numbers(v) for v, _ in versions) if n), default=None)


def in_range(tag, low, high):
    version = numbers(tag)
    if not (version and low and high):
        return True
    low, high = min(low, high), max(low, high)
    pad = lambda v: v + (0,) * (6 - len(v))
    above = version[0] > low[0] if len(low) == 1 else pad(version) > pad(low)
    below = version[0] <= high[0] if len(high) == 1 else pad(version) <= pad(high)
    return above and below


class PageText(html.parser.HTMLParser):
    """HTML から見える本文だけを取り出す。コメントと script は捨てる。"""
    SKIP = {"script", "style", "nav", "header", "footer", "svg", "template", "noscript", "devsite-book-nav", "devsite-toc"}
    BLOCK = {"p", "div", "li", "tr", "br", "pre", "section", "ul", "ol", "table", "dt", "dd"}

    def __init__(self):
        super().__init__()
        self.skip, self.parts = 0, []

    def handle_starttag(self, tag, attrs):
        if tag in self.SKIP:
            self.skip += 1
        elif re.fullmatch(r"h[1-6]", tag):
            self.parts.append("\n\n" + "#" * int(tag[1]) + " ")
        elif tag in self.BLOCK:
            self.parts.append("\n")

    def handle_endtag(self, tag):
        if tag in self.SKIP:
            self.skip = max(0, self.skip - 1)
        elif tag in self.BLOCK or re.fullmatch(r"h[1-6]", tag):
            self.parts.append("\n")

    def handle_data(self, data):
        if not self.skip:
            self.parts.append(data)


def clean(text):
    text = re.sub(r"<!--.*?(?:-->|\Z)", "", text, flags=re.S)
    text = "".join(c for c in text if c in "\n\t" or unicodedata.category(c) not in ("Cc", "Cf"))
    return re.sub(r"\n[ \t]*(?:\n[ \t]*)+", "\n\n", text).strip()


def registry():
    entries = json.loads((SKILL / "release-notes.json").read_text(encoding="utf-8"))["entries"]
    return {dep: entry for entry in entries for dep in entry["dependencies"]}


class SameHosts(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        target = urllib.parse.urlsplit(newurl)
        if target.scheme != "https" or target.hostname not in ALLOWED_HOSTS:
            raise urllib.error.URLError(f"登録していないホストへの転送: {target.hostname}")
        return super().redirect_request(req, fp, code, msg, headers, newurl)


ALLOWED_HOSTS = {"api.github.com", "raw.githubusercontent.com"}
OPENER = urllib.request.build_opener(SameHosts)


def download(url):
    request = urllib.request.Request(url, headers={"User-Agent": "review-dependency-update", "Accept-Language": "en"})
    token = os.environ.get("GH_TOKEN")
    if token and urllib.parse.urlsplit(url).hostname == "api.github.com":
        request.add_unredirected_header("Authorization", f"Bearer {token}")
    with OPENER.open(request, timeout=30) as response:
        body = response.read(MAX_DOWNLOAD + 1)
        if len(body) > MAX_DOWNLOAD:
            raise ValueError("ページが大きすぎる")
        return body.decode("utf-8", "replace"), response.headers.get_content_type()


def fetch(url, low=None, high=None):
    """URL の本文、補足、元の HTML を返す。GitHub の releases は API、blob は raw から読む。"""
    releases = re.fullmatch(r"https://github\.com/([\w.-]+/[\w.-]+)/releases", url)
    if releases:
        body, _ = download(f"https://api.github.com/repos/{releases[1]}/releases?per_page=100")
        found = json.loads(body)
        chosen = [r for r in found if in_range(r["tag_name"], low, high)]
        text = "\n\n".join(f"# {r['tag_name']} ({r['published_at']})\n{r['html_url']}\n\n{r['body'] or ''}" for r in chosen)
        detail = f"新しい順に {len(found)} 件の release のうち、範囲内は {len(chosen)} 件"
        if len(found) == 100 and found[-1] in chosen:
            detail += "。これより古い release は取得していない"
        return clean(text), detail, None
    blob = re.fullmatch(r"https://github\.com/([\w.-]+/[\w.-]+)/blob/(.+)", url)
    body, kind = download(f"https://raw.githubusercontent.com/{blob[1]}/{blob[2]}" if blob else url)
    if kind != "text/html":
        return clean(body), "ページ全体", None
    page = PageText()
    page.feed(body)
    return clean("".join(page.parts)), "ページ全体", body


def expand(urls, low, high):
    """{major} を、更新で通る major ごとの URL に広げる。"""
    result = []
    for url in urls:
        if "{major}" not in url:
            result.append(url)
        elif high:
            first = low[0] + 1 if low and low[0] < high[0] else high[0]
            result += [url.replace("{major}", str(m)) for m in range(max(first, high[0] - 5), high[0] + 1)]
    return result


def read_code(work):
    """版の間のコードを集める。決められないのか、取得に失敗したのかを分ける。"""
    try:
        return work()
    except NoRange as error:
        return {"status": "none", "file": None, "detail": str(error)}
    except (OSError, ValueError, subprocess.SubprocessError) as error:
        print(getattr(error, "stderr", None) or error, file=sys.stderr)
        return {"status": "failed", "file": None, "detail": f"取得できない: {type(error).__name__}"}


def digest(value):
    return hashlib.sha256(json.dumps(value, sort_keys=True).encode()).hexdigest()


def collect(base, head, out):
    base = git("merge-base", base, head).strip()
    head = git("rev-parse", f"{head}^{{commit}}").strip()
    before, locked_before = read_dependencies(base)
    after, locked_after = read_dependencies(head)
    entries = registry()

    # BOM のない Compose のように、同じ版で同じページを読むものは 1 つにまとめる
    groups = {}
    for name in sorted(before.keys() | after.keys()):
        old = before.get(name, {"versions": set(), "files": set()})
        new = after.get(name, {"versions": set(), "files": set()})
        if old["versions"] == new["versions"]:
            continue
        removed, added = old["versions"] - new["versions"], new["versions"] - old["versions"]
        entry = entries.get(name, {"urls": []})
        key = (show(removed), show(added), tuple(entry["urls"]) or name)
        group = groups.setdefault(key, {
            "id": name, "members": [], "from": show(removed), "to": show(added),
            "registered": bool(entry["urls"]), "pin": check_pin(name, added), "definedIn": set(),
            "range": (newest(removed), newest(added)), "entry": entry,
            "versions": (sorted(removed, key=str), sorted(added, key=str)),
        })
        group["members"].append(name)
        group["definedIn"] |= old["files"] | new["files"]

    out.mkdir(parents=True, exist_ok=True)
    for stale in out.glob("*"):
        stale.unlink()
    updates, cache, pages, support = [], {}, {}, None
    for group in groups.values():
        low, high = group.pop("range")
        old, new = group.pop("versions")
        entry, group["code"] = group.pop("entry"), None
        group["definedIn"] = sorted(group["definedIn"])
        group["notes"], androidx = [], None
        for url in expand(entry["urls"], low, high):
            if (url, low, high) not in cache:
                note = {"url": url, "file": None, "detail": None}
                try:
                    text, note["detail"], page = fetch(url, low, high)
                    if not text:
                        raise ValueError(f"本文が空（{note['detail']}）")
                    if len(text) > MAX_NOTE:
                        text, note["detail"] = text[:MAX_NOTE], f"{note['detail']}。長いので途中まで"
                    pages[url] = page
                    note["file"] = f"notes-{len(cache) + 1}.md"
                    (out / note["file"]).write_text(text, encoding="utf-8")
                except (OSError, ValueError, KeyError, TypeError) as error:
                    note["detail"] = f"取得できない: {error}"[:200]
                cache[(url, low, high)] = note
            group["notes"].append(cache[(url, low, high)])
            if url.startswith(changelists.PAGE) and pages.get(url):
                androidx = pages[url]
        # 追加や削除だけのときは、比べる版がない
        if old and new and (androidx or "source" in entry):
            def work():
                nonlocal support
                if len(old) > 1 or len(new) > 1:
                    raise NoRange("場所によって版が違うので、比べる範囲を決められない")
                number = len(updates) + 1
                if "source" in entry:
                    return github.write(entry["source"], old[0], new[0], out, number, clean)
                support = support or changelists.Support()
                return changelists.write(support, androidx, old[0][0], new[0][0], out, number, clean)
            group["code"] = read_code(work)
        updates.append(group)

    transitive = [
        {"id": name, "from": ", ".join(sorted(locked_before.get(name, ()))) or None,
         "to": ", ".join(sorted(locked_after.get(name, ()))) or None}
        for name in sorted(locked_before.keys() | locked_after.keys())
        if locked_before.get(name) != locked_after.get(name) and name not in before and name not in after
    ]
    defined = {path for entry in [*before.values(), *after.values()] for path in entry["files"]}
    changed = [p for p in git("diff", "--name-only", "-z", "--no-renames", base, head).split("\0") if p]
    patch = git("diff", "--no-ext-diff", "--no-textconv", "--no-renames", base, head, "--", ".", ":(exclude,glob)**/resolved.deps")
    if len(patch) > MAX_PATCH:
        patch = patch[:MAX_PATCH] + "\n（長いので途中まで）\n"
    (out / "patch.diff").write_text(patch, encoding="utf-8")

    result = {
        "base": base, "head": head,
        "updates": updates, "transitive": transitive,
        "otherFiles": [p for p in changed if p not in defined and not p.endswith("resolved.deps")],
    }
    # 同じ更新のレポートを作り直さないための鍵。rebase しただけでは変わらない
    same = [[u["id"], u["members"], u["from"], u["to"]] for u in updates] + [transitive, result["otherFiles"]]
    result["key"] = digest(same)
    # 取得できなかったもの。次に集めたときに変わっていれば、同じ更新でも調べ直す。
    # 未登録や、もともと比べる版を決められないものは、集め直しても変わらないので入れない
    missing = [[u["id"], note["url"]] for u in updates for note in u["notes"] if not note["file"]]
    missing += [[u["id"], "code"] for u in updates if u["code"] and u["code"]["status"] == "failed"]
    missing += [[u["id"], "pin"] for u in updates if u["pin"] == "unchecked"]
    result["missing"] = digest(missing) if missing else None
    (out / "changes.json").write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return result


def check():
    direct, _ = read_dependencies("HEAD")
    entries, failed = registry(), False
    for name in sorted(direct.keys() - entries.keys()):
        print(f"NG 未登録: {name}")
        failed = True
    for name in sorted(entries.keys() - direct.keys()):
        print(f"-- 使っていない登録: {name}")
    targets = {}
    for name, entry in direct.items():
        high = newest(entry["versions"])
        for url in expand(entries.get(name, {"urls": []})["urls"], None, high):
            targets.setdefault(url, name)
    for url, name in sorted(targets.items()):
        try:
            text, _, _ = fetch(url)
            ok = len(text) > 500
            print(f"{'OK' if ok else 'NG'} {len(text):>8} 文字 {url}")
        except (OSError, ValueError, KeyError, TypeError) as error:
            ok = False
            print(f"NG {error} {url}")
        failed |= not ok
    sources = {}
    for name, entry in direct.items():
        if "source" in entries.get(name, ()):
            source = entries[name]["source"]
            sources.setdefault(source["repository"], (source, set()))[1].update(entry["versions"])
    for repository, (source, versions) in sorted(sources.items()):
        ok, detail = github.check(source, versions)
        print(f"{'OK' if ok else 'NG'} {repository} {detail}")
        failed |= not ok
    print(f"依存 {len(direct)} 件、URL {len(targets)} 件、source {len(sources)} 件")
    return 1 if failed else 0


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--base")
    parser.add_argument("--head")
    parser.add_argument("--out", type=pathlib.Path, default=pathlib.Path(OUT))
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    ALLOWED_HOSTS.update(urllib.parse.urlsplit(u).hostname for entry in registry().values() for u in entry["urls"])
    if args.check:
        return check()
    if not (args.base and args.head):
        parser.error("--base と --head が要る")
    result = collect(args.base, args.head, args.out)
    for update in result["updates"]:
        print(f"{update['id']}（{len(update['members'])} 件）: {update['from']} -> {update['to']}")
        if not update["registered"]:
            print("  未登録")
        for note in update["notes"]:
            print(f"  {note['file'] or '読めない'} {note['url']} {note['detail']}")
        if update["code"]:
            print(f"  {update['code']['file'] or '読めない'} {update['code']['detail']}")
    print(f"{args.out}/changes.json: 更新 {len(result['updates'])} 件、推移的な依存 {len(result['transitive'])} 件")
    return 0


if __name__ == "__main__":
    sys.exit(main())
