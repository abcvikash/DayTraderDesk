#!/usr/bin/env bash
set -euo pipefail

# Clones Jakeschincariol/day-trader-skill and hard-locks audited commit 3d0f4ef
# into app/src/main/python/day_trader_skill/ (preventing upstream repo drift / rug-pulls).

PINNED_COMMIT="3d0f4ef"
REPO_URL="https://github.com/Jakeschincariol/day-trader-skill.git"
DEST_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)/app/src/main/python/day_trader_skill"
TMP_DIR="$(mktemp -d)"

echo "==> Fetching Jakeschincariol/day-trader-skill at audited commit ${PINNED_COMMIT}..."
git clone --no-checkout "${REPO_URL}" "${TMP_DIR}/repo"
cd "${TMP_DIR}/repo"
git checkout "${PINNED_COMMIT}"

ACTUAL="$(git rev-parse --short=7 HEAD)"
if [[ "${ACTUAL}" != "${PINNED_COMMIT}"* ]]; then
    echo "ERROR: Commit mismatch! Expected ${PINNED_COMMIT}, got ${ACTUAL}" >&2
    exit 1
fi

rm -rf "${DEST_DIR}"
mkdir -p "${DEST_DIR}"

for mod in trader-scanner trader-news trader-entry trader-exit trader-timemachine            trader-budget trader-risk trader-broker trader-alerts trader-analyst trader-pelosi; do
    cp -R "${TMP_DIR}/repo/${mod}" "${DEST_DIR}/${mod}"
done

rm -rf "${TMP_DIR}"
echo "==> Verified & bundled all 11 Python skills (${PINNED_COMMIT}) into ${DEST_DIR}"
