#!/usr/bin/env bash
# Synchronizes docs/tasks/T01..T27.md and Epics 0..6 to GitHub Labels, Milestones,
# Task Issues, and Epic Umbrella Tracking Issues (with native GitHub #issue tasklists).
#
# Usage:
#   bash scripts/github/sync_github_issues.sh --dry-run
#   bash scripts/github/sync_github_issues.sh [--repo aplicatii-romanesti/FBReader-Android-2] [--update-bodies]

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"

exec python3 - "${REPO_ROOT}" "$@" << 'PYEOF'
import json
import os
import re
import subprocess
import sys
from pathlib import Path

repo_root = Path(sys.argv[1])
args = sys.argv[2:]

dry_run = "--dry-run" in args
update_bodies = "--update-bodies" in args
target_repo = "aplicatii-romanesti/FBReader-Android-2"
for i, a in enumerate(args):
    if a == "--repo" and i + 1 < len(args):
        target_repo = args[i + 1]

LABELS = [
    ("priority:P0-blocker", "B60205", "P0 Blocker / Crash / Mandatory SDK 36+ compliance or test foundation"),
    ("priority:P1-high", "D93F0B", "P1 High-priority security, R8, Clean-Core decoupling, or process architecture"),
    ("priority:P2-medium", "FBCA04", "P2 Dead-code pruning, third-party retirement, or UI framework refresh"),
    ("priority:P3-polish", "0E8A16", "P3 UX enhancements and theme polish"),
    ("epic:0-hygiene", "5319E7", "Epic 0: Test Foundation, Build Hygiene & 64-Bit SDK 36+ Baseline"),
    ("epic:1-sdk36", "5319E7", "Epic 1: SDK 36+ P0 Runtime, UI & Security Fixes"),
    ("epic:2-native-r8", "5319E7", "Epic 2: Native C++/JNI Hardening & R8 Shrinking"),
    ("epic:3-clean-core-whitelabel", "5319E7", "Epic 3: Clean OSS Core Decoupling & Zero-Mutation -Pbrand Overlays"),
    ("epic:4-process-adaptive", "5319E7", "Epic 4: Multi-Process Consolidation & Adaptive Large-Screen Modernization"),
    ("epic:5-cleanup-ux", "5319E7", "Epic 5: Dead-Code Pruning, UI Framework Refresh & UX Backlog"),
    ("epic:6-observability", "5319E7", "Epic 6: Zero-Bloat Observability, Symbols & Crash Diagnostics"),
    ("epic-umbrella", "1D76DB", "Umbrella tracking issue for an Epic milestone"),
    ("area:testing", "006B75", "Automated JUnit, Robolectric, AndroidTest & APK contract verification"),
    ("area:build", "006B75", "Gradle, AGP 9, ProGuard/R8, .gitignore & build scripts"),
    ("area:sdk36-ui", "006B75", "Android 16+ Predictive Back, Edge-to-Edge WindowInsets, adaptive UI"),
    ("area:ipc-manifest", "006B75", "AndroidManifest, permissions, FileProvider, SAF, services & broadcasts"),
    ("area:native-jni", "006B75", "NDK C/C++, libexpat, format parsers & JNI boundaries"),
    ("area:whitelabel", "006B75", "Clean OSS Core decoupling & 13-app white-label overlay engine"),
    ("area:observability", "006B75", "Debug symbols, native logging overhead, crash reporting & exit diagnostics"),
]

