#!/usr/bin/env python3
"""
Merges an upstream branch into the checked-out one, solving the conflicts this fork gets over and over:

- Version codes: both sides bump the same line. The result is always higher than what this fork
  already published, even when git merges the line by itself.
- Extensions ported here that upstream adds later: upstream's copy replaces ours and keeps our source
  id, so libraries don't lose their entries. Not when ours was changed after porting it.

Any other conflict is left in the working tree, listed in Markdown on the report file, and the
script exits with 1 without committing.

Usage: merge-upstream.py <upstream ref> <report file>
"""

import hashlib
import re
import subprocess
import sys
from pathlib import Path

MODULE_REGEX = re.compile(r"^(src/\w+/\w+|lib-multisrc/\w+)/")
VERSION_REGEX = re.compile(r"\b((?:baseVersionCode|versionCode) = )(\d+)")
THEME_REGEX = re.compile(r'\btheme = "(\w+)"')
SOURCE_REGEX = re.compile(r"^( *)source \{\n(.*?)^\1\}", re.DOTALL | re.MULTILINE)
SOURCE_FIELD_REGEX = re.compile(r"^\s*(name|lang|id|versionId) = (.+)$", re.MULTILINE)
EXTENSION_NAME_REGEX = re.compile(r'^    name = (.+)$', re.MULTILINE)
CLASS_NAME_REGEX = re.compile(r"^    className = ", re.MULTILINE)
CLASS_FIELD_REGEX = re.compile(r"override val (name|lang|id|versionId)\b(?:: \w+)?(?: = |\s+get\(\) = )?(.*)")
BOT_AUTHOR = "github-actions[bot]"


def git(*args: str, check: bool = True) -> str:
    result = subprocess.run(["git", *args], capture_output=True, encoding="utf-8", check=False)
    if check and result.returncode != 0:
        raise RuntimeError(f"git {' '.join(args)} failed: {result.stderr.strip()}")
    return result.stdout


def read_file(ref: str, path: str) -> str | None:
    """Returns the file's text on that ref, or None if it doesn't exist there."""
    return git("show", f"{ref}:{path}") if git("ls-tree", ref, "--", path) else None


def build_file(module: str) -> str:
    return f"{module}/build.gradle.kts"


def own_version(build_script: str) -> int:
    match = VERSION_REGEX.search(build_script)
    if match is None:
        raise ValueError("no version code found")
    return int(match[2])


def with_version(build_script: str, version: int) -> str:
    return VERSION_REGEX.sub(rf"\g<1>{version}", build_script, count=1)


def theme_version(build_script: str, read_build_script) -> int:
    """The part of an extension's version code that comes from its theme."""
    theme = THEME_REGEX.search(build_script)
    theme_script = read_build_script(f"lib-multisrc/{theme[1]}") if theme else None
    return own_version(theme_script) if theme_script else 0


def source_id(fields: dict[str, str]) -> int:
    """The id the app gives a source. Raises ValueError if a field isn't a literal."""
    if "id" in fields:
        return int(fields["id"].removesuffix("L").replace("_", ""))
    name, lang = (re.fullmatch(r'"([^"$]+)"', fields.get(key, "")) for key in ("name", "lang"))
    if name is None or lang is None:
        raise ValueError("the source's name or lang isn't a literal")
    key = f"{name[1].lower()}/{lang[1]}/{int(fields.get('versionId', '1'))}"
    return int.from_bytes(hashlib.md5(key.encode()).digest()[:8]) & (2**63 - 1)


def declared_source_ids(build_script: str) -> list[int]:
    """The ids of the sources generated from the source blocks."""
    default_name = EXTENSION_NAME_REGEX.search(build_script)[1].strip()
    return [
        source_id({"name": default_name} | {key: value.strip() for key, value in SOURCE_FIELD_REGEX.findall(block)})
        for _, block in SOURCE_REGEX.findall(build_script)
    ]


def hand_written_source_id(code: str) -> int:
    """The id of the only source of an extension loaded through className, taken from its code."""
    fields = CLASS_FIELD_REGEX.findall(code)
    if len({key for key, _ in fields}) != len(fields):
        raise ValueError("the extension has several sources")
    return source_id({key: value.strip() for key, value in fields})


def with_source_id(build_script: str, pinned_id: int) -> str:
    """Sets the id of the only source block, replacing the one it has."""
    without_id = re.sub(r"^ +id = \d+L?\n", "", build_script, flags=re.MULTILINE)
    return re.sub(r"^( +)(lang = .+\n)", rf"\g<1>\g<2>\g<1>id = {pinned_id}L\n", without_id, count=1, flags=re.MULTILINE)


