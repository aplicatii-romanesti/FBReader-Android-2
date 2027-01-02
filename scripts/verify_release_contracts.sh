#!/usr/bin/env bash
# Binary APK Play Store Contract Verifier (ADR-0009)
# Verifies applicationId, exported MAIN/LAUNCHER component FQN, BookSearchHintProvider authority,
# zero forbidden permissions, 64-bit-only ABIs, and 16 KB ELF + ZIP alignment against docs/play_store_contracts.json.
#
# Usage:
#   bash scripts/verify_release_contracts.sh <VariantName> <PathToApk> [--allow-32bit] [--allow-legacy-post-notifications] [--check-repo-hygiene] [--symbols <native-debug-symbols.zip>]

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"

exec python3 - "${REPO_ROOT}" "$@" << 'PYEOF'
import glob
import json
import os
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

repo_root = Path(sys.argv[1])
args = sys.argv[2:]

allow_32bit = False
allow_legacy_post_notif = False
check_repo_hygiene = False
symbols_zip_str = None
positional = []

i = 0
while i < len(args):
    a = args[i]
    if a == "--allow-32bit":
        allow_32bit = True
        i += 1
    elif a == "--allow-legacy-post-notifications":
        allow_legacy_post_notif = True
        i += 1
    elif a == "--check-repo-hygiene":
        check_repo_hygiene = True
        i += 1
    elif a == "--symbols":
        if i + 1 >= len(args):
            print("FAIL: --symbols requires a path argument", file=sys.stderr)
            sys.exit(2)
        symbols_zip_str = args[i + 1]
        i += 2
    elif a.startswith("--symbols="):
        symbols_zip_str = a.split("=", 1)[1]
        i += 1
    elif a.startswith("--"):
        print(f"FAIL: Unknown option '{a}'", file=sys.stderr)
        sys.exit(2)
    else:
        positional.append(a)
        i += 1

if len(positional) < 2:
    print("Usage: bash scripts/verify_release_contracts.sh <VariantName> <PathToApk> [--allow-32bit] [--allow-legacy-post-notifications] [--check-repo-hygiene] [--symbols <zip>]", file=sys.stderr)
    sys.exit(2)

variant_name, apk_path_str = positional[0], positional[1]
apk_path = Path(apk_path_str)
if not apk_path.is_file():
    print(f"FAIL: APK not found: {apk_path}", file=sys.stderr)
    sys.exit(1)

contracts = json.loads((repo_root / "docs" / "play_store_contracts.json").read_text(encoding="utf-8"))
if variant_name not in contracts["variants"]:
    print(f"FAIL: Unknown variant '{variant_name}'. Known: {', '.join(sorted(contracts['variants']))}", file=sys.stderr)
    sys.exit(2)

expected = contracts["variants"][variant_name]
failures = []


def find_aapt2():
    candidates = []
    for env_var in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        sdk = os.environ.get(env_var)
        if sdk:
            candidates.extend(sorted(glob.glob(os.path.join(sdk, "build-tools", "*", "aapt2")), reverse=True))
    home_sdk = Path.home() / "Android" / "Sdk" / "build-tools"
    if home_sdk.is_dir():
        candidates.extend(sorted(glob.glob(str(home_sdk / "*" / "aapt2")), reverse=True))
    for c in candidates:
        if os.access(c, os.X_OK):
            return c
    raise RuntimeError("Could not locate Android SDK aapt2 binary")


aapt2 = find_aapt2()


def run_cmd(cmd):
    res = subprocess.run(cmd, capture_output=True, text=True)
    if res.returncode != 0:
        raise RuntimeError(f"Command failed: {' '.join(cmd)}\n{res.stderr}")
    return res.stdout


# 1. Inspect badging (applicationId, versionCode) and xmltree (MAIN/LAUNCHER activity or activity-alias)
badging = run_cmd([aapt2, "dump", "badging", str(apk_path)])
pkg_m = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", badging)
if not pkg_m:
    failures.append("Could not parse package badging from aapt2")
