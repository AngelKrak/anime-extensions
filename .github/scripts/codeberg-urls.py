"""Points the Codeberg copies at Codeberg instead of GitHub.

The Codeberg mirrors get the same content as GitHub plus one commit made by this script, so
their READMEs, install links and the APK/icon URLs in the extension indexes all resolve on
Codeberg.

Usage:
    codeberg-urls.py source <README.md>   rewrite the source README
    codeberg-urls.py repo <repo dir>      rewrite a checked-out `repo` branch, indexes included
"""

import gzip
import re
import sys
from pathlib import Path

GITHUB_OWNER = "angelkrak2013"
CODEBERG = "https://codeberg.org/AngelKrak"
CODEBERG_RAW = f"{CODEBERG}/anime-repo/raw/branch/repo"

# Order matters: the specific raw/CDN prefixes go before the plain repository URLs.
REPLACEMENTS = [
    (f"https://raw.githubusercontent.com/{GITHUB_OWNER}/anime-repo/repo", CODEBERG_RAW),
    (f"https://cdn.jsdelivr.net/gh/{GITHUB_OWNER}/anime-repo@repo", CODEBERG_RAW),
    (f"https://github.com/{GITHUB_OWNER}/anime-repo", f"{CODEBERG}/anime-repo"),
    (f"https://github.com/{GITHUB_OWNER}/anime-extensions", f"{CODEBERG}/anime-extensions"),
    # Link labels such as [angelkrak2013/anime-repo], once their URLs point at Codeberg.
    (f"{GITHUB_OWNER}/anime-", "AngelKrak/anime-"),
]

# Text meant only for the GitHub copies, such as pointers to Codeberg itself.
GITHUB_ONLY = re.compile(r"<!-- github-only -->.*?<!-- /github-only -->\n?", re.DOTALL)
# Text meant only for the Codeberg copies, kept inside a comment so GitHub hides it.
CODEBERG_ONLY = re.compile(r"<!-- codeberg-only\n(.*?)-->\n?", re.DOTALL)

# The build only runs on GitHub, so its Actions links and status badges stay as they are.
ACTIONS_URL = f"https://github.com/{GITHUB_OWNER}/anime-extensions/actions"
ACTIONS_PLACEHOLDER = "\0actions\0"


def to_codeberg(text: str) -> str:
    text = GITHUB_ONLY.sub("", text)
    text = CODEBERG_ONLY.sub(r"\1", text)
    text = text.replace(ACTIONS_URL, ACTIONS_PLACEHOLDER)
    for github, codeberg in REPLACEMENTS:
        text = text.replace(github, codeberg)
    return text.replace(ACTIONS_PLACEHOLDER, ACTIONS_URL)


def rewrite_text(path: Path) -> None:
    if path.exists():
        path.write_text(to_codeberg(path.read_text(encoding="utf-8")), encoding="utf-8")


def rewrite_repo(repo_dir: Path) -> None:
    # Only the repo mode needs protobuf, which the source mirror job doesn't install.
    from google.protobuf import json_format

    sys.path.insert(0, str(Path(__file__).parent))
    import index_pb2

    for name in ("README.md", "repo.json", "index.json", "index.html"):
        rewrite_text(repo_dir / name)

    # index.pb is the gzipped protobuf form of index.json, so rebuild it from the rewritten JSON.
    index_json = repo_dir / "index.json"
    index = json_format.Parse(index_json.read_text(encoding="utf-8"), index_pb2.Index())
    (repo_dir / "index.pb").write_bytes(
        gzip.compress(index.SerializeToString(deterministic=True), mtime=0)
    )


def main() -> None:
    mode, target = sys.argv[1], Path(sys.argv[2])
    if mode == "source":
        rewrite_text(target)
    elif mode == "repo":
        rewrite_repo(target)
    else:
        sys.exit(f"unknown mode: {mode}")


if __name__ == "__main__":
    main()
