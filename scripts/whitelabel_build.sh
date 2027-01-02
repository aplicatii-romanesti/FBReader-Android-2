#!/usr/bin/env bash
# Zero-Mutation Multi-App White-Label Build & Contract Verification Script (ADR-0006, T16).
# Builds one or all 13 Romanian Orthodox apps (or CleanCore) using Gradle `-Pbrand=<App>`
# without mutating tracked files, without `git reset --hard`, and without `perl`/`git mv`.
#
# Usage:
#   ./scripts/whitelabel_build.sh [--host|--docker] [--debug|--release] [--type apk|aab|both] [--books-dir DIR] [--allow-empty-books] [AppName ...]
#
# Examples:
#   ./scripts/whitelabel_build.sh --host --debug --allow-empty-books Liturghier
#   ./scripts/whitelabel_build.sh --docker --release Molitfelnic Liturghier
#   ./scripts/whitelabel_build.sh --docker --release   # builds all 13 apps

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"

MODE="docker"
BUILD_VARIANT="release"
RELEASE_TYPE="both"
BOOKS_DIR="${HOME}/Books"
ALLOW_EMPTY_BOOKS="false"
SKIP_PREPARE_BOOKS="false"
APPS=()

while [[ $# -gt 0 ]]; do
  case "$1" in
    --host)
      MODE="host"
      shift
      ;;
    --docker)
      MODE="docker"
      shift
      ;;
    --debug)
      BUILD_VARIANT="debug"
      shift
      ;;
    --release)
      BUILD_VARIANT="release"
      shift
      ;;
    --type)
      RELEASE_TYPE="${2:-}"
      shift 2
      ;;
    --books-dir)
      BOOKS_DIR="${2:-}"
      SKIP_PREPARE_BOOKS="true"
      shift 2
      ;;
    --allow-empty-books)
      ALLOW_EMPTY_BOOKS="true"
      SKIP_PREPARE_BOOKS="true"
      shift
      ;;
    -h|--help)
      sed -n '2,15p' "$0"
      exit 0
      ;;
    *)
      APPS+=("$1")
      shift
      ;;
  esac
done

case "${RELEASE_TYPE}" in
  apk|aab|both) ;;
  *)
    echo "ERROR: unsupported --type '${RELEASE_TYPE}' (expected apk|aab|both)" >&2
    exit 2
    ;;
esac

if [[ "${#APPS[@]}" -eq 0 ]]; then
  echo "Autodetecting all white-label apps under molitfelnic_to_any_app_res/..."
  mapfile -t APPS < <(
    printf '%s\n' "Molitfelnic"
    for d in "${REPO_ROOT}"/molitfelnic_to_any_app_res/[A-Z]*; do
      [[ -d "$d" ]] || continue
      name="$(basename "$d")"
      [[ "$name" == "Molitfelnic" ]] && continue
      printf '%s\n' "$name"
    done
  )
fi

echo "Zero-mutation white-label build: mode=${MODE}, variant=${BUILD_VARIANT}, type=${RELEASE_TYPE}, apps=(${APPS[*]})"

if [[ "${SKIP_PREPARE_BOOKS}" == "false" && -f "${HOME}/ToateCartile_EPUB_latest.zip" ]]; then
  echo "Refreshing ${BOOKS_DIR} from ~/ToateCartile_EPUB_latest.zip + ~/Books_with_HowTO/..."
  if [[ -d "${BOOKS_DIR}" ]]; then
    rm -rf "${BOOKS_DIR}.old" 2>/dev/null || true
    mv "${BOOKS_DIR}" "${BOOKS_DIR}.old"
  fi
  unzip -q "${HOME}/ToateCartile_EPUB_latest.zip" -d "${HOME}/"
  if [[ -d "${HOME}/Books_with_HowTO" ]]; then
    cp -rp "${HOME}/Books_with_HowTO/"* "${BOOKS_DIR}/"
  fi
fi

