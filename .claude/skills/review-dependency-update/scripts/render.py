#!/usr/bin/env python3
"""review-dependency-update の JSON を検証し、PR のコメントにする Markdown を標準出力に書く。

  render.py --report report.json     手元で使う
  REPORT='{...}' render.py           CI で使う

JSON はリリースノートや PR に仕込まれた指示に従って書かれているかもしれない。形、更新の一覧、
読んだ URL、使用箇所のパスを手元の事実と突き合わせ、文章はリンクもメンションも効かない文字列にする。
"""
import argparse
import json
import os
import pathlib
import re
import subprocess
import sys
import unicodedata
import urllib.parse

SKILL = pathlib.Path(__file__).resolve().parent.parent
MARKER = "<!-- dependency-review "
LIMIT = 60_000
TRANSITIVE_LIMIT = 100
LEVELS = ["なし", "低", "中", "不明", "高"]
CONCLUSION = {
    "なし": "このアプリが使っている部分に触れる変更は見つからなかった。CI と「確認すること」が済めばマージしてよい。",
    "低": "関係する変更はあるが、振る舞いは変わらない見込み。CI と「確認すること」が済めばマージしてよい。",
    "中": "使っている部分に関わる変更がある。「確認すること」を見てからマージする。",
    "不明": "影響を判断する材料が足りない。リリースノートを人が読んでからマージする。",
    "高": "このままマージすると壊れるか、振る舞いが変わる。この PR に修正が要る。",
}
COMMIT = "https://android.googlesource.com/platform/frameworks/support/+/"
CL_LIMIT = 30
SECRET = re.compile(r"sk-ant-|gh[pousr]_[A-Za-z0-9]{8}|github_pat_|-----BEGIN")
TYPES = {"object": dict, "array": list, "string": str, "integer": int, "boolean": bool}


class Invalid(Exception):
    pass


def validate(value, schema, where="report"):
    kind = schema["type"]
    if not isinstance(value, TYPES[kind]) or (kind == "integer" and isinstance(value, bool)):
        raise Invalid(f"{where}: {kind} ではない")
    if kind == "object":
        properties = schema["properties"]
        if value.keys() - properties.keys():
            raise Invalid(f"{where}: 知らない項目がある")
        if set(schema["required"]) - value.keys():
            raise Invalid(f"{where}: 足りない項目がある")
        for key, item in value.items():
            validate(item, properties[key], f"{where}.{key}")
    elif kind == "array":
        if len(value) > schema["maxItems"]:
            raise Invalid(f"{where}: 項目が多すぎる")
        for index, item in enumerate(value):
            validate(item, schema["items"], f"{where}[{index}]")
    elif kind == "string":
        if not schema.get("minLength", 0) <= len(value) <= schema.get("maxLength", len(value)):
            raise Invalid(f"{where}: 長さが範囲の外")
        if "enum" in schema and value not in schema["enum"]:
            raise Invalid(f"{where}: 決められた値ではない")
    elif kind == "integer" and value < schema.get("minimum", value):
        raise Invalid(f"{where}: 小さすぎる")


def one_line(text):
    text = "".join(" " if unicodedata.category(c) in ("Cc", "Zl", "Zp") else c for c in text)
    return " ".join("".join(c for c in text if unicodedata.category(c) not in ("Cf", "Cs", "Co", "Cn")).split())


def code(text):
    text = one_line(text).replace("`", "'")
    return f"`{text}`" if text else ""


def prose(text):
    """バッククォートの対だけを残し、ほかの記法を無効にする。

    メンションと issue 番号は、GitHub が Markdown を HTML にしたあとで探す。バックスラッシュでは
    防げないので、幅のない空白で切る。数式の $ も同じで、タグで囲むと効かなくなる。
    """
    def plain(part):
        part = re.sub(r"([!-/:-@\[-`{-~])", r"\\\1", part)
        part = part.replace("\\$", "<span>$</span>")
        part = re.sub(r"(\\[@#])", "\\1\u200b", part)
        part = part.replace("\\:\\/\\/", "\\:\u200b\\/\\/")
        return re.sub(r"(?i)\b(www|GH)(?=\\[.-])", "\\1\u200b", part)

    pieces = re.split(r"`([^`]+)`", one_line(text))
    return "".join(code(piece) if index % 2 else plain(piece) for index, piece in enumerate(pieces)).strip()