else:
    actual_pkg, actual_vc, actual_vn = pkg_m.group(1), int(pkg_m.group(2)), pkg_m.group(3)
    if actual_pkg != expected["applicationId"]:
        failures.append(f"applicationId mismatch: expected '{expected['applicationId']}', got '{actual_pkg}'")
    print(f"  package={actual_pkg} versionCode={actual_vc} versionName={actual_vn}")

xmltree = run_cmd([aapt2, "dump", "xmltree", str(apk_path), "--file", "AndroidManifest.xml"])

# Parse both <activity> and <activity-alias> blocks (aapt2 dump badging omits <activity-alias> when targetActivity is exported=false)
component_blocks = re.findall(
    r"(E: (?:activity|activity-alias)\b.*?)(?=\n\s*E: (?:activity|activity-alias|service|receiver|provider|uses-library)\b|\Z)",
    xmltree,
    flags=re.S,
)
declared_activities = set()
manifest_launchers = []
for blk in component_blocks:
    is_alias = blk.startswith("E: activity-alias")
    name_m = re.search(r'android:name\([^)]*\)="([^"]+)"', blk)
    if not name_m:
        continue
    comp_name = name_m.group(1)
    if not is_alias:
        declared_activities.add(comp_name)
    if (
        '"android.intent.action.MAIN"' in blk
        and '"android.intent.category.LAUNCHER"' in blk
        and not re.search(r"android:enabled\([^)]*\)=false\b", blk)
    ):
        if not re.search(r"android:exported\([^)]*\)=true\b", blk):
            failures.append(f"Launcher component '{comp_name}' must declare android:exported=\"true\"")
        if is_alias:
            target_m = re.search(r'android:targetActivity\([^)]*\)="([^"]+)"', blk)
            if not target_m or target_m.group(1) not in declared_activities:
                failures.append(f"Launcher activity-alias '{comp_name}' has missing/undeclared targetActivity")
        manifest_launchers.append(comp_name)

if manifest_launchers != [expected["launcherActivity"]]:
    failures.append(f"launchable-activity mismatch: expected [{expected['launcherActivity']}], got {manifest_launchers}")
else:
    print(f"  launchable-activity={manifest_launchers[0]} (EXACT MATCH)")

# 2. Inspect permissions
perms_out = run_cmd([aapt2, "dump", "permissions", str(apk_path)])
declared_perms = set(re.findall(r"uses-permission: name='([^']+)'", perms_out))
if expected.get("isWhiteLabel", True):
    forbidden = set(contracts["whitelabelForbiddenPermissions"])
    if allow_legacy_post_notif:
        forbidden.discard("android.permission.POST_NOTIFICATIONS")
    leaked = sorted(declared_perms & forbidden)
    if leaked:
        failures.append(f"Forbidden permissions present in white-label APK: {leaked}")
    else:
        print(f"  permissions={sorted(declared_perms)} (zero forbidden permissions)")

# 3. Inspect AndroidManifest.xml XML tree for BookSearchHintProvider authority, intentActionPrefix, & FileProvider
if expected["searchAuthority"] not in xmltree:
    failures.append(f"Missing expected BookSearchHintProvider authority '{expected['searchAuthority']}' in AndroidManifest.xml")
else:
    print(f"  searchAuthority={expected['searchAuthority']} (FOUND)")

if f'{expected["intentActionPrefix"]}.VIEW' not in xmltree:
    failures.append(f"Missing expected intent action '{expected['intentActionPrefix']}.VIEW' in AndroidManifest.xml")
else:
    print(f"  intentActionPrefix={expected['intentActionPrefix']} (FOUND)")

