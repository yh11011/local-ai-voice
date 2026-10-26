#!/usr/bin/env bash
# Reproducible AI model fetcher for Local AI Voice
# Usage:
#   ./scripts/fetch-models.sh [gemma4 | gemma4-mtp | gemma3n | all] [output_dir]
#
# Notes:
# - gemma4 / gemma4-mtp (litert-community/gemma-4-E2B-it-litert-lm) is UNGATED and requires no token.
# - gemma3n (google/gemma-3n-E2B-it-litert-lm) is gated on Hugging Face and requires HF_TOKEN.

set -euo pipefail

TARGET="${1:-gemma4}"
OUT_DIR="${2:-$(pwd)/models}"
mkdir -p "$OUT_DIR"

GEMMA3N_URL="https://huggingface.co/google/gemma-3n-E2B-it-litert-lm/resolve/ba9ca88da013b537b6ed38108be609b8db1c3a16/gemma-3n-E2B-it-int4.litertlm?download=true"
GEMMA3N_FILE="$OUT_DIR/gemma-3n-E2B-it-int4.litertlm"
GEMMA3N_SIZE=3655827456
GEMMA3N_SHA256="2ed7bc3a0026c93d5b8a4544b352d9d00cd66ff0bac3ef6a20ac3d2cba4010d6"

GEMMA4_GALLERY_URL="https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/6e5c4f1e395deb959c494953478fa5cec4b8008f/gemma-4-E2B-it.litertlm?download=true"
GEMMA4_GALLERY_FILE="$OUT_DIR/gemma-4-E2B-it.litertlm"
GEMMA4_GALLERY_SIZE=2588147712

GEMMA4_MTP_URL="https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/7fa1d78473894f7e736a21d920c3aa80f950c0db/gemma-4-E2B-it.litertlm?download=true"
GEMMA4_MTP_FILE="$OUT_DIR/gemma-4-E2B-it-mtp.litertlm"
GEMMA4_MTP_SIZE=2583085056

verify_size() {
  local file="$1"
  local expected_size="$2"
  if [[ ! -f "$file" ]]; then
    echo "[ERROR] File not found: $file" >&2
    return 1
  fi
  local actual_size
  actual_size=$(wc -c < "$file" | tr -d ' ')
  if [[ "$actual_size" != "$expected_size" ]]; then
    echo "[ERROR] Size mismatch for $file: expected $expected_size bytes, got $actual_size bytes" >&2
    return 1
  fi
  echo "[OK] Verified size: $file ($actual_size bytes)"
}

verify_sha256() {
  local file="$1"
  local expected_sha="$2"
  if command -v sha256sum >/dev/null 2>&1; then
    local actual_sha
    actual_sha=$(sha256sum "$file" | awk '{print $1}')
  elif command -v shasum >/dev/null 2>&1; then
    local actual_sha
    actual_sha=$(shasum -a 256 "$file" | awk '{print $1}')
  else
    echo "[WARN] Neither sha256sum nor shasum found; skipping SHA-256 check."
    return 0
  fi
  if [[ "$actual_sha" != "$expected_sha" ]]; then
    echo "[ERROR] SHA-256 mismatch for $file: expected $expected_sha, got $actual_sha" >&2
    return 1
  fi
  echo "[OK] Verified SHA-256: $actual_sha"
}

download_gemma4() {
  echo "==> Downloading Gemma 4 E2B (Xiaomi 15 Gallery revision, ungated, 2.41 GiB)..."
  curl -fL --retry 3 --continue-at - -o "$GEMMA4_GALLERY_FILE" "$GEMMA4_GALLERY_URL"
  verify_size "$GEMMA4_GALLERY_FILE" "$GEMMA4_GALLERY_SIZE"
}

download_gemma4_mtp() {
  echo "==> Downloading Gemma 4 E2B (Latest MTP speculative-decoding revision, ungated, 2.41 GiB)..."
  curl -fL --retry 3 --continue-at - -o "$GEMMA4_MTP_FILE" "$GEMMA4_MTP_URL"
  verify_size "$GEMMA4_MTP_FILE" "$GEMMA4_MTP_SIZE"
}

download_gemma3n() {
  if [[ -z "${HF_TOKEN:-}" ]]; then
    echo "[ERROR] HF_TOKEN environment variable is required to download google/gemma-3n-E2B-it-litert-lm (gated repo)." >&2
    echo "        1. Accept license at https://huggingface.co/google/gemma-3n-E2B-it-litert-lm" >&2
    echo "        2. Run: HF_TOKEN=hf_xxx ./scripts/fetch-models.sh gemma3n" >&2
    return 1
  fi
  echo "==> Downloading Gemma 3n E2B (M3 baseline revision, 3.40 GiB)..."
  curl -fL --retry 3 --continue-at - -H "Authorization: Bearer $HF_TOKEN" -o "$GEMMA3N_FILE" "$GEMMA3N_URL"
  verify_size "$GEMMA3N_FILE" "$GEMMA3N_SIZE"
  verify_sha256 "$GEMMA3N_FILE" "$GEMMA3N_SHA256"
}

case "$TARGET" in
  gemma4)
    download_gemma4
    ;;
  gemma4-mtp)
    download_gemma4_mtp
    ;;
  gemma3n)
    download_gemma3n
    ;;
  all)
    download_gemma4
    download_gemma4_mtp
    download_gemma3n
    ;;
  *)
    echo "Usage: $0 [gemma4 | gemma4-mtp | gemma3n | all] [output_dir]" >&2
    exit 1
    ;;
esac