EPICS = [
    {
        "key": "EPIC-0",
        "milestone": "Epic 0: Build Hygiene & Test Foundation",
        "label": "epic:0-hygiene",
        "priority_label": "priority:P0-blocker",
        "title": "[EPIC-0] Build Hygiene, 64-Bit SDK 36+ Baseline & Automated Test Foundation",
        "summary": "Establishes the JUnit/Robolectric/AndroidTest + Play Store binary contract test harness (`T01`), fixes the `.gitignore` native module trap & AGP 9 manifest warnings (`T02`), locks `minSdk = 36` with 64-bit-only ABIs (`arm64-v8a`, `x86_64`) for a 50% NDK speedup and -4.08 MiB/APK reduction (`T03`), and fixes release script bugs (`T04`).",
        "tasks": ["T01", "T02", "T03", "T04"],
    },
    {
        "key": "EPIC-1",
        "milestone": "Epic 1: SDK 36+ P0 Runtime & Security Fixes",
        "label": "epic:1-sdk36",
        "priority_label": "priority:P0-blocker",
        "title": "[EPIC-1] Android 16+ (SDK 36+) P0 Runtime, UI & Security Fixes",
        "summary": "Resolves all immediate Android 16 (`targetSdk >= 36`) crashes and functional regressions: `FileProvider` book sharing (`T05`), manifest zero-permission/IPC/ghost-service hardening (`T06`), dynamic Predictive Back navigation (`T07`), and mandatory Edge-to-Edge + `DisplayCutout` safe insets (`T08`).",
        "tasks": ["T05", "T06", "T07", "T08"],
    },
    {
        "key": "EPIC-2",
        "milestone": "Epic 2: Native C++/JNI Security & R8",
        "label": "epic:2-native-r8",
        "priority_label": "priority:P1-high",
        "title": "[EPIC-2] Native C++/JNI Security Hardening, libexpat Upgrade & R8 Shrinking",
        "summary": "Upgrades 2007 `expat-2.0.1` to `libexpat 2.6.4+` with Billion Laughs DTD protection (`T09`), fixes C++ parser bounds/VLAs (`T10`) and JNI UTF-16 string/reference lifecycles (`T11`), retires `libDeflatingDecompressor-v3.so` via `java.util.zip.Inflater` (`T12`), and syncs `proguard.cfg` with `AndroidUtil.cpp` to enable R8 (`T13`).",
        "tasks": ["T09", "T10", "T11", "T12", "T13"],
    },
    {
        "key": "EPIC-3",
        "milestone": "Epic 3: Clean OSS Core & -Pbrand White-Label Engine",
        "label": "epic:3-clean-core-whitelabel",
        "priority_label": "priority:P1-high",
        "title": "[EPIC-3] Clean OSS FBReader-Android-2 Core & Zero-Mutation -Pbrand=<App> White-Label Engine",
        "summary": "Extracts `brand_config.xml` & dynamic `BookSearchHintProvider.attachInfo()` (`T14`), restores brand-neutral upstream packages & `FBReader.java` on `main` (`T15`), implements zero-mutation `-Pbrand=<App>` overlays + `<activity-alias>` preserving all 13 Google Play app contracts (`T16`), and adds zero-permission SAF external book import (`T17`).",
        "tasks": ["T14", "T15", "T16", "T17"],
    },
    {
        "key": "EPIC-4",
        "milestone": "Epic 4: Process Consolidation & Adaptive UI",
        "label": "epic:4-process-adaptive",
        "priority_label": "priority:P1-high",
        "title": "[EPIC-4] Multi-Process Consolidation (8 -> 1 + :crash) & Adaptive Large-Screen Canvas",
        "summary": "Consolidates the inherited 2011 Dalvik 8-process split into a single primary app process (+ `:crash`) with synchronous in-process `Config` (`T18`), and upgrades `ZLAndroidWidget`/`BitmapManagerImpl` to live foldable `WindowMetrics`, `ARGB_8888`, and a modern in-window reader overlay toolbar (`T19`).",
        "tasks": ["T18", "T19"],
    },
    {
        "key": "EPIC-5",
        "milestone": "Epic 5: Codebase Pruning, UI Refresh & UX Polish",
        "label": "epic:5-cleanup-ux",
        "priority_label": "priority:P2-medium",
        "title": "[EPIC-5] Dead-Code & JAR Pruning, AndroidX UI Refresh & Reader/Library UX Backlog",
        "summary": "Prunes ~40% dead code (`httpd/`, legacy `network/`/`sync/`, `:drag-sort-listview`, `:android-filechooser`, all 6 legacy JARs -> `ACTION_PROCESS_TEXT`) (`T20`), migrates `PreferenceActivity`/`ListActivity`/`TabHost`/:SuperToasts and obsolete resource qualifiers to modern AndroidX (`T21`), delivers `RootTree` top folder tree, direct tap-to-open, and system Dark Mode sync (`T22`), and removes legacy OEM hardware & Ant remnants (`DeviceType`, Nook, YotaPhone, trackball, button lights, `TelephonyManager`, `build.xml`) (`T23`).",
        "tasks": ["T20", "T21", "T22", "T23"],
    },
    {
        "key": "EPIC-6",
        "milestone": "Epic 6: Observability, Symbols & Crash Diagnostics",
        "label": "epic:6-observability",
        "priority_label": "priority:P1-high",
        "title": "[EPIC-6] Zero-Bloat Debugging Symbols, Native Logging Fast-Path & Crash Diagnostics",
        "summary": "Maximizes troubleshooting capability with zero user APK bloat and zero new permissions (`ADR-0004`): enables `debugSymbolLevel = 'FULL'` DWARF symbols, prunes stale 32-bit `.sym` files, and archives R8 `mapping.txt` (`T24`); eliminates zero-output `ZLLogger`/`JniEnvelope` string allocation overhead (`T25`); hardens multi-process crash reporting, enriches `BugReportActivity`/`BookReadingErrorActivity` metadata, guards missing email clients, adds `ApplicationExitInfo` history, and documents the `INTERNET` permission decision (`T26`); and fixes silent catches & unstructured logging in live core paths (`T27`).",
        "tasks": ["T24", "T25", "T26", "T27"],
    },
]


