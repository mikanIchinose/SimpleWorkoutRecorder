"""AndroidX の 2 つの版の間に入った CL（コミット）を、メッセージと差分のファイルにする。

リリースノートの版の節には、その版のコミットの範囲へのリンクがある。リンク先の一覧ページはログインが要るので、
範囲だけをリンクから取り、中身は公開されている git から読む。チェックアウトはしない。
"""
import json
import re

from clone import Clone, NoRange

PAGE = "https://developer.android.com/jetpack/androidx/releases/"
REPOSITORY = "https://android.googlesource.com/platform/frameworks/support"
MAX_COMMITS = 400
MAX_DIFF = 100_000

SECTION = re.compile(r'(?=<h[1-6] id=)')
HEADING = re.compile(r'<h[1-6] id="[^"]*" data-text="Version ([^"]+)"')
RANGE = re.compile(re.escape(REPOSITORY) + r"/\+log/(?:[0-9a-f]{40}\.\.)?([0-9a-f]{40})/([\w-]+(?:/[\w-]+)*)\"")
CHANGE_ID = re.compile(r"^(?:Change-Id|Merged-In): (I[0-9a-f]{40})", re.M)
# アプリに入らないもの
NOT_SHIPPED = re.compile(
    r"(?:^|/)(?:test|benchmark|samples|integration-tests|\w+Test|[\w-]+-(?:samples|benchmark|tests?))/|\.(?:png|webp|jpg)$")


def find_range(page, old, new):
    ends = {old: set(), new: set()}
    for section in SECTION.split(page):
        heading, link = HEADING.match(section), RANGE.search(section)
        if heading and link and heading[1] in ends:
            ends[heading[1]].add(link.groups())
    for version, links in ends.items():
        if len(links) != 1:
            raise NoRange(f"リリースノートの {version} の節から、CL の範囲を{'一つに決められない' if links else '読み取れない'}")
    (start, _), (end, path) = *ends[old], *ends[new]
    return start, end, path


def in_old(message, shipped):
    """旧版の release ブランチに cherry-pick 済みの CL は、使う側には新しくない。旧版で取り消されていれば新しい。"""
    ids = set(CHANGE_ID.findall(message))
    if not any(ids & set(CHANGE_ID.findall(other)) for other in shipped):
        return None
    subject = message.split("\n", 1)[0]
    return "reverted" if any(other.startswith("Revert") and subject in other.split("\n", 1)[0] for other in shipped) else "yes"


class Support(Clone):
    by_depth = True

    def __init__(self):
        super().__init__(REPOSITORY)

    def changelists(self, start, end, path):
        """start に無く end にある CL のうち、path を変えたものを新しい順に返す。"""
        self.fetch_history(start, end)
        commits, objects = self.commits(start, end, [path])
        shipped = [m.strip() for m in self.git("log", "--no-merges", "-z", "--format=%B", f"{end}..{start}").split("\0")]
        for commit in commits:
            commit["shipped"] = in_old(commit["message"], shipped)
        return commits, objects.get(path, {})

    def add_diffs(self, commits, path, trees):
        self.fetch("blob:none", {trees[c] for commit in commits for c in (commit["sha"], commit["parent"]) if c in trees})
        blobs = set()
        for commit in commits:
            commit["files"] = []
            for line in self.git("diff-tree", "-r", "--no-renames", commit["parent"], commit["sha"], "--", path).splitlines():
                fields, name = line.split("\t", 1)
                if not NOT_SHIPPED.search(name):
                    commit["files"].append(name)
                    blobs.update(blob for blob in fields.split()[2:4] if blob.strip("0"))
        self.fetch("blob:none", blobs)
        for commit in commits:
            commit["diff"] = commit["files"] and self.diff(commit["parent"], commit["sha"], commit["files"])


def write(support, page, old, new, out, number, clean):
    """CL を out に書き、changes.json に載せる要約を返す。"""
    start, end, path = find_range(page, old, new)
    commits, trees = support.changelists(start, end, path)
    detail = f"{path}/ を変えた CL は {len(commits)} 件"
    already = sum(commit["shipped"] == "yes" for commit in commits)
    if already:
        detail += f"。うち {already} 件は {old} にも入っている"
    if len(commits) > MAX_COMMITS:
        detail += f"。多いので新しい {MAX_COMMITS} 件だけ取得した"
        commits = commits[:MAX_COMMITS]
    support.add_diffs(commits, path, trees)

    file, listed, bodies = f"cls-{number}.md", [], []
    for commit in commits:
        sha, diff = commit["sha"], commit["diff"]
        subject = clean(commit["message"]).split("\n", 1)[0]
        name = f"cls-{number}-{sha[:10]}.diff" if diff else None
        if diff:
            if len(diff) > MAX_DIFF:
                diff = diff[:MAX_DIFF] + "\n（長いので途中まで）\n"
            (out / name).write_text(diff, encoding="utf-8")
        state = {"yes": f"{old} にも入っているので、新しい変更ではない\n",
                 "reverted": f"{old} にも入ったが、{old} では取り消された\n"}.get(commit["shipped"], "")
        bodies.append(f"## {sha[:10]}\n差分: {name or 'なし（テストやサンプルだけ）'}\n{state}\n{clean(commit['message'])}")
        listed.append({"sha": sha, "subject": subject[:200]})
    index = "\n".join(f"{c['sha'][:10]} {c['subject']}" for c in listed)
    title = f"# {path}/ の {old} から {new} までの CL（新しい順）"
    (out / file).write_text("\n\n".join([title, index, *bodies]) + "\n", encoding="utf-8")
    # レポートに載せる一覧。changes.json に入れると、件数の多い更新で大きくなりすぎる
    (out / f"cls-{number}.json").write_text(json.dumps({"commits": listed, "unseen": []}, ensure_ascii=False), encoding="utf-8")
    return {"status": "ok", "file": file, "list": f"cls-{number}.json",
            "link": f"{REPOSITORY}/+/", "detail": detail}
