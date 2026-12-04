#!/usr/bin/env bash
# Descarga (o actualiza) los modelos de MediaPipe Pose Landmarker que la app incluye en sus assets.
# Uso: tools/models/download_models.sh
# Los modelos se publican con licencia Apache 2.0:
# https://ai.google.dev/edge/mediapipe/solutions/vision/pose_landmarker
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
DEST="$ROOT/app/src/main/assets/models"
BASE="https://storage.googleapis.com/mediapipe-models/pose_landmarker"
mkdir -p "$DEST"

for variant in full lite; do
  url="$BASE/pose_landmarker_${variant}/float16/latest/pose_landmarker_${variant}.task"
  out="$DEST/pose_landmarker_${variant}.task"
  echo "Descargando $variant…"
  curl -fsSL --retry 3 -o "$out.tmp" "$url"
  mv "$out.tmp" "$out"
  echo "  $(du -h "$out" | cut -f1)  $out"
done
