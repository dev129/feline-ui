#!/usr/bin/env bash
# Feline UI: turn on auto-update (run ONCE by the repo owner, e.g. in a GitHub Codespace).
#
# What it does:
#   1. makes a new update-signing key on this machine
#   2. saves the PRIVATE key + its password as encrypted GitHub Actions secrets
#      (FELINE_UPDATER_KEY, FELINE_UPDATER_KEY_PASSWORD) - they never go into the code
#   3. commits only the PUBLIC key (.github/feline-updater.pub) so the app can check updates
#   4. deletes the private key from this machine
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
REPO="dev129/feline-ui"
WORK="$(mktemp -d)"; trap 'shred -u "$WORK"/* 2>/dev/null; rm -rf "$WORK"' EXIT

if ! gh secret list -R "$REPO" >/dev/null 2>&1; then
  echo "GitHub needs you to sign in once: copy the code it shows, press Enter, paste it on the page that opens."
  unset GITHUB_TOKEN GH_TOKEN   # Codespaces' own token can't save secrets
  gh auth login -h github.com -s repo -w
fi

PASS="$(head -c 24 /dev/urandom | base64 | tr -d '=+/')"
npx -y @tauri-apps/cli@2 signer generate --ci -p "$PASS" -w "$WORK/feline.key" -f >/dev/null
gh secret set FELINE_UPDATER_KEY -R "$REPO" < "$WORK/feline.key"
printf '%s' "$PASS" | gh secret set FELINE_UPDATER_KEY_PASSWORD -R "$REPO"
cp "$WORK/feline.key.pub" .github/feline-updater.pub
git add .github/feline-updater.pub
git -c user.name="$(gh api user --jq .login)" -c user.email="$(gh api user --jq '.id|tostring')+$(gh api user --jq .login)@users.noreply.github.com" \
  commit -m "Turn on auto-update: Feline UI update public key"
git push
echo
echo "Done. Secrets saved: $(gh secret list -R "$REPO" | awk '{print $1}' | tr '\n' ' ')"
echo "Public key committed. The private key has been deleted from this machine."
