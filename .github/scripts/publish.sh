#!/usr/bin/env bash
set -euo pipefail

# 同一版本首次发布使用版本号。其余提交单独预发布，已有安装包和标签保持不变。
tag=$VERSION
flags=()
if git show-ref --verify --quiet "refs/tags/$VERSION" && [[ "$(git rev-list -1 "refs/tags/$VERSION")" != "$GITHUB_SHA" ]]; then
  tag="$VERSION-build.${GITHUB_SHA:0:12}"
  flags+=(--prerelease --latest=false)
fi
if git show-ref --verify --quiet "refs/tags/$tag"; then
  [[ "$(git rev-list -1 "refs/tags/$tag")" == "$GITHUB_SHA" ]] || exit 1
  if gh release view "$tag" >/dev/null; then
    echo "NeigeEngine $tag already published"
    exit 0
  fi
fi

files=(build/release/*.jar)
[[ ${#files[@]} == 5 ]] || { echo "Expected five release jars" >&2; exit 1; }
gh release create "$tag" "${files[@]}" --target "$GITHUB_SHA" --title "NeigeEngine $tag" \
  --generate-notes "${flags[@]}"
