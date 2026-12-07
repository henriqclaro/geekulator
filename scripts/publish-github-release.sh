#!/usr/bin/env bash
set -euo pipefail

# Semi-automated GitHub Release publisher for Geekulator (Option 1: local signing + draft by default).
#
# By default, this script ALWAYS creates a DRAFT release on GitHub so you can review
# the release notes and attached APK before publishing to users' in-app updaters.
#
# Usage:
#   ./scripts/publish-github-release.sh                      # Full checks -> build signed APK -> push tag -> create DRAFT release
#   ./scripts/publish-github-release.sh --publish            # Same, or promotes an existing DRAFT to published
#   ./scripts/publish-github-release.sh --notes-file FILE    # Use custom Markdown release notes instead of auto-generated notes
#   ./scripts/publish-github-release.sh --skip-checks        # Skip cargo test / gradle test / lint (only when just verified)
#   ./scripts/publish-github-release.sh --dry-run            # Validate preconditions and show actions without pushing or calling GitHub
#   ./scripts/publish-github-release.sh --help               # Show this help message

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
ANDROID_DIR="${REPO_ROOT}/android"
RUST_DIR="${REPO_ROOT}/calc-core"
VERSION_FILE="${REPO_ROOT}/version.properties"

PUBLISH_NOW=false
SKIP_CHECKS=false
DRY_RUN=false
NOTES_FILE=""

while [[ $# -gt 0 ]]; do
    case "$1" in
        --publish)
            PUBLISH_NOW=true
            shift
            ;;
        --skip-checks)
            SKIP_CHECKS=true
            shift
            ;;
        --dry-run)
            DRY_RUN=true
            shift
            ;;
        --notes-file)
            if [[ -z "${2:-}" ]]; then
                echo "Erro: --notes-file requer um caminho de arquivo." >&2
                exit 1
            fi
            NOTES_FILE="$2"
            shift 2
            ;;
        -h|--help)
            sed -n '3,16p' "$0" | sed 's/^# \{0,1\}//'
            exit 0
            ;;
        *)
            echo "Opção desconhecida: $1 (use --help)" >&2
            exit 1
            ;;
    esac
done

read_prop() {
    grep "^${1}=" "${VERSION_FILE}" | head -n 1 | cut -d'=' -f2- | tr -d '[:space:]'
}

APP_VERSION="$(read_prop VERSION_MAJOR).$(read_prop VERSION_MINOR).$(read_prop VERSION_PATCH)"
TAG_NAME="v${APP_VERSION}"

echo "==> Preparando release ${TAG_NAME} do Geekulator"

# 1. Verify GitHub CLI & authentication
if ! command -v gh >/dev/null 2>&1; then
    echo "Erro: GitHub CLI (gh) não encontrado no PATH." >&2
    exit 1
fi
if ! gh auth status >/dev/null 2>&1; then
    echo "Erro: GitHub CLI não autenticado. Execute 'gh auth login'." >&2
    exit 1
fi

# 2. Verify clean git working tree and main branch
cd "${REPO_ROOT}"
CURRENT_BRANCH="$(git rev-parse --abbrev-ref HEAD)"
if [[ "${CURRENT_BRANCH}" != "main" ]]; then
    echo "Erro: execute a publicação a partir da branch 'main' (atual: '${CURRENT_BRANCH}')." >&2
    exit 1
fi
if [[ -n "$(git status --porcelain)" ]]; then
    echo "Erro: o repositório possui alterações não commitadas. Faça commit antes de publicar." >&2
    git status --short >&2
    exit 1
fi

if [[ -n "${NOTES_FILE}" && ! -f "${NOTES_FILE}" ]]; then
    echo "Erro: arquivo de notas não encontrado: ${NOTES_FILE}" >&2
    exit 1
fi

# 2.5. Ensure README version badges match version.properties
if [[ -x "${SCRIPT_DIR}/sync-readme-version.sh" ]]; then
    "${SCRIPT_DIR}/sync-readme-version.sh" --check
fi

# 3. Check if a release for this tag already exists on GitHub
EXISTING_STATE=""
if gh release view "${TAG_NAME}" --json isDraft --jq '.isDraft' >/tmp/geekulator_rel_state 2>/dev/null; then
    EXISTING_STATE="$(cat /tmp/geekulator_rel_state)"
fi
rm -f /tmp/geekulator_rel_state

if [[ "${EXISTING_STATE}" == "false" ]]; then
    echo "Erro: a release ${TAG_NAME} já está publicada no GitHub." >&2
    echo "Atualize a versão com './scripts/bump-version.sh <patch|minor|major>' antes de criar uma nova release." >&2
    exit 1
fi

if [[ "${EXISTING_STATE}" == "true" ]]; then
    if [[ "${PUBLISH_NOW}" == "true" ]]; then
        echo "==> Promovendo rascunho existente ${TAG_NAME} para release pública..."
        if [[ "${DRY_RUN}" == "true" ]]; then
            echo "[dry-run] gh release edit ${TAG_NAME} --draft=false"
        else
            gh release edit "${TAG_NAME}" --draft=false
            gh release view "${TAG_NAME}" --json url --jq '.url'
        fi
        exit 0
    else
        echo "Aviso: já existe um rascunho (draft) para ${TAG_NAME} no GitHub." >&2
        echo "Use '--publish' para publicá-lo ou remova o rascunho no GitHub antes de recriá-lo." >&2
        exit 1
    fi
