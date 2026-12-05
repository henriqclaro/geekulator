#!/usr/bin/env bash
set -euo pipefail

# Synchronizes the Version/Versão badge in README.md and README_BR.md with version.properties.
#
# Usage:
#   ./scripts/sync-readme-version.sh          # Update README.md and README_BR.md in place
#   ./scripts/sync-readme-version.sh --check  # Verify READMEs match version.properties without modifying files

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
VERSION_FILE="${ROOT_DIR}/version.properties"

CHECK_ONLY=false
if [[ "${1:-}" == "--check" ]]; then
    CHECK_ONLY=true
elif [[ -n "${1:-}" ]]; then
    echo "Uso: $0 [--check]" >&2
    exit 1
fi

if [[ ! -f "${VERSION_FILE}" ]]; then
    echo "Erro: ${VERSION_FILE} não encontrado." >&2
    exit 1
fi

read_prop() {
    grep -E "^${1}=" "${VERSION_FILE}" | head -n1 | cut -d'=' -f2- | tr -d '[:space:]'
}

TARGET_VERSION="$(read_prop VERSION_MAJOR).$(read_prop VERSION_MINOR).$(read_prop VERSION_PATCH)"

README_FILES=(
    "${ROOT_DIR}/README.md"
    "${ROOT_DIR}/README_BR.md"
)

OUT_OF_SYNC=0

for file in "${README_FILES[@]}"; do
    if [[ ! -f "${file}" ]]; then
        continue
    fi
    if [[ "${CHECK_ONLY}" == "true" ]]; then
        if ! grep -qE "img\.shields\.io/badge/(Version|Versão)-${TARGET_VERSION}-" "${file}"; then
            echo "Desatualizado: $(basename "${file}") não exibe a versão ${TARGET_VERSION}." >&2
            OUT_OF_SYNC=1
        fi
    else
        sed -i -E "s|(img\.shields\.io/badge/(Version\|Versão)-)[0-9]+\.[0-9]+\.[0-9]+(-)|\1${TARGET_VERSION}\3|g" "${file}"
    fi
done

if [[ "${CHECK_ONLY}" == "true" ]]; then
    if [[ "${OUT_OF_SYNC}" -ne 0 ]]; then
        echo "Execute './scripts/sync-readme-version.sh' para sincronizar os READMEs com version.properties (${TARGET_VERSION})." >&2
        exit 1
    fi
    echo "READMEs sincronizados com a versão ${TARGET_VERSION}."
else
    echo "READMEs sincronizados para a versão ${TARGET_VERSION}."
fi
