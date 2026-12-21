#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python3 scripts/check_repo.py "$@"
python3 Lumo2/test/device/score.py
: "${JSON:?Point JSON to org.json 20240303. See CONTRIBUTING.md}"
export JSON="$(realpath "$JSON")"
printf '%s  %s\n' '3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed' "$JSON" | sha256sum -c -
bash Lumo2/test.sh
if [[ "${BUILD_APK:-0}" == "1" ]]; then
  bash Lumo2/build.sh
fi
