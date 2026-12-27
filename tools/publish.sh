#!/usr/bin/env bash
# Creates the signing key, the public GitHub repo "HexVoice", stores the key
# in GitHub secrets and pushes. Run once, from Termux.
set -u
cd "$(dirname "$0")/.." || exit 1
command -v gh >/dev/null || { echo "Install gh: pkg install gh"; exit 1; }
command -v keytool >/dev/null || { echo "Install Java: pkg install openjdk-17"; exit 1; }
gh auth status >/dev/null 2>&1 || gh auth login
gh auth setup-git >/dev/null 2>&1

LOGIN=$(gh api user -q .login) || { echo "Could not read your GitHub login."; exit 1; }
echo "GitHub account: $LOGIN"
sed -i "s#aarush-soni/HexVoice#$LOGIN/HexVoice#g" \
  app/src/main/java/com/hexrush/hexvoice/Updater.kt README.md

if grep -q YOUR_EMAIL PRIVACY.md; then
  printf "Contact email for the privacy page: "
  read -r EMAIL
  [ -n "$EMAIL" ] && sed -i "s/YOUR_EMAIL/$EMAIL/g" PRIVACY.md
fi

KDIR="$HOME/hexvoice-keys"
KS="$KDIR/hexvoice-release.jks"
PWF="$KDIR/password.txt"
mkdir -p "$KDIR"; chmod 700 "$KDIR"
if [ ! -f "$KS" ]; then
  head -c 48 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 28 > "$PWF"
  chmod 600 "$PWF"
  echo "Creating the signing key..."
  keytool -genkeypair -keystore "$KS" -storetype PKCS12 -alias hexvoice \
    -keyalg RSA -keysize 4096 -validity 36500 \
    -storepass "$(cat "$PWF")" -keypass "$(cat "$PWF")" \
    -dname "CN=HexVoice, O=Hexeck, C=IN" || exit 1
  chmod 600 "$KS"
fi
echo "BACK UP $KDIR somewhere private (NOT on GitHub). Losing it means no more updates."

[ -d .git ] || git init -q -b main
git config user.name  >/dev/null || git config user.name  "$LOGIN"
git config user.email >/dev/null || git config user.email "$LOGIN@users.noreply.github.com"
git add -A
git commit -q -m "HexVoice 0.1.0" || true

if ! gh repo view "$LOGIN/HexVoice" >/dev/null 2>&1; then
  gh repo create HexVoice --public --source=. --remote=origin \
    --description "Free voice chat for gaming with friends" || exit 1
fi
git remote get-url origin >/dev/null 2>&1 || git remote add origin "https://github.com/$LOGIN/HexVoice.git"

base64 -w0 "$KS" | gh secret set KEYSTORE_B64 --repo "$LOGIN/HexVoice" || exit 1
gh secret set KEYSTORE_PASSWORD --repo "$LOGIN/HexVoice" < "$PWF" || exit 1
git push -u origin main || exit 1
echo "Pushed. Next: bash tools/secrets.sh"