def parse_frontmatter(md_text: str):
    if not md_text.startswith("---\n"):
        raise ValueError("Missing YAML frontmatter")
    end = md_text.find("\n---\n", 4)
    if end == -1:
        raise ValueError("Unterminated YAML frontmatter")
    raw_yaml = md_text[4:end]
    body = md_text[end + 5:].strip()
    meta = {}
    for line in raw_yaml.splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        k, sep, v = line.partition(":")
        if not sep:
            continue
        k = k.strip()
        v = v.strip()
        if v.startswith("[") and v.endswith("]"):
            meta[k] = json.loads(v)
        elif v.startswith('"') and v.endswith('"'):
            meta[k] = json.loads(v)
        else:
            meta[k] = v
    return meta, body


# 1. Load & validate all task specs and audit findings
findings_doc = (repo_root / "docs" / "AUDIT_FINDINGS.md").read_text(encoding="utf-8")
known_findings = set(re.findall(r"`(F-[A-Z0-9]+-\d+)`", findings_doc))

tasks_dir = repo_root / "docs" / "tasks"
task_files = sorted(tasks_dir.glob("T[0-9][0-9]-*.md"))
if not task_files:
    print("ERROR: No task files found in docs/tasks/", file=sys.stderr)
    sys.exit(1)

tasks = {}
ordered_ids = []
valid_label_names = {name for name, _, _ in LABELS}
valid_milestones = {e["milestone"] for e in EPICS}

for tf in task_files:
    meta, body = parse_frontmatter(tf.read_text(encoding="utf-8"))
    tid = meta["task_id"]
    meta["file"] = tf.relative_to(repo_root).as_posix()
    meta["body"] = body
    for lbl in meta["labels"]:
        if lbl not in valid_label_names:
            raise ValueError(f"{tid}: unknown label {lbl}")
    if meta["milestone"] not in valid_milestones:
        raise ValueError(f"{tid}: unknown milestone {meta['milestone']}")
    for fid in meta["findings"]:
        if fid not in known_findings:
            raise ValueError(f"{tid}: references unknown finding {fid} (not in docs/AUDIT_FINDINGS.md)")
    tasks[tid] = meta
    ordered_ids.append(tid)

# Verify DAG integrity (all blocked_by/unblocks exist & acyclic)
for tid, meta in tasks.items():
    for dep in meta["blocked_by"]:
        if dep not in tasks:
            raise ValueError(f"{tid}: blocked_by unknown task {dep}")
        if ordered_ids.index(dep) >= ordered_ids.index(tid):
            raise ValueError(f"Priority order violation: {tid} is blocked by later task {dep}!")

covered_findings = {fid for m in tasks.values() for fid in m["findings"]}
uncovered = sorted(known_findings - covered_findings)
if uncovered:
    raise ValueError(f"Uncovered findings in AUDIT_FINDINGS.md: {uncovered}")

print(f"Validated {len(tasks)} tasks, {len(EPICS)} epics, {len(LABELS)} labels, and 100% of {len(known_findings)} audit findings (acyclic topological priority order confirmed).")

if dry_run:
    print("\n=== DRY RUN SUMMARY (No network calls executed) ===")
    print(f"Target GitHub Repo: {target_repo}")
    print(f"Labels to sync ({len(LABELS)}): {', '.join(n for n, _, _ in LABELS)}")
    print("\nMilestones & Epics:")
    for e in EPICS:
        print(f"  * {e['milestone']} -> {e['title']} (Tasks: {', '.join(e['tasks'])})")
    print("\nPriority-Ordered Task Issues:")
    for idx, tid in enumerate(ordered_ids, 1):
        m = tasks[tid]
        deps = ", ".join(m["blocked_by"]) if m["blocked_by"] else "None"
        print(f"  {idx:02d}. {m['title']} [{m['priority']}] (Blocked by: {deps} | Findings: {', '.join(m['findings'])})")
    print("\nDry run succeeded. Run `gh auth login` and re-run without `--dry-run` to publish all tickets to GitHub.")
    sys.exit(0)