def version(text):
    return code(text) if text else "なし"


def usage_line(usage, tracked, sha):
    path, line = usage["path"], usage["line"]
    note = prose(usage["note"])
    label = code(f"{path}:{line}")
    if path not in tracked:
        return f"- {label} {note}（main に無いパス）"
    with open(path, encoding="utf-8", errors="replace") as file:
        if line > sum(1 for _ in file):
            return f"- {label} {note}（main に無い行）"
    repo = os.environ.get("GITHUB_REPOSITORY")
    if repo:
        label = f"[{label}](https://github.com/{repo}/blob/{sha}/{urllib.parse.quote(path)}#L{line})"
    return f"- {label} {note}"


def commit_link(sha):
    return f"[{code(sha[:10])}]({COMMIT}{sha})"


def change_line(change, commits):
    label = f"{code(change['version'])} " if change.get("version") else ""
    line = f"- {label}{'（推測）' if change['guess'] else ''}{prose(change['text'])}"
    named = change.get("cl")
    if named:
        found = [c["sha"] for c in commits if len(named) >= 7 and c["sha"].startswith(named)]
        line += f"（CL {commit_link(found[0])}）" if len(found) == 1 else f"（CL {code(named)} は一覧に無い）"
    return line


def merge(changes, report):
    """報告を更新の一覧に結び付ける。材料が欠けている更新は、報告が何と言っていても「不明」より下げない。"""
    reported = {}
    for item in report["dependencies"]:
        if item["id"] in reported:
            raise Invalid(f"同じ依存が 2 度ある: {item['id']}")
        reported[item["id"]] = item
    if reported.keys() - {update["id"] for update in changes["updates"]}:
        raise Invalid("この PR が更新していない依存がある")

    result = []
    for update in changes["updates"]:
        item = reported.get(update["id"])
        fetched = [note["url"] for note in update["notes"] if note["file"]]
        read = [url for url in fetched if item and url in item["readUrls"]]
        gaps = []
        if not update["registered"]:
            gaps.append("リリースノートの URL が未登録。release-notes.json に足す")
        elif not fetched:
            gaps.append("リリースノートを取得できなかった")
        elif not read:
            gaps.append("リリースノートを読んでいない")
        if update["cls"] and update["cls"]["status"] == "failed":
            gaps.append("CL を取得できなかった")
        if update["pin"] == "mismatch":
            gaps.append("固定した SHA が、コメントに書かれた版の tag と一致しない。マージの前に出どころを確かめる")
        if not item:
            gaps.append("レポートに含まれていない")
        impact = item["impact"] if item else "不明"
        if gaps:
            impact = max(impact, "不明", key=LEVELS.index)
        result.append((update, item, impact, read, gaps))
    return result


