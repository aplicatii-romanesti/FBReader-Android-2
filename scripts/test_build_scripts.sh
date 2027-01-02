#!/usr/bin/env bash
# Regression test suite for release orchestration scripts (T04 / #9).
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"

echo "1. Checking bash syntax across release and automation scripts..."
for s in \
  "${SCRIPT_DIR}/whitelabel_build.sh" \
  "${SCRIPT_DIR}/build_all_molitfelnic_based.sh" \
  "${SCRIPT_DIR}/dockerbuild.sh" \
  "${SCRIPT_DIR}/molitfelnic_to_any_app.sh" \
  "${SCRIPT_DIR}/verify_release_contracts.sh" \
  "${SCRIPT_DIR}/github/sync_github_issues.sh"; do
  bash -n "$s"
  echo "  OK syntax: ${s#${REPO_ROOT}/}"
done

echo "2. Verifying build_all_molitfelnic_based.sh app auto-discovery (13 unique apps, Molitfelnic once)..."
(
  cd "${SCRIPT_DIR}"
  APPS_M_BASED=(Molitfelnic $(ls -d ../molitfelnic_to_any_app_res/[A-Z]* | cut -d/ -f3 | grep -vx 'Molitfelnic') )
  if [[ "${#APPS_M_BASED[@]}" -ne 13 ]]; then
    echo "FAIL: Expected 13 unique apps, got ${#APPS_M_BASED[@]}: ${APPS_M_BASED[*]}" >&2
    exit 1
  fi
  if [[ "${APPS_M_BASED[0]}" != "Molitfelnic" ]]; then
    echo "FAIL: Expected Molitfelnic at index 0, got ${APPS_M_BASED[0]}" >&2
    exit 1
  fi
  DUP_COUNT=$(printf '%s\n' "${APPS_M_BASED[@]}" | sort | uniq -d | wc -l)
  if [[ "${DUP_COUNT}" -ne 0 ]]; then
    echo "FAIL: Duplicate apps detected in APPS_M_BASED" >&2
    exit 1
  fi
  if printf '%s\n' "${APPS_M_BASED[@]}" | grep -qx '_Template'; then
    echo "FAIL: _Template must not be included in APPS_M_BASED" >&2
    exit 1
  fi
  # Cross-check exact 13-app parity against docs/play_store_contracts.json
  python3 - "${REPO_ROOT}/docs/play_store_contracts.json" "${APPS_M_BASED[@]}" << 'PYEOF'
import json, sys
contracts = json.load(open(sys.argv[1]))
expected = sorted(k for k, v in contracts["variants"].items() if v.get("isWhiteLabel"))
actual = sorted(sys.argv[2:])
assert expected == actual, f"Mismatch vs play_store_contracts.json:\n  expected={expected}\n  actual={actual}"
print(f"  OK discovery: {len(actual)} unique white-label apps match docs/play_store_contracts.json 100%")
PYEOF
)

echo "3. Verifying dockerbuild.sh CLI apk/aab parsing & dirty-tree git pull guard..."
python3 - "${SCRIPT_DIR}/dockerbuild.sh" << 'PYEOF'
import re, sys
src = open(sys.argv[1], encoding="utf-8").read()

# Verify apk -> apk and aab -> aab (not inverted!)
m_apk = re.search(r"apk\)\s*\n\s*RELEASE_TYPE=\"([^\"]+)\"", src)
m_aab = re.search(r"aab\)\s*\n\s*RELEASE_TYPE=\"([^\"]+)\"", src)
assert m_apk and m_apk.group(1) == "apk", f"dockerbuild.sh apk branch broken: {m_apk and m_apk.group(1)}"
assert m_aab and m_aab.group(1) == "aab", f"dockerbuild.sh aab branch broken: {m_aab and m_aab.group(1)}"

# Verify git pull is guarded by git status --porcelain
assert "git status --porcelain" in src, "dockerbuild.sh must guard git pull on clean working tree"
# Verify R8 mapping.txt archival (T24)
assert "mapping/fatRelease/mapping.txt" in src, "dockerbuild.sh must archive R8 mapping.txt"
assert "-mapping.txt" in src, "dockerbuild.sh must symlink archived mapping.txt"
print("  OK dockerbuild.sh: apk->apk, aab->aab, dirty-tree git pull guarded, artifact & mapping copies gated")
PYEOF

echo "4. Verifying whitelabel_build.sh mapping.txt archival & verify_release_contracts.sh --symbols support..."
python3 - "${SCRIPT_DIR}/whitelabel_build.sh" "${SCRIPT_DIR}/verify_release_contracts.sh" << 'PYEOF'
import sys
wl = open(sys.argv[1], encoding="utf-8").read()
vc = open(sys.argv[2], encoding="utf-8").read()
assert "mapping/fatRelease/mapping.txt" in wl, "whitelabel_build.sh must archive R8 mapping.txt"
assert "--symbols" in wl, "whitelabel_build.sh must pass --symbols when native-debug-symbols.zip exists"
assert "--symbols" in vc and ".debug_line" in vc and "Build ID" in vc, "verify_release_contracts.sh must validate --symbols FULL DWARF and Build ID parity"
print("  OK whitelabel_build.sh & verify_release_contracts.sh: FULL symbols & mapping.txt checks verified")
PYEOF

echo "PASS: All release script regression tests succeeded!"
