#!/usr/bin/env bash
# Creates the installation's certificates for the instance group of config/gateway/compose.yml (ADR-196): a CA of its
# own, and one key and certificate that every peer presents, for gw-1, gw-2, and gw-3, with server and client
# authentication. The key store's password comes from INSTANCE_GROUP_KEYSTORE_PASSWORD, never from the command line.
# The files go to config/gateway/certificates, which git ignores; run it again to replace them.
set -euo pipefail

: "${INSTANCE_GROUP_KEYSTORE_PASSWORD:?Set INSTANCE_GROUP_KEYSTORE_PASSWORD to the key store password}"
directory="$(cd "$(dirname "$0")/.." && pwd)/config/gateway/certificates"
mkdir -p "$directory"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

openssl req -x509 -newkey rsa:3072 -nodes -days 365 -subj "/CN=ddc instance group CA" \
    -keyout "$work/ca.key" -out "$directory/ca.pem" 2>/dev/null
openssl req -newkey rsa:3072 -nodes -subj "/CN=ddc instance group" -keyout "$work/peer.key" -out "$work/peer.csr" \
    2>/dev/null
cat > "$work/peer.ext" <<'EXT'
basicConstraints = CA:FALSE
keyUsage = digitalSignature, keyEncipherment
extendedKeyUsage = serverAuth, clientAuth
subjectAltName = DNS:gw-1, DNS:gw-2, DNS:gw-3, DNS:localhost
EXT
openssl x509 -req -in "$work/peer.csr" -CA "$directory/ca.pem" -CAkey "$work/ca.key" -CAcreateserial -days 365 \
    -extfile "$work/peer.ext" -out "$work/peer.pem" 2>/dev/null
openssl pkcs12 -export -name server -inkey "$work/peer.key" -in "$work/peer.pem" -certfile "$directory/ca.pem" \
    -passout env:INSTANCE_GROUP_KEYSTORE_PASSWORD -out "$work/peer.p12"
base64 "$work/peer.p12" > "$directory/keystore.b64"
chmod 0644 "$directory/keystore.b64" "$directory/ca.pem"
echo "Wrote $directory/keystore.b64 and $directory/ca.pem"
