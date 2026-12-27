"""GitHub で公開されている依存について、2 つの版の間の commit の一覧と、変わったファイルの差分を書く。

compare の API は 300 ファイル、250 commit で切れるので、git から読む。commit ごとではなく、版の間でまとめた差分にする。
"""
import json
import re
import subprocess

from clone import Clone, NoRange

MAX_COMMITS = 1000
MAX_FILES = 1500
MAX_DIFF = 100_000
MAX_TOTAL = 8_000_000

# 人が読んでも変更が分からないもの。GitHub Actions が実際に動かす dist/ も含む
GENERATED = re.compile(
    r"(?:^|/)(?:dist|node_modules|\.licenses|kotlin-js-store)/"
    r"|(?:^|/)(?:package-lock\.json|npm-shrinkwrap\.json|yarn\.lock|pnpm-lock\.yaml|bun\.lockb?)$"
    r"|\.(?:png|jpe?g|gif|webp|svg|ico|jar|zip|gz|so|map|min\.js)$")
NOT_SHIPPED = re.compile(
    r"(?:^|/)(?:__tests__|__snapshots__|tests?|test-?[dD]ata|testing|\w+Test|[\w-]+-tests?|integration-tests?|benchmarks?"
    r"|samples?|examples?|docs?|website|\.github|\.idea)/"
    r"|\.md$|\.test\.[cm]?[jt]sx?$")


def pinned_commit(_, pin):
    """SHA で固定していれば、それが実際に動くものなので、tag より優先する。"""
    return pin if pin and len(pin) == 40 else None


def find_commit(tags, version):
    """版の名前から tag の commit を決める。tag の付け方はリポジトリごとに違うが、似た tag を選ぶことはしない。"""
    plain = re.sub(r"-(?:android|jre)$", "", version)
    found = {tags[name] for name in (version, plain, f"v{plain}", f"r{plain}") if name in tags}
    if len(found) != 1:
        raise NoRange(f"{version} に当たる tag を{'一つに決められない' if found else '見つけられない'}ので、差分を取れない")
    return found.pop()


def read_tags(clone):
    tags = {}
    for line in clone.git("ls-remote", "--tags", "origin").splitlines():
        sha, name = line.split("\t")
        # 注釈付きの tag では、あとに出る ^{} の行が commit を指す
        tags[name.removeprefix("refs/tags/").removesuffix("^{}")] = sha
    return tags


def changed_files(clone, start, end, paths):
    """変わったファイルを (パス, blob の ID) で返す。submodule の commit は、この git には無いので ID に入れない。"""
    fields = clone.git("diff-tree", "-r", "-z", "--no-renames", start, end, "--", *paths).split("\0")
    for info, name in zip(fields[::2], fields[1::2]):
        modes, ids = info[1:].split()[:2], info.split()[2:4]
        yield name, [i for mode, i in zip(modes, ids) if mode not in ("000000", "160000")]


def inside(name, paths):
    """除くかどうかは paths の中だけで決める。kotlinx-coroutines-test のような成果物を、テストと取り違えないため。"""
    return next((name[len(path):] for path in paths if name.startswith(f"{path}/")), name)


def split_diff(text):
    """git diff の出力をファイルごとに分ける。種類が変わったファイルは、同じ見出しが 2 つ続く。"""
    parts = {}
    for part in re.split(r"^(?=diff --git )", text, flags=re.M)[1:]:
        header = part.split("\n", 1)[0]
        parts[header] = parts.get(header, "") + part
    return list(parts.values())


def one_line(name, clean):
    return " ".join(clean(name).split())


