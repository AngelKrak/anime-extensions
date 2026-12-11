#!/bin/bash
# Lists extensions that ProjectNox and salmanbappi publish but this repo doesn't have, minus the ones in
# .github/community-ignore.txt. Prints one Markdown line per extension, nothing when there are none.
set -euo pipefail

REPOS="nox https://github.com/ProjectNox-org/anime-fonte-extensoes.git
sb https://github.com/salmanbappi/sb-extensions-source.git"

ignore_file=".github/community-ignore.txt"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

list_sources() {
  git -C "$1" ls-tree -d --name-only HEAD src/ | xargs -I{} git -C "$1" ls-tree -d --name-only HEAD {}/ | sed 's#^src/##'
}

ls -d src/*/*/ | sed 's#^src/##; s#/$##' | sort > "$work/ours"

echo "$REPOS" | while read -r key url; do
  git clone -q --depth 1 --filter=tree:0 --no-checkout "$url" "$work/$key"
  list_sources "$work/$key" | sort | comm -23 - "$work/ours" | while read -r source; do
    grep -qx "$key:$source" "$ignore_file" && continue
    echo "- [ ] \`$source\` de [$key](${url%.git}/tree/HEAD/src/$source)"
  done
done | sort
