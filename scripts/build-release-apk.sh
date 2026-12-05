#!/usr/bin/env bash
set -euo pipefail

# Compila o APK oficial de release assinado com a chave de produção (android/keystore.properties
# ou variáveis de ambiente GEEKULATOR_KEYSTORE_*) e gera artefatos prontos para GitHub Releases.
#
# Uso:
#   ./scripts/build-release-apk.sh            # Gera APK assinado + arquivo .sha256
#   ./scripts/build-release-apk.sh --install  # Gera APK assinado e instala via ADB

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
ANDROID_DIR="${REPO_ROOT}/android"
VERSION_FILE="${REPO_ROOT}/version.properties"

INSTALL_AFTER=false
if [[ "${1:-}" == "--install" ]]; then
    INSTALL_AFTER=true
elif [[ -n "${1:-}" ]]; then
    echo "Uso: $0 [--install]" >&2
    exit 1
fi

if [[ ! -f "${ANDROID_DIR}/keystore.properties" && -z "${GEEKULATOR_KEYSTORE_PATH:-}" ]]; then
    echo "Erro: credenciais de assinatura não encontradas." >&2
    echo "Configure android/keystore.properties (veja keystore.properties.example) ou GEEKULATOR_KEYSTORE_*." >&2
    exit 1
fi

read_prop() {
    grep "^${1}=" "${VERSION_FILE}" | head -n 1 | cut -d'=' -f2- | tr -d '[:space:]'
}

APP_VERSION="$(read_prop VERSION_MAJOR).$(read_prop VERSION_MINOR).$(read_prop VERSION_PATCH)"
echo "Compilando release oficial assinada do Geekulator v${APP_VERSION}..."

(
    cd "${ANDROID_DIR}"
    ./gradlew assembleRelease
)

RELEASE_DIR="${ANDROID_DIR}/app/build/outputs/apk/release"
RAW_APK="${RELEASE_DIR}/app-release.apk"
NAMED_APK="${RELEASE_DIR}/geekulator-v${APP_VERSION}.apk"
CHECKSUM_FILE="${NAMED_APK}.sha256"

if [[ ! -f "${RAW_APK}" ]]; then
    echo "Erro: APK de release não encontrado em ${RAW_APK}" >&2
    exit 1
fi

cp -f "${RAW_APK}" "${NAMED_APK}"
(
    cd "${RELEASE_DIR}"
    sha256sum "$(basename "${NAMED_APK}")" > "$(basename "${CHECKSUM_FILE}")"
)

echo "APK de release pronto para GitHub Releases:"
echo "  APK:    ${NAMED_APK}"
echo "  SHA256: ${CHECKSUM_FILE}"
cat "${CHECKSUM_FILE}"

if [[ "${INSTALL_AFTER}" == "true" ]]; then
    echo "Instalando ${NAMED_APK} no dispositivo conectado..."
    adb install -r "${NAMED_APK}"
fi