def run_gh(cmd, check=True):
    res = subprocess.run(["gh"] + cmd, capture_output=True, text=True)
    if check and res.returncode != 0:
        raise RuntimeError(f"gh {' '.join(cmd)} failed ({res.returncode}):\n{res.stderr.strip()}")
    return res


# 2. Verify gh authentication
auth = run_gh(["auth", "status"], check=False)
if auth.returncode != 0:
    print("ERROR: GitHub CLI (`gh`) is not authenticated.", file=sys.stderr)
    print("Please run `gh auth login` in your terminal first, then re-run `./scripts/github/sync_github_issues.sh`.", file=sys.stderr)
    sys.exit(2)

# 3. Ensure Issues are enabled on the repository (forks often default to disabled)
repo_info = json.loads(run_gh(["repo", "view", target_repo, "--json", "hasIssuesEnabled,url"]).stdout)
if not repo_info.get("hasIssuesEnabled", False):
    print(f"GitHub Issues are currently disabled on fork {target_repo}; attempting to enable...")
    edit_res = run_gh(["repo", "edit", target_repo, "--enable-issues"], check=False)
    if edit_res.returncode != 0:
        print(
            f"\nACTION REQUIRED: GitHub Issues are disabled on {target_repo}, and your fine-grained PAT\n"
            f"does not have 'Administration: Read and write' to toggle repository settings via API.\n\n"
            f"Fix in 5 seconds in your browser (keeps your current PAT as-is):\n"
            f"  1. Open https://github.com/{target_repo}/settings\n"
            f"  2. Under 'Features', check the 'Issues' checkbox.\n"
            f"  3. Ensure your fine-grained PAT has 'Issues: Read and write' permission on {target_repo}.\n",
            file=sys.stderr,
        )
        sys.exit(3)

# 4. Sync Labels
print(f"Syncing {len(LABELS)} labels on {target_repo}...")
for name, color, desc in LABELS:
    run_gh(["label", "create", name, "--repo", target_repo, "--color", color, "--description", desc, "--force"])

# 5. Sync Milestones
print(f"Syncing {len(EPICS)} milestones on {target_repo}...")
existing_ms_raw = run_gh(["api", f"repos/{target_repo}/milestones?state=all&per_page=100"]).stdout
existing_ms = {m["title"]: m["number"] for m in json.loads(existing_ms_raw)}
for e in EPICS:
    ms_title = e["milestone"]
    if ms_title not in existing_ms:
        created = json.loads(
            run_gh(["api", f"repos/{target_repo}/milestones", "-X", "POST", "-f", f"title={ms_title}", "-f", f"description={e['summary']}"]).stdout
        )
        existing_ms[ms_title] = created["number"]
        print(f"  Created milestone #{created['number']}: {ms_title}")
    else:
        print(f"  Exists milestone #{existing_ms[ms_title]}: {ms_title}")

# 6. Fetch existing issues for idempotency
existing_issues_raw = run_gh(
    ["issue", "list", "--repo", target_repo, "--state", "all", "--limit", "300", "--json", "number,title,url,state"]
).stdout
existing_by_prefix = {}
for iss in json.loads(existing_issues_raw):
    m = re.match(r"^\[(T\d{2}|EPIC-\d)\]", iss["title"])
    if m:
        existing_by_prefix[m.group(1)] = iss

