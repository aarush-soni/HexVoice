#!/usr/bin/env bash
# Stores your Cloudflare details as GitHub secrets, deploys the server,
# then puts the server address into the app. Run it ALONE (it asks questions).
set -u
cd "$(dirname "$0")/.." || exit 1
LOGIN=$(gh api user -q .login) || exit 1
REPO="$LOGIN/HexVoice"
ask() { # name, prompt
  printf "%s: " "$2"
  read -rs V; echo
  [ -n "$V" ] || { echo "Empty. Stopping."; exit 1; }
  printf %s "$V" | gh secret set "$1" --repo "$REPO" || exit 1
}
ask CLOUDFLARE_API_TOKEN  "Cloudflare API token (Edit Cloudflare Workers)"
ask CLOUDFLARE_ACCOUNT_ID "Cloudflare Account ID"
printf "Relay service: 1 = Cloudflare, 2 = Metered app+API key, 3 = Metered username+password: "
read -r CH
if [ "$CH" = "3" ]; then
  ask METERED_USER "Metered credential username"
  ask METERED_PASS "Metered credential password"
elif [ "$CH" = "2" ]; then
  ask METERED_APP     "Metered app name (the part before .metered.live)"
  ask METERED_API_KEY "Metered API key"
else
  ask TURN_KEY_ID     "TURN key ID"
  ask TURN_KEY_SECRET "TURN key secret"
fi

echo "Deploying the server..."
gh workflow run server.yml --repo "$REPO" || exit 1
sleep 10
ID=$(gh run list --repo "$REPO" --workflow=server.yml -L1 --json databaseId -q '.[0].databaseId')
gh run watch "$ID" --repo "$REPO" --exit-status || { echo "Server deploy failed. Run: gh run view $ID --log-failed | tail -40"; exit 1; }
HOST=$(gh run view "$ID" --repo "$REPO" --log | grep -o 'https://hexvoice[A-Za-z0-9.-]*workers\.dev' | head -1 | sed 's#https://##')
if [ -z "$HOST" ]; then
  echo "Could not find the server address in the log."
  echo "Run: bash tools/set-server.sh hexvoice.YOURNAME.workers.dev"
  exit 1
fi
bash tools/set-server.sh "$HOST"
