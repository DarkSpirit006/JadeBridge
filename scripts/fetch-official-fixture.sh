#!/usr/bin/env bash
# Fetch one server fixture from its official source and verify it before boot.
#
# Usage: fetch-official-fixture.sh <fixture> <recorded-sha256-or-empty> <dest-dir>
#   <fixture> forms (directory prefixes are ignored):
#     paper-<version>-<build>.jar    PaperMC Fill v3 (content-addressed fill-data URL)
#     folia-<version>-<build>.jar    PaperMC Fill v3
#     purpur-<version>-<build>.jar   api.purpurmc.org v2
#     mojang_<version>.jar           Mojang launchermeta version manifest
#
# Every fixture is verified against the hash its official source publishes
# (Fill sha256, Purpur md5, Mojang sha1) and, when a recorded SHA-256 is given,
# against that recorded value computed from the downloaded bytes. Emits one
# FIXTURE_CHECK line for the run log.
set -euo pipefail

fixture=${1:?fixture name required}
recorded=${2:-}
dest=${3:?destination dir required}
base=$(basename "$fixture")
mkdir -p "$dest"
out="$dest/$base"
url=""
published=""
published_algo=""

case "$base" in
  paper-* | folia-*)
    project=${base%%-*}
    stem=${base%.jar}
    build=${stem##*-}
    version=${stem#"$project"-}
    version=${version%-"$build"}
    api="https://fill.papermc.io/v3/projects/$project/versions/$version/builds/$build"
    json=$(curl -fsSL "$api")
    dl=$(jq -er '.downloads["server:default"] // .downloads.server' <<<"$json")
    url=$(jq -er '.url' <<<"$dl")
    published=$(jq -er '.checksums.sha256' <<<"$dl")
    published_algo="sha256"
    curl -fsSL "$url" -o "$out"
    ;;
  purpur-*)
    stem=${base%.jar}
    build=${stem##*-}
    version=${stem#purpur-}
    version=${version%-"$build"}
    json=$(curl -fsSL "https://api.purpurmc.org/v2/purpur/$version/$build")
    published=$(jq -er '.md5' <<<"$json")
    published_algo="md5"
    url="https://api.purpurmc.org/v2/purpur/$version/$build/download"
    curl -fsSL "$url" -o "$out"
    ;;
  mojang_*)
    version=${base#mojang_}
    version=${version%.jar}
    manifest=$(curl -fsSL "https://launchermeta.mojang.com/mc/game/version_manifest_v2.json")
    version_url=$(jq -er --arg v "$version" '.versions[] | select(.id == $v) | .url' <<<"$manifest")
    vjson=$(curl -fsSL "$version_url")
    url=$(jq -er '.downloads.server.url' <<<"$vjson")
    published=$(jq -er '.downloads.server.sha1' <<<"$vjson")
    published_algo="sha1"
    curl -fsSL "$url" -o "$out"
    ;;
  *)
    echo "Unknown fixture name: $base" >&2
    exit 1
    ;;
esac

bytes_sha256=$(sha256sum "$out" | awk '{print $1}')
case "$published_algo" in
  sha256)
    bytes_published=$bytes_sha256
    ;;
  md5)
    bytes_published=$(md5sum "$out" | awk '{print $1}')
    ;;
  sha1)
    bytes_published=$(sha1sum "$out" | awk '{print $1}')
    ;;
esac
if [ "$bytes_published" != "$published" ]; then
  echo "FIXTURE_MISMATCH $base official $published_algo=$published bytes=$bytes_published source=$url" >&2
  exit 1
fi
if [ -n "$recorded" ] && [ "$bytes_sha256" != "$recorded" ]; then
  echo "FIXTURE_MISMATCH $base recorded sha256=$recorded bytes=$bytes_sha256 source=$url" >&2
  exit 1
fi
echo "FIXTURE_CHECK name=$base source=$url published_algo=$published_algo published=$published sha256=$bytes_sha256 recorded=${recorded:-none} result=MATCH"