VERSION="$(tr -d '[:space:]' < "${REPO_ROOT}/fbreader/app/VERSION")"
DATE_START="$(date +'%Y%m%d_%H%M%S')"
DOCKER_IMAGE="$(tr -d '[:space:]' < "${SCRIPT_DIR}/dockerBuilderImage.txt")"

run_gradle_host() {
  local brand="$1"
  shift
  local brand_args=()
  if [[ "${brand}" != "CleanCore" ]]; then
    brand_args+=("-Pbrand=${brand}")
  fi
  if [[ "${ALLOW_EMPTY_BOOKS}" == "true" ]]; then
    brand_args+=("-PallowEmptyBooks=true")
  fi
  brand_args+=("-PbooksDir=${BOOKS_DIR}")
  (cd "${REPO_ROOT}" && ./gradlew "${brand_args[@]}" "$@")
}

run_gradle_docker() {
  local brand="$1"
  local local_props_src="$2"
  shift 2
  if [[ ! -f "${local_props_src}" ]]; then
    echo "ERROR: signing properties file not found: ${local_props_src}" >&2
    exit 5
  fi
  cp "${local_props_src}" "${REPO_ROOT}/local.properties"
  [[ -f "${HOME}/777/aplicatii.romanesti-release-key.keystore" ]] && cp -f "${HOME}/777/aplicatii.romanesti-release-key.keystore" "${REPO_ROOT}/"
  [[ -f "${HOME}/777/aplicatii.romanesti-upload-key.jks" ]] && cp -f "${HOME}/777/aplicatii.romanesti-upload-key.jks" "${REPO_ROOT}/"

  local gradle_cmd="./gradlew --gradle-user-home=/p/.gradle/"
  if [[ "${brand}" != "CleanCore" ]]; then
    gradle_cmd+=" -Pbrand=${brand}"
  fi
  if [[ "${ALLOW_EMPTY_BOOKS}" == "true" ]]; then
    gradle_cmd+=" -PallowEmptyBooks=true"
  fi
  gradle_cmd+=" -PbooksDir=/books"
  for task in "$@"; do
    gradle_cmd+=" ${task}"
  done

  docker rm -f fb 2>/dev/null || true
  local mount_books=()
  if [[ -d "${BOOKS_DIR}" ]]; then
    mount_books+=("-v" "${BOOKS_DIR}:/books:ro")
  fi
  if [[ -d "${HOME}/Books_with_HowTO" ]]; then
    mount_books+=("-v" "${HOME}/Books_with_HowTO:/books_howto:ro")
    gradle_cmd+=" -PhowToBooksDir=/books_howto"
  fi

  docker run --rm --name fb \
    -v "${REPO_ROOT}:/p" \
    -v "${HOME}/Android/Sdk:/opt/android-sdk/" \
    "${mount_books[@]}" \
    "${DOCKER_IMAGE}" \
    bash -c "cd /p && ${gradle_cmd}"

  if [[ -f "${HOME}/local.properties.outsidedocker" ]]; then
    cp "${HOME}/local.properties.outsidedocker" "${REPO_ROOT}/local.properties"
  fi
}

