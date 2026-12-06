#!/usr/bin/env bash
# Builds the static update feed that Cloudflare Pages serves to the in-app
# updater, from the latest GitHub Release of this repository:
#
#   <out>/latest.json      the GitHub "latest release" shape (tag_name, name,
#                          body, assets[].browser_download_url/size/digest),
#                          so the app parses the mirror and GitHub alike
#   <out>/apk/<name>.apk   the release APK, when it fits Pages' 25 MiB file
#                          limit; otherwise latest.json links to GitHub
#
# Usage: build-update-feed.sh <out-dir> [expected-tag]
#   <out-dir> must not exist yet, or be empty.
#   With [expected-tag], waits for that tag to become the latest release, as
#   the API can lag a few seconds behind release creation.
# Env: GITHUB_REPOSITORY (owner/repo), FEED_BASE_URL (e.g.
#      https://oneasmr.pages.dev), GH_TOKEN for the gh CLI.
set -euo pipefail

OUT="${1:?usage: build-update-feed.sh <out-dir> [expected-tag]}"
EXPECTED_TAG="${2:-}"
: "${GITHUB_REPOSITORY:?GITHUB_REPOSITORY is required (owner/repo)}"
: "${FEED_BASE_URL:?FEED_BASE_URL is required (e.g. https://oneasmr.pages.dev)}"
FEED_BASE_URL="${FEED_BASE_URL%/}"
PAGES_MAX_BYTES=$((25 * 1024 * 1024))

if [ -e "$OUT" ] && [ -n "$(ls -A "$OUT")" ]; then
  echo "::error::Output directory is not empty: $OUT" >&2
  exit 1
fi

attempt=1
while true; do
  release="$(gh api "repos/${GITHUB_REPOSITORY}/releases/latest")"
  tag="$(jq -r '.tag_name' <<<"$release")"
  if [ -z "$EXPECTED_TAG" ] || [ "$tag" = "$EXPECTED_TAG" ]; then
    break
  fi
  if [ "$attempt" -ge 6 ]; then
    echo "::error::Latest release is ${tag}, expected ${EXPECTED_TAG}" >&2
    exit 1
  fi
  echo "Latest release is still ${tag}; waiting for ${EXPECTED_TAG}..."
  attempt=$((attempt + 1))
  sleep 10
done

asset="$(jq -c '[.assets[] | select(.name | endswith(".apk"))][0] // empty' <<<"$release")"
if [ -z "$asset" ]; then
  echo "::error::Release ${tag} has no APK asset" >&2
  exit 1
fi
apk_name="$(jq -r '.name' <<<"$asset")"
github_url="$(jq -r '.browser_download_url' <<<"$asset")"
github_digest="$(jq -r '.digest // empty' <<<"$asset")"

download_dir="$(mktemp -d)"
trap 'rm -rf "$download_dir"' EXIT
gh release download "$tag" --repo "$GITHUB_REPOSITORY" --pattern "$apk_name" --dir "$download_dir"
apk="${download_dir}/${apk_name}"

size="$(wc -c <"$apk" | tr -d ' ')"
if command -v sha256sum >/dev/null 2>&1; then
  sha="$(sha256sum "$apk" | cut -d' ' -f1)"
else
  sha="$(shasum -a 256 "$apk" | cut -d' ' -f1)"
fi
if [ -n "$github_digest" ] && [ "$github_digest" != "sha256:${sha}" ]; then
  echo "::error::Downloaded ${apk_name} does not match GitHub's digest ${github_digest}" >&2
  exit 1
fi

mkdir -p "$OUT"
if [ "$size" -le "$PAGES_MAX_BYTES" ]; then
  mkdir -p "${OUT}/apk"
  cp "$apk" "${OUT}/apk/${apk_name}"
  download_url="${FEED_BASE_URL}/apk/${apk_name}"
else
  echo "::warning::${apk_name} is ${size} bytes, over the 25 MiB Pages file limit; latest.json links to GitHub instead"
  download_url="$github_url"
fi

jq --arg name "$apk_name" --arg url "$download_url" --argjson size "$size" --arg digest "sha256:${sha}" '{
  tag_name, name, body, html_url, published_at,
  assets: [{name: $name, browser_download_url: $url, size: $size, digest: $digest}]
}' <<<"$release" >"${OUT}/latest.json"

echo "Update feed for ${tag}: ${download_url} (${size} bytes, sha256 ${sha})"
