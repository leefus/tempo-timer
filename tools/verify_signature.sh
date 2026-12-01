#!/usr/bin/env bash
# Checks an APK is signed with the Tempo Timer release key (so it installs over earlier versions).
#   tools/verify_signature.sh dist/TempoTimer-X.Y.apk
set -euo pipefail
EXPECTED="5ac8b0d91071cb85403bb491bcc342fac95b69c0cff1814d51a073313b922904"
APKSIGNER=$(ls "${ANDROID_HOME:-/opt/android-sdk}"/build-tools/*/apksigner | tail -1)
actual=$("$APKSIGNER" verify --print-certs "$1" 2>/dev/null | grep -m1 'SHA-256' | awk '{print $NF}')
if [ "$actual" = "$EXPECTED" ]; then echo "OK: $1 is signed with the Tempo Timer release key"
else echo "WRONG KEY: $1 has certificate ${actual:-<unsigned>}, expected $EXPECTED" >&2; exit 1; fi
