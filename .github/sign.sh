#!/usr/bin/env bash
# Signs an APK, but only with the key that signed the version people already have. Phones refuse any other key.
# Usage: sign.sh <unsigned.apk> <published.apk> <signed.apk>
set -euo pipefail

unsigned=$1 published=$2 signed=$3
fail() { echo "::error::$1"; exit 1; }

# The certificate of 0.11.0. It is public: every APK carries it.
expected=${EXPECTED_CERT:-a4ffd07b165ef2c5ccd914c7022a9b23ed6d80334944abf3737ae211ef4debee}
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
certificate_of() { "$tools/apksigner" verify --print-certs "$1" 2>/dev/null | sed -n 's/.*certificate SHA-256 digest: //p'; }

[ "$(certificate_of "$published")" = "$expected" ] || fail "The published APK does not have the expected certificate. Nothing was signed."
[ -n "${RELEASE_KEYSTORE_B64:-}" ] || fail "The secret RELEASE_KEYSTORE_B64 is missing."
[ -n "${RELEASE_KEYSTORE_PASSWORD:-}" ] || fail "The secret RELEASE_KEYSTORE_PASSWORD is missing."

keystore=$(mktemp)
trap 'rm -f "$keystore"' EXIT
base64 -d <<<"$(tr -d '[:space:]' <<<"$RELEASE_KEYSTORE_B64")" >"$keystore" 2>/dev/null || fail "RELEASE_KEYSTORE_B64 is not valid base64. Encode the key file again."
listing=$(keytool -list -v -keystore "$keystore" -storepass:env RELEASE_KEYSTORE_PASSWORD 2>/dev/null) ||
  fail "The key file did not open. RELEASE_KEYSTORE_PASSWORD is wrong, or RELEASE_KEYSTORE_B64 is not the whole key file."

aliases=$(sed -n 's/^Alias name: //p' <<<"$listing")
alias=${RELEASE_KEY_ALIAS:-}
if [ -z "$alias" ]; then
  if grep -qx pocketnotes <<<"$aliases"; then alias=pocketnotes
  elif [ "$(wc -l <<<"$aliases")" = 1 ] && [ -n "$aliases" ]; then alias=$aliases
  else fail "The key file holds several keys and none is called pocketnotes. Add the secret RELEASE_KEY_ALIAS with the right name."
  fi
fi

found=$(keytool -exportcert -alias "$alias" -keystore "$keystore" -storepass:env RELEASE_KEYSTORE_PASSWORD 2>/dev/null | sha256sum | cut -d' ' -f1) ||
  fail "The key file has no key with the name in RELEASE_KEY_ALIAS."
[ "$found" = "$expected" ] || fail "This is not the key that signed 0.11.0, so phones would refuse the update. Nothing was signed."

export RELEASE_KEY_PASSWORD=${RELEASE_KEY_PASSWORD:-$RELEASE_KEYSTORE_PASSWORD}
"$tools/apksigner" sign --ks "$keystore" --ks-key-alias "$alias" --ks-pass env:RELEASE_KEYSTORE_PASSWORD --key-pass env:RELEASE_KEY_PASSWORD \
  --out "$signed" "$unsigned" 2>/dev/null || fail "The key did not open. If it has a password of its own, add it as the secret RELEASE_KEY_PASSWORD."
[ "$(certificate_of "$signed")" = "$expected" ] || fail "The signed APK does not have the expected certificate."
echo "Signed with the same key as 0.11.0."
