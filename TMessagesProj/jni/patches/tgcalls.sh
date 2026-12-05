#!/bin/bash

set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
JNI_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

apply_patch() {
    local target_dir="$1"
    local patch_file="$2"
    if patch -d "$target_dir" -p1 -R -s -f --dry-run < "$patch_file" >/dev/null 2>&1; then
        echo "Already applied: $(basename "$patch_file")"
    else
        patch -d "$target_dir" -p1 -N < "$patch_file"
    fi
}

apply_patch "$JNI_DIR/tgcalls" "$SCRIPT_DIR/tgcalls-0001-feat-custom-group-voip-audio-bitrate.patch"
apply_patch "$JNI_DIR/voip/webrtc" "$SCRIPT_DIR/webrtc-0001-feat-custom-group-voip-audio-bitrate.patch"