# Verify FileProvider is registered with ${applicationId}.fileprovider and exported="false" (ADR-0004, T05)
expected_fp = f"{expected['applicationId']}.fileprovider"
provider_blocks = re.findall(r"(E: provider\b.*?)(?=\n\s*E: (?:activity|activity-alias|service|receiver|provider|uses-library)\b|\Z)", xmltree, flags=re.S)
fp_block = next((b for b in provider_blocks if "androidx.core.content.FileProvider" in b), None)
if fp_block is None:
    failures.append("Missing required androidx.core.content.FileProvider declaration in AndroidManifest.xml")
else:
    if expected_fp not in fp_block:
        failures.append(f"FileProvider registered without expected authority '{expected_fp}'")
    if not re.search(r"android:exported\([^)]*\)=false\b", fp_block):
        failures.append("FileProvider must declare android:exported=\"false\"")
    else:
        print(f"  fileProvider={expected_fp} (exported=false)")

# Verify exported fbreader-action:// scheme has been removed (ADR-0004, T06)
if "fbreader-action" in xmltree:
    failures.append("Forbidden exported 'fbreader-action' scheme found in AndroidManifest.xml")
else:
    print("  fbreader-action scheme=ABSENT (hardened)")

# 4. Inspect native .so ABIs, 16 KB ELF PT_LOAD alignment, and 16 KB ZIP offset alignment
required_align = contracts["requiredElfPageAlignmentBytes"]
required_64 = set(contracts["requiredAbis64BitOnly"])
forbidden_32 = set(contracts["forbiddenAbisOnSdk36Plus"])


def check_elf64_alignment(data: bytes, name: str):
    if len(data) < 64 or data[:4] != b"\x7fELF":
        failures.append(f"{name}: invalid ELF header")
        return
    ei_class = data[4]
    if ei_class != 2:  # ELFCLASS64
        failures.append(f"{name}: expected 64-bit ELF (ELFCLASS64), got class={ei_class}")
        return
    e_phoff = struct.unpack_from("<Q", data, 32)[0]
    e_phentsize = struct.unpack_from("<H", data, 54)[0]
    e_phnum = struct.unpack_from("<H", data, 56)[0]
    load_count = 0
    for i in range(e_phnum):
        off = e_phoff + i * e_phentsize
        p_type, _p_flags, p_offset, p_vaddr, _p_paddr, _p_filesz, _p_memsz, p_align = struct.unpack_from("<IIQQQQQQ", data, off)
        if p_type == 1:  # PT_LOAD
            load_count += 1
            if p_align < required_align:
                failures.append(f"{name}: PT_LOAD #{i} p_align={hex(p_align)} < {hex(required_align)}")
            if (p_vaddr - p_offset) % required_align != 0:
                failures.append(f"{name}: PT_LOAD #{i} (vaddr-offset) not 16KB aligned")
    if load_count == 0:
        failures.append(f"{name}: zero PT_LOAD segments found")


