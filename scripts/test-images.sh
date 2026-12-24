#!/usr/bin/env bash
# Official MediaPipe test fixtures, for the instrumentation APK only.
# Matches google-ai-edge/mediapipe/third_party/external_files.bzl
set -euo pipefail
cd "$(dirname "$0")/.."
dir=app/src/androidTest/assets
mkdir -p "$dir"
fixture() {
  local dest="$dir/$1.jpg"
  for path in "tasks/testdata/vision/$1.jpg?generation=$2" "$1.jpg"; do
    if curl --proto '=https' -fLsS --retry 2 --max-time 45 "https://storage.googleapis.com/mediapipe-assets/$path" -o "$dest.tmp" &&
       echo "$3  $dest.tmp" | sha256sum -c -; then
       mv "$dest.tmp" "$dest"
       return
    fi
  done
  rm -f "$dest.tmp"
  exit 1
}
fixture fist 1782184710240231 43fa1cabf3f90d574accc9a56986e2ee48638ce59fc65af1846487f73bb2ef24
fixture victory 1782185383577587 84cb8853e3df614e0cb5c93a25e3e2f38ea5e4f92fd428ee7d867ed3479d5764
fixture portrait 1782185108020964 a6f11efaa834706db23f275b6115058fa87fc7f14362681e6abe14e82749de3e
fixture pointing_up 1782185079090086 ecf8ca2611d08fa25948a4fc10710af9120e88243a54da6356bacea17ff3e36e