fi

# 4. Run full verification gates (Rust + Android tests + lint)
if [[ "${SKIP_CHECKS}" == "false" ]]; then
    echo "==> Executando testes do núcleo Rust (cargo test --workspace)..."
    (cd "${RUST_DIR}" && cargo test --workspace)

    echo "==> Executando testes unitários e lint do Android..."
    (cd "${ANDROID_DIR}" && ./gradlew testDebugUnitTest lintDebug)
else
    echo "==> Pulando verificações (--skip-checks)."
fi

# 5. Build and sign the official production release APK locally
if [[ "${DRY_RUN}" == "true" ]]; then
    echo "[dry-run] ./scripts/build-release-apk.sh"
    echo "[dry-run] git tag -a ${TAG_NAME} -m \"Release ${TAG_NAME}\""
    echo "[dry-run] git push origin main --follow-tags"
    if [[ "${PUBLISH_NOW}" == "true" ]]; then
        echo "[dry-run] gh release create ${TAG_NAME} <apk> <sha256> --title \"Geekulator ${TAG_NAME}\" --generate-notes"
    else
        echo "[dry-run] gh release create ${TAG_NAME} <apk> <sha256> --draft --title \"Geekulator ${TAG_NAME}\" --generate-notes"
    fi
    exit 0
fi

"${SCRIPT_DIR}/build-release-apk.sh" --no-bump-build

RELEASE_DIR="${ANDROID_DIR}/app/build/outputs/apk/release"
APK_FILE="${RELEASE_DIR}/geekulator-v${APP_VERSION}.apk"
SHA_FILE="${APK_FILE}.sha256"

if [[ ! -f "${APK_FILE}" || ! -f "${SHA_FILE}" ]]; then
    echo "Erro: artefatos esperados não encontrados em ${RELEASE_DIR}." >&2
    exit 1
fi

# 6. Create annotated git tag if not present, then push main + tag
if ! git rev-parse -q --verify "refs/tags/${TAG_NAME}" >/dev/null; then
    echo "==> Criando tag anotada ${TAG_NAME}..."
    git tag -a "${TAG_NAME}" -m "Release ${TAG_NAME}"
fi

echo "==> Enviando branch main e tag ${TAG_NAME} para origin..."
git push origin main
git push origin "${TAG_NAME}"

# 7. Create GitHub Release (DRAFT by default!)
AUTO_NOTES_TMP=""
if [[ -z "${NOTES_FILE}" ]]; then
    PREV_TAG="$(git describe --tags --abbrev=0 --exclude="${TAG_NAME}" 2>/dev/null || true)"
    AUTO_NOTES_TMP="$(mktemp "${TMPDIR:-/tmp}/geekulator-release-notes.XXXXXX.md")"
    trap 'rm -f "${AUTO_NOTES_TMP}"' EXIT
    {
        echo "## Highlights"
        echo ""
        if [[ -n "${PREV_TAG}" ]]; then
            git log "${PREV_TAG}..HEAD" --no-merges --pretty=format:"%s" | \
                grep -E "^(feat|fix|perf|style|i18n)(\([^)]+\))?:" | \
                sed -E 's/^[a-z]+(\([^)]+\))?: /- /' || true
        else
            git log -n 15 --no-merges --pretty=format:"%s" | \
                grep -E "^(feat|fix|perf|style|i18n)(\([^)]+\))?:" | \
                sed -E 's/^[a-z]+(\([^)]+\))?: /- /' || true
        fi
        echo ""
        if [[ -n "${PREV_TAG}" ]]; then
            echo "**Full Changelog**: https://github.com/henriqclaro/geekulator/compare/${PREV_TAG}...${TAG_NAME}"
        fi
    } > "${AUTO_NOTES_TMP}"
fi

GH_ARGS=(
    release create "${TAG_NAME}"
    "${APK_FILE}"
    "${SHA_FILE}"
    --title "Geekulator ${TAG_NAME}"
)

if [[ -n "${NOTES_FILE}" ]]; then
    GH_ARGS+=(--notes-file "${NOTES_FILE}")
elif [[ -n "${AUTO_NOTES_TMP}" && -s "${AUTO_NOTES_TMP}" ]]; then
    GH_ARGS+=(--notes-file "${AUTO_NOTES_TMP}")
else
    GH_ARGS+=(--generate-notes)
fi

if [[ "${PUBLISH_NOW}" == "false" ]]; then
    GH_ARGS+=(--draft)
fi

echo "==> Criando release no GitHub (${TAG_NAME}, publish=${PUBLISH_NOW})..."
RELEASE_URL="$(gh "${GH_ARGS[@]}")"

echo ""
echo "Release criada com sucesso:"
echo "  ${RELEASE_URL}"
if [[ "${PUBLISH_NOW}" == "false" ]]; then
    echo ""
    echo "Status: RASCUNHO (draft) — ainda NÃO visível para o atualizador do app."
    echo "Revise no GitHub e clique em 'Publish release', ou execute:"
    echo "  ./scripts/publish-github-release.sh --publish"
fi