def write(source, old, new, out, number, clean):
    """commit と差分を out に書き、changes.json に載せる要約を返す。old と new は (版, 固定した SHA)。"""
    repository, paths = source["repository"], source.get("paths", [])
    clone = Clone(repository)
    tags = read_tags(clone)
    start, end = (pinned_commit(*side) or find_commit(tags, side[0]) for side in (old, new))
    clone.fetch_history(start, end)
    if not paths:
        trees = set(clone.git("log", "--no-walk", "--format=%T", start, end).split())
    else:
        at = clone.objects_at([start, end], paths)
        gone = [path for path, ids in at.items() if not ids]
        if gone:
            raise NoRange(f"release-notes.json の paths にある {gone[0]} が、どちらの版にも無い")
        trees = {tree for ids in at.values() for tree in ids.values()}
    commits, _ = clone.commits(start, end, paths)
    behind = int(clone.git("rev-list", "--count", "--no-merges", f"{end}..{start}"))

    clone.fetch("blob:none", trees)
    files, generated, skipped = [], [], 0
    for name, blobs in changed_files(clone, start, end, paths):
        relative = inside(name, paths)
        if GENERATED.search(relative):
            generated.append(name)
        elif NOT_SHIPPED.search(relative):
            skipped += 1
        else:
            files.append((name, blobs))
    total = len(files) + len(generated) + skipped
    unseen, files = [name for name, _ in files[MAX_FILES:]], files[:MAX_FILES]
    clone.fetch("blob:none", {blob for _, blobs in files for blob in blobs})
    diffs = split_diff(clone.diff(start, end, [name for name, _ in files])) if files else []
    if len(diffs) != len(files):
        raise ValueError("差分をファイルごとに分けられない")

    listed, size, long = [], 0, 0
    for index, ((name, _), diff) in enumerate(zip(files, diffs), 1):
        cut = len(diff) > MAX_DIFF
        if cut:
            diff = diff[:MAX_DIFF] + "\n（長いので途中まで）\n"
        if size + len(diff) > MAX_TOTAL:
            unseen.append(name)
            continue
        size, long = size + len(diff), long + cut
        file = f"code-{number}-{index:04}-{re.sub(r'[^A-Za-z0-9._-]', '_', name.rsplit('/', 1)[-1])[-80:]}.diff"
        (out / file).write_text(diff, encoding="utf-8")
        listed.append(f"{file} {one_line(name, clean)}{'（途中まで）' if cut else ''}")

    names = old[0], new[0]
    where = f"{'、'.join(paths)} だけを見て、" if paths else ""
    detail = f"{where}commit {len(commits)} 件、変更 {total} ファイル。差分を集めたのは {len(listed)} ファイル"
    left = [f"{label} {count}" for label, count in
            (("テストや文書", skipped), ("生成物", len(generated)), ("量の上限を超えた分", len(unseen))) if count]
    if left:
        detail += f"で、{'、'.join(left)} は集めていない"
    if long:
        detail += f"。長い {long} ファイルは途中まで"
    if behind:
        detail += f"。{names[0]} だけにある commit が {behind} 件ある"
        if commits:
            detail += f"ので、一覧には {names[0]} にも入っている変更が混ざりうる"
    if len(commits) > MAX_COMMITS:
        detail += f"。commit は新しい {MAX_COMMITS} 件だけ載せた"
        commits = commits[:MAX_COMMITS]

    subjects = [{"sha": c["sha"], "subject": clean(c["message"]).split("\n", 1)[0][:200]} for c in commits]
    unseen = [one_line(name, clean) for name in generated + unseen]
    (out / f"code-{number}.md").write_text("\n\n".join([
        f"# {repository} の {names[0]} から {names[1]} まで", detail,
        "## 差分のあるファイル", "\n".join(listed) or "なし",
        "## 変わったが、差分を集めていないファイル（テストや文書は数だけ）", "\n".join(unseen) or "なし",
        "## commit の件名（新しい順）", "\n".join(f"{s['sha'][:10]} {s['subject']}" for s in subjects) or "なし",
        *(f"## {c['sha'][:10]}\n{clean(c['message'])}" for c in commits),
    ]) + "\n", encoding="utf-8")
    (out / f"code-{number}.json").write_text(json.dumps({"commits": subjects, "unseen": unseen}, ensure_ascii=False), encoding="utf-8")
    return {"status": "ok", "file": f"code-{number}.md", "list": f"code-{number}.json",
            "link": f"{repository}/commit/", "detail": detail}


def check(source, versions):
    """今の版の tag と paths があるかを確かめ、(問題がないか, 説明) を返す。"""
    clone = Clone(source["repository"])
    try:
        tags = read_tags(clone)
        commits = {pinned_commit(*v) or find_commit(tags, v[0]) for v in versions}
        paths = source.get("paths", [])
        if paths:
            clone.fetch_history(*commits)
            gone = [path for path, ids in clone.objects_at(sorted(commits), paths).items() if len(ids) < len(commits)]
            if gone:
                return False, f"{gone[0]} が無い"
        return True, f"tag あり、paths {len(paths)} 件"
    except NoRange as error:
        return True, str(error)
    except (subprocess.SubprocessError, OSError, ValueError) as error:
        return False, f"取得できない: {type(error).__name__}"