class UpstreamMerge:
    def __init__(self, upstream: str):
        self.ours = git("rev-parse", "HEAD").strip()
        self.theirs = git("rev-parse", upstream).strip()
        self.base = git("merge-base", self.ours, self.theirs).strip()

    def is_up_to_date(self) -> bool:
        return self.base == self.theirs

    def start(self) -> None:
        git("merge", "--no-commit", "--no-ff", self.theirs, check=False)
        if not Path(git("rev-parse", "--git-path", "MERGE_HEAD").strip()).exists():
            raise RuntimeError("git merge did not start; is the working tree clean?")

    def changed_modules(self) -> list[str]:
        """Extensions and themes upstream changed that both sides still have, themes first."""
        paths = git("diff", "--name-only", self.base, self.theirs).splitlines()
        modules = {match[1] for match in map(MODULE_REGEX.match, paths) if match}
        shared = [m for m in modules if all(read_file(ref, build_file(m)) for ref in (self.ours, self.theirs))]
        return sorted(shared)

    @staticmethod
    def conflicts(path: str = ".") -> list[str]:
        return git("diff", "--name-only", "--diff-filter=U", "--", path).splitlines()

    def code(self, module: str) -> str:
        """Our extension's Kotlin code, all files together."""
        paths = git("ls-tree", "-r", "--name-only", self.ours, "--", module).splitlines()
        return "\n".join(read_file(self.ours, path) for path in paths if path.endswith(".kt"))

    def replace_port(self, module: str) -> str | None:
        """Takes upstream's copy of an extension both sides added. Returns why not when it can't."""
        ours = read_file(self.ours, build_file(module))
        theirs = read_file(self.theirs, build_file(module))
        authors = git("log", "--no-merges", "--format=%an", f"{self.base}..{self.ours}", "--", module).splitlines()
        if len([author for author in authors if author != BOT_AUTHOR]) > 1:
            return "la modificamos después de portarla"
        try:
            our_ids = [hand_written_source_id(self.code(module))] if CLASS_NAME_REGEX.search(ours) else declared_source_ids(ours)
            their_ids = declared_source_ids(theirs)
        except ValueError as error:
            return f"no se puede comprobar el id de sus fuentes ({error})"
        if our_ids != their_ids and not len(our_ids) == len(their_ids) == 1:
            return "cambiarían los id de sus fuentes"

        git("rm", "-rfq", "--ignore-unmatch", "--", module)
        git("checkout", self.theirs, "--", module)
        if our_ids != their_ids:
            print(f"{module}: keeping the source id {our_ids[0]}")
            Path(build_file(module)).write_text(with_source_id(theirs, our_ids[0]), encoding="utf-8")
            git("add", "--", build_file(module))
        return None

    def merge_build_script(self, module: str) -> None:
        """Merges a conflicting build script again with the version code out of the way."""
        path = build_file(module)
        version = own_version(read_file(self.ours, path))
        stages = []
        for name, ref in (("ours", self.ours), ("base", self.base), ("theirs", self.theirs)):
            stage = Path(git("rev-parse", "--git-path", f"merge-upstream-{name}").strip())
            stage.write_text(with_version(read_file(ref, path), version), encoding="utf-8")
            stages.append(str(stage))
        result = subprocess.run(["git", "merge-file", "-p", *stages], capture_output=True, encoding="utf-8", check=False)
        for stage in stages:
            Path(stage).unlink()
        if result.returncode == 0:
            Path(path).write_text(result.stdout, encoding="utf-8")
            git("add", "--", path)

    def raise_version(self, module: str) -> None:
        """Makes the merged version code higher than ours if upstream changed it."""
        path = build_file(module)
        ours, theirs, base = (read_file(ref, path) for ref in (self.ours, self.theirs, self.base))
        if base is not None and own_version(base) == own_version(theirs):
            return

        merged = Path(path).read_text(encoding="utf-8")
        published = own_version(ours) + theme_version(ours, lambda theme: read_file(self.ours, build_file(theme)))
        from_theme = theme_version(merged, lambda theme: Path(build_file(theme)).read_text(encoding="utf-8"))
        version = max(own_version(theirs), published + 1 - from_theme)
        if version != own_version(merged):
            print(f"{module}: version code {own_version(merged)} -> {version}")
            Path(path).write_text(with_version(merged, version), encoding="utf-8")
            git("add", "--", path)

    def resolve(self) -> dict[str, str]:
        """Solves what it can and returns the reason for each module it can't."""
        unresolved = {}
        for module in self.changed_modules():
            path = build_file(module)
            if self.conflicts(module):
                if read_file(self.base, path) is None:
                    reason = self.replace_port(module)
                    if reason:
                        unresolved[module] = reason
                        continue
                    print(f"{module}: replaced our port with upstream's extension")
                elif path in self.conflicts(module):
                    self.merge_build_script(module)
            if path not in self.conflicts(module):
                self.raise_version(module)
        return unresolved


def write_report(report: Path, conflicts: list[str], reasons: dict[str, str]) -> None:
    grouped: dict[str, list[str]] = {}
    for path in conflicts:
        match = MODULE_REGEX.match(path)
        grouped.setdefault(match[1] if match else path, []).append(path)
    lines = []
    for module, paths in sorted(grouped.items()):
        reason = reasons.get(module, "los dos lados cambiaron las mismas líneas")
        lines.append(f"- `{module}`: {reason}")
        lines.extend(f"  - `{path}`" for path in paths if path != module)
    report.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> None:
    _, upstream, report = sys.argv
    merge = UpstreamMerge(upstream)
    if merge.is_up_to_date():
        print("Already up to date with upstream.")
        return

    merge.start()
    reasons = merge.resolve()
    conflicts = merge.conflicts()
    if conflicts:
        write_report(Path(report), conflicts, reasons)
        print(f"{len(conflicts)} files need a manual merge, see {report}")
        sys.exit(1)
    git("commit", "-m", "Merge yuzono/anime-extensions master")


if __name__ == "__main__":
    main()