for app in "${APPS[@]}"; do
  echo ""
  echo "============================================================"
  echo "Building [${app}] (${BUILD_VARIANT}, ${RELEASE_TYPE}, mode=${MODE})"
  echo "============================================================"

  if [[ "${BUILD_VARIANT}" == "debug" ]]; then
    if [[ "${RELEASE_TYPE}" == "apk" || "${RELEASE_TYPE}" == "both" ]]; then
      if [[ "${MODE}" == "docker" ]]; then
        run_gradle_docker "${app}" "${HOME}/local.properties.docker" ":app:assembleFatDebug"
      else
        run_gradle_host "${app}" ":app:assembleFatDebug"
      fi
      APK_PATH="${REPO_ROOT}/fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk"
      bash "${SCRIPT_DIR}/verify_release_contracts.sh" "${app}" "${APK_PATH}"
    fi
    if [[ "${RELEASE_TYPE}" == "aab" || "${RELEASE_TYPE}" == "both" ]]; then
      if [[ "${MODE}" == "docker" ]]; then
        run_gradle_docker "${app}" "${HOME}/local.properties.docker.upload.aab" ":app:bundleFatDebug"
      else
        run_gradle_host "${app}" ":app:bundleFatDebug"
      fi
    fi
  else
    NAME="${app}_main_${VERSION}_${DATE_START}"
    if [[ "${RELEASE_TYPE}" == "apk" || "${RELEASE_TYPE}" == "both" ]]; then
      if [[ "${MODE}" == "docker" ]]; then
        run_gradle_docker "${app}" "${HOME}/local.properties.docker" ":app:assembleFatRelease"
      else
        run_gradle_host "${app}" ":app:assembleFatRelease"
      fi
      APK_PATH="${REPO_ROOT}/fbreader/app/build/outputs/apk/fat/release/app-fat-release.apk"
      SYM_PATH="${REPO_ROOT}/fbreader/app/build/outputs/native-debug-symbols/fatRelease/native-debug-symbols.zip"
      MAP_PATH="${REPO_ROOT}/fbreader/app/build/outputs/mapping/fatRelease/mapping.txt"
      if [[ -f "${SYM_PATH}" ]]; then
        bash "${SCRIPT_DIR}/verify_release_contracts.sh" "${app}" "${APK_PATH}" --symbols "${SYM_PATH}"
      else
        bash "${SCRIPT_DIR}/verify_release_contracts.sh" "${app}" "${APK_PATH}"
      fi
      if [[ "${MODE}" == "docker" ]]; then
        cp -pf "${APK_PATH}" "${HOME}/${NAME}.apk"
        ln -sf "${HOME}/${NAME}.apk" "${HOME}/${app}.apk"
        if [[ -f "${MAP_PATH}" ]]; then
          cp -pf "${MAP_PATH}" "${HOME}/${NAME}-mapping.txt"
          ln -sf "${HOME}/${NAME}-mapping.txt" "${HOME}/${app}-mapping.txt"
        fi
      fi
    fi
    if [[ "${RELEASE_TYPE}" == "aab" || "${RELEASE_TYPE}" == "both" ]]; then
      if [[ "${MODE}" == "docker" ]]; then
        run_gradle_docker "${app}" "${HOME}/local.properties.docker.upload.aab" ":app:bundleFatRelease"
      else
        run_gradle_host "${app}" ":app:bundleFatRelease"
      fi
      AAB_PATH="${REPO_ROOT}/fbreader/app/build/outputs/bundle/fatRelease/app-fat-release.aab"
      SYM_PATH="${REPO_ROOT}/fbreader/app/build/outputs/native-debug-symbols/fatRelease/native-debug-symbols.zip"
      MAP_PATH="${REPO_ROOT}/fbreader/app/build/outputs/mapping/fatRelease/mapping.txt"
      if [[ "${MODE}" == "docker" ]]; then
        cp -pf "${AAB_PATH}" "${HOME}/${NAME}.aab"
        ln -sf "${HOME}/${NAME}.aab" "${HOME}/${app}.aab"
        if [[ -f "${SYM_PATH}" ]]; then
          cp -pf "${SYM_PATH}" "${HOME}/${NAME}-native-debug-symbols.zip"
          ln -sf "${HOME}/${NAME}-native-debug-symbols.zip" "${HOME}/${app}-native-debug-symbols.zip"
        fi
        if [[ -f "${MAP_PATH}" ]]; then
          cp -pf "${MAP_PATH}" "${HOME}/${NAME}-mapping.txt"
          ln -sf "${HOME}/${NAME}-mapping.txt" "${HOME}/${app}-mapping.txt"
        fi
      fi
    fi
  fi
done

echo ""
echo "PASS: Zero-mutation white-label build & contract checks completed for: ${APPS[*]}"
