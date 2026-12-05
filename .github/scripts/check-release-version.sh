#!/usr/bin/env bash
# Refuses to release a version that already belongs to another commit.
#
# Usage: check-release-version.sh <version>
#
# publish.yml releases the version= of gradle.properties on every push to version/* (Maven
# artifacts, GitHub release v<version>, image tags). Without this check a push that forgets to
# raise the version would replace the release assets and the image of an already shipped version.
#
# - The tag v<version> may not exist yet, or must point at the commit being built (a re-run of
#   the same commit, or the push of the tag the release created).
# - On a tag push the tag must equal v<version> and the commit must be on a version/* branch.
#
# Needs the full history and the tags (actions/checkout with fetch-depth: 0). Reads GITHUB_SHA,
# GITHUB_REF and GITHUB_REF_NAME.
set -euo pipefail

version="${1:?usage: check-release-version.sh <version>}"
tag="v$version"
sha="${GITHUB_SHA:?GITHUB_SHA is not set}"
ref="${GITHUB_REF:-}"

fail() {
  echo "::error::$1"
  exit 1
}

if existing="$(git rev-parse -q --verify "refs/tags/$tag^{commit}")"; then
  if [[ "$existing" != "$sha" ]]; then
    fail "$tag already exists at $existing, this is $sha. Raise version= in gradle.properties."
  fi
fi

if [[ "$ref" == refs/tags/* ]]; then
  if [[ "${GITHUB_REF_NAME:-}" != "$tag" ]]; then
    fail "tag ${GITHUB_REF_NAME:-?} does not match the project version $tag"
  fi

  on_version_branch=false
  while read -r branch; do
    [[ -z "$branch" ]] && continue
    if git merge-base --is-ancestor "$sha" "$branch"; then
      on_version_branch=true
      break
    fi
  done < <(git for-each-ref --format='%(refname)' refs/remotes/origin/version/)

  if [[ "$on_version_branch" != true ]]; then
    fail "$sha is not on a version/* branch; releases come from version/* only"
  fi
fi

echo "Releasing $tag from $sha"