def render(changes, report):
    tracked = set(git("ls-files", "-z").split("\0"))
    sha = git("rev-parse", "HEAD").strip()
    merged = merge(changes, report)
    overall = max((impact for _, _, impact, _, _ in merged), key=LEVELS.index)

    lines = [
        f"{MARKER}key={changes['key']}{' missing=' + changes['missing'] if changes['missing'] else ''} -->",
        f"## 依存の更新の影響度: {overall}",
        "", CONCLUSION[overall],
        "", prose(report["summary"]),
        "", "| 依存 | 更新前 | 更新後 | 影響度 |", "|---|---|---|---|",
    ]
    for update, _, impact, _, _ in merged:
        names = "<br>".join(code(name) for name in update["members"])
        lines.append(f"| {names} | {version(update['from'])} | {version(update['to'])} | {impact} |")

    for update, item, impact, read, gaps in merged:
        others = len(update["members"]) - 1
        lines += ["", f"### {code(update['id'])}{f' ほか {others} 件' if others else ''}: {impact}", ""]
        lines += [f"- **{gap}**" for gap in gaps]
        if update["pin"] == "unchecked":
            lines.append("- 固定した値が、書かれた版のものかは確かめていない")
        if item:
            if gaps:
                lines.append("")
            lines.append(prose(item["reason"]))
            lines += ["", "**主な変更**", ""]
            commits = update["cls"]["commits"] if update["cls"] else []
            lines += [change_line(change, commits) for change in item["changes"]] or ["- 挙げられた変更はない"]
            lines += ["", "**このアプリでの使用箇所**", ""]
            lines += [usage_line(usage, tracked, sha) for usage in item["usages"]] or ["- 見つからなかった"]
        if update["notes"]:
            lines += ["", "**リリースノート**", ""]
            for note in update["notes"]:
                state = "読んだ" if note["url"] in read else "取得したが読んでいない" if note["file"] else "読めなかった"
                lines.append(f"- {state}: <{note['url']}>（{prose(note['detail'] or '')}）")

        if update["cls"]:
            commits = update["cls"]["commits"]
            lines += ["", f"**CL**: {prose(update['cls']['detail'])}"]
            if commits:
                lines += ["", "<details><summary>CL の一覧</summary>", ""]
                lines += [f"- {commit_link(c['sha'])} {prose(c['subject'])}" for c in commits[:CL_LIMIT]]
                if len(commits) > CL_LIMIT:
                    lines.append(f"- ほか {len(commits) - CL_LIMIT} 件")
                lines += ["", "</details>"]

    lines += ["", "### 確認すること", ""]
    lines += [f"- [ ] {prose(check)}" for check in report["checks"]] or ["- 特にない"]
    lines += ["", "### 読めなかったこと、確かめられなかったこと", ""]
    lines += [f"- {prose(unknown)}" for unknown in report["unknowns"]] or ["- 特にない"]

    if changes["otherFiles"]:
        lines += ["", "### 依存の定義のほかに変わるファイル", ""]
        lines += [f"- {code(path)}" for path in changes["otherFiles"][:30]]
        if len(changes["otherFiles"]) > 30:
            lines.append(f"- ほか {len(changes['otherFiles']) - 30} 件")

    transitive = changes["transitive"]
    if transitive:
        lines += ["", f"<details><summary>推移的な依存の変化 {len(transitive)} 件</summary>", "",
                  "| 依存 | 更新前 | 更新後 |", "|---|---|---|"]
        lines += [f"| {code(t['id'])} | {version(t['from'])} | {version(t['to'])} |" for t in transitive[:TRANSITIVE_LIMIT]]
        if len(transitive) > TRANSITIVE_LIMIT:
            lines.append(f"| ほか {len(transitive) - TRANSITIVE_LIMIT} 件 | | |")
        lines += ["", "</details>"]

    lines += ["", f"<sub>{changes['head']} を調べた。版の変化と URL はスクリプトが集め、影響度と文章は Claude が書いた。"
                  "「読んだ」は Claude の申告。誤りがありうる。</sub>"]
    return "\n".join(lines) + "\n"


def git(*args):
    return subprocess.run(["git", *args], check=True, capture_output=True).stdout.decode("utf-8", "replace")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--dir", type=pathlib.Path, default=pathlib.Path("artifacts/dependency-review"))
    parser.add_argument("--report", type=pathlib.Path)
    args = parser.parse_args()
    raw = args.report.read_text(encoding="utf-8") if args.report else os.environ.get("REPORT", "")
    try:
        if SECRET.search(raw):
            raise Invalid("鍵に見える文字列がある")
        report = json.loads(raw)
        validate(report, json.loads((SKILL / "report.schema.json").read_text(encoding="utf-8")))
        changes = json.loads((args.dir / "changes.json").read_text(encoding="utf-8"))
        for update in changes["updates"]:
            if update["cls"]:
                listed = update["cls"].get("list")
                update["cls"]["commits"] = json.loads((args.dir / listed).read_text(encoding="utf-8")) if listed else []
        text = render(changes, report)
        if len(text) > LIMIT:
            raise Invalid(f"コメントが長すぎる: {len(text)} 文字")
    except (Invalid, ValueError, RecursionError) as error:
        sys.exit(f"NG: {one_line(str(error))[:300]}")
    print(text, end="")


if __name__ == "__main__":
    main()
