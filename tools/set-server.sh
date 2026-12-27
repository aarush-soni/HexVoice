#!/usr/bin/env bash
# Usage: bash tools/set-server.sh hexvoice.yourname.workers.dev
set -u
cd "$(dirname "$0")/.." || exit 1
HOST="${1:-}"; HOST="${HOST#https://}"; HOST="${HOST%/}"
[ -n "$HOST" ] || { echo "Usage: bash tools/set-server.sh hexvoice.yourname.workers.dev"; exit 1; }
F=app/src/main/java/com/hexrush/hexvoice/ServerConfig.kt
sed -i "s#const val BASE = \".*\"#const val BASE = \"$HOST\"#" "$F"
grep -n "BASE" "$F"
echo "Checking the server..."
curl -fsS "https://$HOST/" && echo
git add -A && git commit -q -m "Set server address" && git push
echo "Pushed. The app build starts now: gh run watch"
