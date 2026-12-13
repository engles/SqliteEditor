#!/usr/bin/env bash
set -euo pipefail

KEYSTORE_FILE="${1:-my-upload-key.jks}"
KEY_ALIAS="upload"

if [ -f "$KEYSTORE_FILE" ]; then
  echo "File '$KEYSTORE_FILE' sudah ada. Hapus atau pilih nama file lain." >&2
  exit 1
fi

read -rsp "Masukkan STORE_PASSWORD (min. 6 karakter): " STORE_PASSWORD
echo
read -rsp "Masukkan KEY_PASSWORD (Enter jika sama dengan STORE_PASSWORD): " KEY_PASSWORD
echo
if [ -z "$KEY_PASSWORD" ]; then
  KEY_PASSWORD="$STORE_PASSWORD"
fi

keytool -genkeypair -v \
  -keystore "$KEYSTORE_FILE" \
  -storetype PKCS12 \
  -alias "$KEY_ALIAS" \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -storepass "$STORE_PASSWORD" \
  -keypass "$KEY_PASSWORD" \
  -dname "CN=SQLite Studio,O=Android,C=ID"

echo
echo "Keystore berhasil dibuat: $KEYSTORE_FILE (alias: $KEY_ALIAS)"
echo "Salin nilai Base64 berikut ke GitHub Secret ANDROID_KEYSTORE_BASE64:"
echo "-------------------------------------------------------------------"
if base64 --help 2>&1 | grep -q -- "-w"; then
  base64 -w 0 "$KEYSTORE_FILE"
else
  base64 -i "$KEYSTORE_FILE" | tr -d '\n'
fi
echo
echo "-------------------------------------------------------------------"
echo "Tambahkan juga GitHub Secrets: STORE_PASSWORD dan KEY_PASSWORD."
