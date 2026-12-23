#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
dir=app/src/main/assets
mkdir -p "$dir"
# Hashes from the official MediaPipe sample projects, hand and face landmark tasks.
model() {
    local name="$1" expected="$2" mirror="$3"
    local dest="$dir/$name.task"
    if [[ -f "$dest" ]] && echo "$expected  $dest" | sha256sum -c -; then return; fi
    for url in "https://storage.googleapis.com/mediapipe-models/$name/$name/float16/1/$name.task" "$mirror"; do
        if curl --fail --silent --show-error --location --proto '=https' --retry 2 --max-time 90 "$url" -o "$dest.tmp" &&
           echo "$expected  $dest.tmp" | sha256sum -c -; then
            mv "$dest.tmp" "$dest"
            return
        fi
    done
    rm -f "$dest.tmp"
    echo "Could not verify $name" >&2
    exit 1
}
model hand_landmarker fbc2a30080c3c557093b5ddfc334698132eb341044ccee322ccf8bcf3607cde1 \
    https://huggingface.co/litert-community/MediaPipe-HandLandmarker-Full/resolve/main/hand_landmarker.task
model face_landmarker 64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff \
    https://huggingface.co/litert-community/MediaPipe-FaceLandmarker/resolve/cfb66f449dc5cb9f8dada3d52174d4cdae1c9ef1/face_landmarker.task
