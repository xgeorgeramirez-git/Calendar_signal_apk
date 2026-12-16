#!/usr/bin/env bash
# Runs after the tests. The signing credentials are never passed to Gradle.
set -euo pipefail
umask 077
: "${CALENDAR_SIGNING_PASSWORD:?Missing CALENDAR_SIGNING_PASSWORD}"
# Ключ и отпечаток: из секретов/переменных GitHub, иначе из android/signing
# (зашифрованный PEM в репозитории, пароль только в Repository secret).
key_dir="$(dirname "$0")/signing"
if [ -z "${CALENDAR_CERT_SHA256:-}" ] && [ -f "$key_dir/calendar-cert.sha256" ]; then
  CALENDAR_CERT_SHA256=$(cat "$key_dir/calendar-cert.sha256")
fi
: "${CALENDAR_CERT_SHA256:?Missing CALENDAR_CERT_SHA256}"
expected=$(printf '%s' "$CALENDAR_CERT_SHA256" | tr -d ':[:space:]' | tr A-F a-f)
[[ "$expected" =~ ^[0-9a-f]{64}$ ]] || { echo 'Invalid certificate fingerprint'; exit 1; }
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
if [ -n "${CALENDAR_SIGNING_PEM_B64:-}" ]; then
  printf '%s' "$CALENDAR_SIGNING_PEM_B64" | base64 --decode > "$work/input.pem"
elif [ -f "$key_dir/calendar-signing.pem" ]; then
  cp "$key_dir/calendar-signing.pem" "$work/input.pem"
else
  echo 'Missing signing key: neither CALENDAR_SIGNING_PEM_B64 nor android/signing/calendar-signing.pem'; exit 1
fi
grep -q 'BEGIN ENCRYPTED PRIVATE KEY' "$work/input.pem" || { echo 'Signing key must be encrypted'; exit 1; }
unset CALENDAR_SIGNING_PEM_B64
actual=$(openssl x509 -in "$work/input.pem" -outform DER | sha256sum | cut -d' ' -f1)
[[ "$expected" = "$actual" ]] || { echo 'Certificate fingerprint mismatch'; exit 1; }
openssl pkcs12 -export -in "$work/input.pem" -inkey "$work/input.pem" -name calendar \
  -passin env:CALENDAR_SIGNING_PASSWORD -passout env:CALENDAR_SIGNING_PASSWORD -out "$work/sign.p12"
tools="$ANDROID_HOME/build-tools/35.0.0"
src=android/app/build/outputs/apk/release/app-release.apk
"$tools/aapt" dump badging "$src" > "$work/info"
grep -q "^package: name='ru.dharma.calendar' " "$work/info"
if grep -q 'application-debuggable' "$work/info"; then exit 1; fi
version=$(sed -n "s/^package: .*versionName='\\([^']*\\)'.*/\\1/p" "$work/info")
[[ "$version" =~ ^[A-Za-z0-9._-]+$ ]]
"$tools/apksigner" sign --ks "$work/sign.p12" --ks-type PKCS12 --ks-key-alias calendar \
  --ks-pass env:CALENDAR_SIGNING_PASSWORD --key-pass env:CALENDAR_SIGNING_PASSWORD \
  --out "$work/release.apk" "$src"
unset CALENDAR_SIGNING_PASSWORD
"$tools/apksigner" verify --verbose --print-certs "$work/release.apk" > "$work/report"
grep -Fqx "Signer #1 certificate SHA-256 digest: $expected" "$work/report"
[[ $(grep -c '^Signer #[0-9]* certificate SHA-256 digest:' "$work/report") = 1 ]]
mkdir -p deliverables
cp "$work/release.apk" "deliverables/calendar-$version.apk"
cp "$work/report" deliverables/verification.txt
(cd deliverables && sha256sum *.apk | tee SHA256SUMS.txt)
