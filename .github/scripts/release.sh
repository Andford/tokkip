#!/usr/bin/env bash
# Publishes one app's release when its version has no tag yet:
#   release.sh <tag prefix> <version> <title> <path the notes come from> <files…>
# e.g. release.sh tokkip-v 2.12.1 "Tokkip 2.12.1" android/app out/Tokkip-2.12.1.apk
# Tags are <prefix><version> (tokkip-v2.12.1); the apps and tokkip.loperstack.com
# read them to know what's new. Needs GH_TOKEN with contents: write.
set -euo pipefail
prefix=$1 version=$2 title=$3 scope=$4
shift 4
tag="${prefix}${version}"
if gh release view "$tag" >/dev/null 2>&1; then
  echo "$tag ya está publicado."
  exit 0
fi
# What changed: the commits that touched this app since its last release.
last=$(git tag --list "${prefix}*" --sort=-v:refname | head -1 || true)
range=${last:+$last..HEAD}
root=$(git rev-parse --show-toplevel)
notes=$(git -C "$root" log ${range:-HEAD~30..HEAD} --no-merges --format='- %s' -- $scope | grep -viE '^- (build|ci|chore|test)(\(|:)' | head -20 || true)
[ -n "$notes" ] || notes="- Mejoras y arreglos."
gh release create "$tag" "$@" --title "$title" --notes "$notes" --target "$GITHUB_SHA" --latest=false
echo "::notice::Publicado $title"