with zipfile.ZipFile(apk_path, "r") as zf:
    found_abis = set()
    so_entries = [zi for zi in zf.infolist() if zi.filename.startswith("lib/") and zi.filename.endswith(".so")]
    for zi in so_entries:
        parts = zi.filename.split("/")
        if len(parts) < 3:
            continue
        abi = parts[1]
        found_abis.add(abi)
        if abi in required_64:
            # Verify uncompressed STORED + 16KB ZIP data offset
            if zi.compress_type == zipfile.ZIP_STORED:
                with open(apk_path, "rb") as raw_apk:
                    raw_apk.seek(zi.header_offset)
                    lhdr = raw_apk.read(30)
                    fname_len, extra_len = struct.unpack_from("<HH", lhdr, 26)
                    data_offset = zi.header_offset + 30 + fname_len + extra_len
                if data_offset % required_align != 0:
                    failures.append(f"{zi.filename}: uncompressed ZIP data_offset={hex(data_offset)} is NOT 16KB aligned")
            check_elf64_alignment(zf.read(zi.filename), zi.filename)

    missing_64 = sorted(required_64 - found_abis)
    if missing_64:
        failures.append(f"Missing required 64-bit ABIs: {missing_64}")
    if not allow_32bit:
        leaked_32 = sorted(found_abis & forbidden_32)
        if leaked_32:
            failures.append(f"Forbidden 32-bit ABIs present in APK: {leaked_32}")
    expected_so_names = {"libLineBreak-v2.so", "libNativeFormats-v4.so"}
    retired_so_names = {"libDeflatingDecompressor-v3.so"}
    readelf_bin = shutil.which("readelf")
    apk_build_ids = {}
    for abi in sorted(required_64 & found_abis):
        abi_sos = {zi.filename.split("/")[-1] for zi in so_entries if zi.filename.startswith(f"lib/{abi}/")}
        leaked_retired = sorted(abi_sos & retired_so_names)
        if leaked_retired:
            failures.append(f"Retired native library still packaged in {abi}: {leaked_retired}")
        missing_expected = sorted(expected_so_names - abi_sos)
        if missing_expected:
            failures.append(f"Missing expected native library in {abi}: {missing_expected}")
        if readelf_bin:
            for so_name, required_syms, forbidden_syms in [
                (
                    "libNativeFormats-v4.so",
                    ["JNI_OnLoad", "Java_org_geometerplus_fbreader_formats_NativeFormatPlugin_readModelNative"],
                    ["XML_Parse"],
                ),
                (
                    "libLineBreak-v2.so",
                    ["Java_org_vimgadgets_linebreak_LineBreaker_setLineBreaksForCharArray"],
                    ["set_linebreaks_utf16"],
                ),
            ]:
                if so_name not in abi_sos:
                    continue
                with tempfile.NamedTemporaryFile(suffix=".so") as tmp_so:
                    tmp_so.write(zf.read(f"lib/{abi}/{so_name}"))
                    tmp_so.flush()
                    dynsym = run_cmd([readelf_bin, "-Ws", "--dyn-syms", tmp_so.name])
                    notes = run_cmd([readelf_bin, "-n", tmp_so.name])
                    bid_m = re.search(r"Build ID:\s*([0-9a-fA-F]+)", notes)
                    if bid_m:
                        apk_build_ids[(abi, so_name)] = bid_m.group(1).lower()
                exported = set()
                for line in dynsym.splitlines():
                    cols = line.split()
                    if len(cols) >= 8 and cols[4] in ("GLOBAL", "WEAK") and cols[6] != "UND":
                        exported.add(cols[7].split("@")[0])
                for sym in required_syms:
                    if sym not in exported:
                        failures.append(f"{abi}/{so_name}: required JNI symbol '{sym}' missing from .dynsym")
                for sym in forbidden_syms:
                    if sym in exported:
                        failures.append(f"{abi}/{so_name}: internal symbol '{sym}' leaked into .dynsym (check -fvisibility=hidden)")
    print(f"  native ABIs={sorted(found_abis)} (64-bit ELF, 16KB alignment & .dynsym visibility checked on {sum(1 for z in so_entries if z.filename.split('/')[1] in required_64)} libs)")

