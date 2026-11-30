#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_DIR"

# Read photographs directly from the dedicated folder on the user's Desktop.
if command -v xdg-user-dir >/dev/null 2>&1; then
    DESKTOP_DIR="$(xdg-user-dir DESKTOP 2>/dev/null || true)"
else
    DESKTOP_DIR=""
fi
if [[ -z "$DESKTOP_DIR" || "$DESKTOP_DIR" == "$HOME" ]]; then
    DESKTOP_DIR="$HOME/Desktop"
fi

IMAGE_DIR="${CAROUSEL_IMAGE_DIR:-$DESKTOP_DIR/PhotoCarouselImages}"
IMAGE_DIR="${IMAGE_DIR/#\~/$HOME}"

# The folder is on the Desktop, never inside this project.
mkdir -p "$IMAGE_DIR" "$PROJECT_DIR/runtime"
export CAROUSEL_IMAGE_DIR="$IMAGE_DIR"
export CAROUSEL_RENDER_FILE="$PROJECT_DIR/runtime/carousel.png"

echo
echo "Reading photographs directly from your Desktop:"
echo "  $CAROUSEL_IMAGE_DIR"
echo
echo "Photographs found:"
find "$CAROUSEL_IMAGE_DIR" -type f \
    \( -iname '*.jpg' -o -iname '*.jpeg' -o -iname '*.png' \
       -o -iname '*.gif' -o -iname '*.bmp' -o -iname '*.wbmp' \) \
    -printf '  %f\n' || true

mvn -q clean compile
java -Djava.awt.headless=true -cp target/classes Main \
    "$CAROUSEL_IMAGE_DIR" "$CAROUSEL_RENDER_FILE" &
JAVA_PID=$!

cleanup() {
    kill "$JAVA_PID" 2>/dev/null || true
    wait "$JAVA_PID" 2>/dev/null || true
}
trap cleanup EXIT INT TERM

for _ in $(seq 1 100); do
    [[ -s "$CAROUSEL_RENDER_FILE" ]] && break
    if ! kill -0 "$JAVA_PID" 2>/dev/null; then
        echo "ERROR: Java renderer exited before creating the carousel image." >&2
        exit 1
    fi
    sleep 0.1
done
if [[ ! -s "$CAROUSEL_RENDER_FILE" ]]; then
    echo "ERROR: Timed out waiting for the carousel image." >&2
    exit 1
fi

LD_LIBRARY_PATH="${CAROUSEL_GTK_LIBRARY_PATH:-}${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}" \
    python3 widget/desktop_widget.py
