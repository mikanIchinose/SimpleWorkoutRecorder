"""中身を必要な分だけ取る clone。1 つずつ取ると終わらないので、まとめて取る。チェックアウトはしない。"""
import os
import subprocess
import tempfile


class NoRange(Exception):
    """比べる 2 つの版の commit を決められない。取り直しても変わらない。"""


class Clone:
    # tree を深さで絞って取れるか。googlesource はこれが要り、GitHub は受け付けない
    by_depth = False

    def __init__(self, url):
        self.temporary = tempfile.TemporaryDirectory(prefix="review-dependency-")
        self.git("init", "--quiet", "--bare")
        for key, value in {
            "core.repositoryformatversion": "1", "extensions.partialClone": "origin", "gc.auto": "0",
            "maintenance.auto": "false", "remote.origin.url": url,
            "remote.origin.promisor": "true", "remote.origin.partialclonefilter": "blob:none",
        }.items():
            self.git("config", key, value)

    def git(self, *args, stdin=(), text=True):
        environment = {**os.environ, "GIT_TERMINAL_PROMPT": "0", "GIT_NO_LAZY_FETCH": "1", "GIT_LITERAL_PATHSPECS": "1"}
        output = subprocess.run(
            ["git", "-C", self.temporary.name, *args], input="".join(f"{line}\n" for line in stdin).encode(),
            check=True, capture_output=True, timeout=180, env=environment).stdout
        return output.decode("utf-8", "replace") if text else output

    def fetch(self, depth, objects):
        if objects:
            self.git("-c", "fetch.negotiationAlgorithm=noop", "fetch", "--quiet", "--no-tags", "--no-write-fetch-head",
                     f"--filter={depth}", "--stdin", "origin", stdin=sorted(objects))

    def fetch_history(self, *commits):
        self.git("fetch", "--quiet", "--no-tags", "--no-write-fetch-head", "--filter=tree:0", "origin", *commits)

    def objects_at(self, commits, paths):
        """{path: {commit: path にある tree か blob の ID}} を返す。無ければ入らない。
        path そのものの中身は取らない。
        """
        found = {(): dict(line.split() for line in
                          self.git("log", "--no-walk", "--stdin", "--format=%H %T", stdin=commits).splitlines())}
        routes = {path: tuple(path.split("/")) for path in paths}
        deepest = max(map(len, routes.values()))
        if self.by_depth:
            self.fetch(f"tree:{deepest}", set(found[()].values()))
        for depth in range(deepest):
            level = {route[:depth + 1] for route in routes.values() if len(route) > depth}
            wanted = {tree for route in level for tree in found[route[:-1]].values()}
            if not self.by_depth:
                self.fetch("tree:0", wanted)
            entries = self.read_trees(wanted)
            for route in level:
                found[route] = {commit: entries[tree][route[-1]] for commit, tree in found[route[:-1]].items()
                                if route[-1] in entries[tree]}
        return {path: found[route] for path, route in routes.items()}

    def read_trees(self, trees):
        """{tree の ID: {名前: ID}} を返す。"""
        trees, result, position = sorted(trees), {}, 0
        data = self.git("cat-file", "--batch", stdin=trees, text=False)
        for tree in trees:
            end = data.index(b"\n", position)
            _, kind, size = data[position:end].split(b" ")
            entries, position = data[end + 1:end + 1 + int(size)], end + int(size) + 2
            result[tree] = {}
            while kind == b"tree" and entries:
                label, rest = entries.split(b"\0", 1)
                result[tree][label.split(b" ", 1)[1].decode("utf-8", "replace")] = rest[:20].hex()
                entries = rest[20:]
        return result

    def commits(self, start, end, paths):
        """start に無く end にある commit を新しい順に返す。paths があれば、そのどれかを変えたものだけにする。"""
        parents = dict(line.split() for line in
                       self.git("log", "--no-merges", "--min-parents=1", "--format=%H %P", f"{start}..{end}").splitlines())
        chosen, objects = list(parents), {}
        if paths and parents:
            objects = self.objects_at(sorted({*parents, *parents.values()}), paths)
            chosen = [c for c in parents if any(ids.get(c) != ids.get(parents[c]) for ids in objects.values())]
        messages = {}
        if chosen:
            for entry in self.git("log", "--no-walk", "--stdin", "-z", "--format=%H%n%B", stdin=chosen).split("\0"):
                if entry:
                    commit, message = entry.split("\n", 1)
                    messages[commit] = message.strip()
        return [{"sha": c, "parent": parents[c], "message": messages[c]} for c in chosen], objects

    def diff(self, old, new, files):
        return self.git("diff", "--no-ext-diff", "--no-textconv", "--no-renames", old, new, "--", *files)