# 4b. Optional FULL native debug symbols verification (T24 / F-OBS-01)
if symbols_zip_str is not None:
    symbols_zip_path = Path(symbols_zip_str)
    if not symbols_zip_path.is_file():
        failures.append(f"Native debug symbols archive not found: {symbols_zip_path}")
    else:
        with zipfile.ZipFile(symbols_zip_path, "r") as szf:
            sym_entries = [zi for zi in szf.infolist() if not zi.is_dir()]
            sym_abis = set()
            sym_by_abi_so = {}
            for zi in sym_entries:
                parts = zi.filename.split("/")
                if len(parts) < 2:
                    continue
                abi = parts[0]
                fname = parts[-1]
                sym_abis.add(abi)
                base_so = fname
                for suffix in (".dbg", ".sym"):
                    if base_so.endswith(suffix):
                        base_so = base_so[:-len(suffix)]
                        break
                sym_by_abi_so[(abi, base_so)] = zi.filename
            leaked_sym_32 = sorted(sym_abis & forbidden_32)
            if leaked_sym_32:
                failures.append(f"Forbidden 32-bit ABIs present in native-debug-symbols.zip: {leaked_sym_32}")
            missing_sym_64 = sorted(required_64 - sym_abis)
            if missing_sym_64:
                failures.append(f"Missing required 64-bit ABIs in native-debug-symbols.zip: {missing_sym_64}")
            for abi in sorted(required_64):
                for retired in sorted(retired_so_names):
                    if (abi, retired) in sym_by_abi_so:
                        failures.append(f"Retired native library symbol still in symbols zip: {sym_by_abi_so[(abi, retired)]}")
                for so_name in sorted(expected_so_names):
                    sym_entry_name = sym_by_abi_so.get((abi, so_name))
                    if not sym_entry_name:
                        failures.append(f"Missing debug symbol file for {abi}/{so_name} in {symbols_zip_path.name}")
                        continue
                    if readelf_bin:
                        with tempfile.NamedTemporaryFile(suffix=".dbg") as tmp_sym:
                            tmp_sym.write(szf.read(sym_entry_name))
                            tmp_sym.flush()
                            sec_hdrs = run_cmd([readelf_bin, "-SW", tmp_sym.name])
                            for req_sec in (".symtab", ".debug_line", ".debug_info"):
                                if req_sec not in sec_hdrs:
                                    failures.append(f"{sym_entry_name}: missing DWARF/symbol section '{req_sec}' (verify debugSymbolLevel = 'FULL')")
                            sym_notes = run_cmd([readelf_bin, "-n", tmp_sym.name])
                            sym_bid_m = re.search(r"Build ID:\s*([0-9a-fA-F]+)", sym_notes)
                            apk_bid = apk_build_ids.get((abi, so_name))
                            if apk_bid and sym_bid_m and sym_bid_m.group(1).lower() != apk_bid:
                                failures.append(f"{sym_entry_name}: BuildID mismatch vs APK ({sym_bid_m.group(1).lower()} != {apk_bid})")
                            elif apk_bid and not sym_bid_m:
                                failures.append(f"{sym_entry_name}: missing Build ID note to match APK ({apk_bid})")
            print(f"  native-debug-symbols={symbols_zip_path.name} (ABIs={sorted(sym_abis)}, {len(sym_entries)} symbol files verified for FULL DWARF + BuildID parity)")

# 5. Optional repo hygiene checks (used by T02+)
if check_repo_hygiene:
    chk = subprocess.run(
        ["git", "-C", str(repo_root), "check-ignore", "fbreader/text-formats/src/main/jni/NewProbeFile.cpp"],
        capture_output=True, text=True
    )
    if chk.returncode == 0:
        failures.append(".gitignore still ignores new files in fbreader/text-formats/")
    for mf in list(repo_root.glob("fbreader/*/src/main/AndroidManifest.xml")) + list(repo_root.glob("third-party/**/AndroidManifest.xml")):
        if "build" in mf.parts:
            continue
        txt = re.sub(r"<!--.*?-->", "", mf.read_text(encoding="utf-8", errors="ignore"), flags=re.S)
        if re.search(r"<manifest[^>]*\bpackage\s*=", txt):
            failures.append(f"Legacy package=\"...\" attribute in {mf.relative_to(repo_root)}")
        if re.search(r"<service[^>]*\bandroid:launchMode\s*=", txt):
            failures.append(f"Invalid android:launchMode on <service> in {mf.relative_to(repo_root)}")

if failures:
    print(f"\nCONTRACT CHECK FAILED for {variant_name} ({len(failures)} issue(s)):", file=sys.stderr)
    for f in failures:
        print(f"  - {f}", file=sys.stderr)
    sys.exit(1)

print(f"\nPASS: All Play Store & 16KB binary contracts verified for {variant_name}!")
PYEOF