# 7. Create/Sync Task Issues in topological priority order (T01 -> T22)
issue_map = {}
for tid in ordered_ids:
    m = tasks[tid]
    dep_links = []
    for dep in m["blocked_by"]:
        if dep in issue_map:
            dep_links.append(f"#{issue_map[dep]['number']} (`{dep}`)")
        else:
            dep_links.append(f"`{dep}`")
    deps_str = ", ".join(dep_links) if dep_links else "None (Ready Immediately)"

    header = (
        f"> **Task Spec File**: `{m['file']}`  \n"
        f"> **Epic**: {m['epic']} | **Priority**: `{m['priority']}` | **Regime**: `{m.get('regime', '')}`  \n"
        f"> **Findings Addressed**: {', '.join('`' + f + '`' for f in m['findings'])} (`docs/AUDIT_FINDINGS.md`)  \n"
        f"> **Related ADRs**: {', '.join('`' + a + '`' for a in m['adrs'])} (`docs/adr/`)  \n"
        f"> **Blocked By**: {deps_str}\n\n---\n\n"
    )
    full_body = header + m["body"]

    if tid in existing_by_prefix:
        iss = existing_by_prefix[tid]
        if iss.get("state") == "CLOSED":
            print(f"  Skipped closed {tid} -> #{iss['number']} ({iss['url']})")
        elif update_bodies:
            run_gh(["issue", "edit", str(iss["number"]), "--repo", target_repo, "--title", m["title"], "--body", full_body])
            print(f"  Updated {tid} -> #{iss['number']} ({iss['url']})")
        else:
            print(f"  Skipped existing {tid} -> #{iss['number']} ({iss['url']})")
        issue_map[tid] = iss
    else:
        cmd = ["issue", "create", "--repo", target_repo, "--title", m["title"], "--body", full_body, "--milestone", m["milestone"]]
        for lbl in m["labels"]:
            cmd += ["--label", lbl]
        url = run_gh(cmd).stdout.strip().splitlines()[-1].strip()
        num = int(url.rstrip("/").split("/")[-1])
        iss = {"number": num, "title": m["title"], "url": url, "state": "OPEN"}
        issue_map[tid] = iss
        print(f"  Created {tid} -> #{num} ({url})")

# 8. Create/Sync Epic Umbrella Tracking Issues ([EPIC-0] .. [EPIC-5])
for e in EPICS:
    ekey = e["key"]
    checklist_lines = []
    for tid in e["tasks"]:
        iss = issue_map[tid]
        mark = "x" if iss.get("state") == "CLOSED" else " "
        checklist_lines.append(f"- [{mark}] #{iss['number']} — `{tid}` ({tasks[tid]['priority']})")
    ebody = (
        f"## {e['title']}\n\n"
        f"{e['summary']}\n\n"
        f"- **Roadmap Reference**: `docs/MODERNIZATION_AND_DECOUPLING_ROADMAP.md`\n"
        f"- **Execution Board**: `docs/tasks/README.md`\n\n"
        f"### Atomic Tasks (Execute & Test in Order)\n"
        + "\n".join(checklist_lines)
        + "\n"
    )
    if ekey in existing_by_prefix:
        iss = existing_by_prefix[ekey]
        if iss.get("state") == "CLOSED":
            print(f"  Skipped closed {ekey} -> #{iss['number']} ({iss['url']})")
        else:
            run_gh(["issue", "edit", str(iss["number"]), "--repo", target_repo, "--title", e["title"], "--body", ebody])
            print(f"  Updated {ekey} -> #{iss['number']} ({iss['url']})")
        issue_map[ekey] = iss
    else:
        cmd = [
            "issue", "create", "--repo", target_repo,
            "--title", e["title"], "--body", ebody,
            "--milestone", e["milestone"],
            "--label", "epic-umbrella", "--label", e["label"], "--label", e["priority_label"],
        ]
        url = run_gh(cmd).stdout.strip().splitlines()[-1].strip()
        num = int(url.rstrip("/").split("/")[-1])
        issue_map[ekey] = {"number": num, "title": e["title"], "url": url, "state": "OPEN"}
        print(f"  Created {ekey} -> #{num} ({url})")

# 9. Persist mapping and update docs/tasks/README.md links
map_path = tasks_dir / ".github_issue_map.json"
map_path.write_text(json.dumps(issue_map, indent=2) + "\n", encoding="utf-8")

readme_path = tasks_dir / "README.md"
readme_text = readme_path.read_text(encoding="utf-8")
for tid in ordered_ids:
    iss = issue_map[tid]
    pattern = rf"(\[`{tid}-[^\]]+\]\({tid}-[^)]+\).*?\| )(?:\*\(sync via script\)\*|\[#\d+\]\([^)]+\))( \|)"
    readme_text = re.sub(
        pattern,
        lambda m_re, iss=iss: f"{m_re.group(1)}[#{iss['number']}]({iss['url']}){m_re.group(2)}",
        readme_text,
    )
readme_path.write_text(readme_text, encoding="utf-8")
print(f"\nDone! Saved issue map to {map_path.relative_to(repo_root)} and updated links in docs/tasks/README.md.")
PYEOF
