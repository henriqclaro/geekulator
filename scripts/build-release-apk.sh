#!/usr/bin/env bash
set -euo pipefail

# Compila o APK oficial de release assinado com a chave de produção (android/keystore.properties
# ou variáveis de ambiente GEEKULATOR_KEYSTORE_*) e gera artefatos prontos para GitHub Releases.
#
# Uso:
#   ./scripts/build-release-apk.sh                    # Incrementa build, gera APK assinado + .sha256
#   ./scripts/build-release-apk.sh --install          # Incrementa build, gera APK assinado e instala via ADB
#   ./scripts/build-release-apk.sh --no-bump-build    # Mantém o número de build atual (usado após bump prévio)
#   ./scripts/build-release-apk.sh --keep-daemon      # Mantém os daemons do Gradle/Kotlin vivos após o build

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
ANDROID_DIR="${REPO_ROOT}/android"
VERSION_FILE="${REPO_ROOT}/version.properties"

INSTALL_AFTER=false
BUMP_BUILD=true
KEEP_DAEMON=false

while [[ $# -gt 0 ]]; do
    case "$1" in
        --install)
            INSTALL_AFTER=true
            shift
            ;;
        --no-bump-build)
            BUMP_BUILD=false
            shift
            ;;
        --keep-daemon)
            KEEP_DAEMON=true
            shift
            ;;
        *)
            echo "Uso: $0 [--install] [--no-bump-build] [--keep-daemon]" >&2
            exit 1
            ;;
    esac
done

if [[ ! -f "${ANDROID_DIR}/keystore.properties" && -z "${GEEKULATOR_KEYSTORE_PATH:-}" ]]; then
    echo "Erro: credenciais de assinatura não encontradas." >&2
    echo "Configure android/keystore.properties (veja keystore.properties.example) ou GEEKULATOR_KEYSTORE_*." >&2
    exit 1
fi

if [[ "${BUMP_BUILD}" == "true" ]]; then
    "${SCRIPT_DIR}/bump-version.sh" build
fi

read_prop() {
    grep "^${1}=" "${VERSION_FILE}" | head -n 1 | cut -d'=' -f2- | tr -d '[:space:]'
}

APP_VERSION="$(read_prop VERSION_MAJOR).$(read_prop VERSION_MINOR).$(read_prop VERSION_PATCH)"
APP_BUILD="$(read_prop VERSION_BUILD)"
echo "Compilando release oficial assinada do Geekulator v${APP_VERSION} (build #${APP_BUILD})..."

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

if [[ "${KEEP_DAEMON}" == "false" ]]; then
    echo "Encerrando daemons do Gradle/Kotlin para liberar RAM..."
    (cd "${ANDROID_DIR}" && ./gradlew --stop >/dev/null 2>&1 || true)
    pkill -TERM -f "[o]rg.jetbrains.kotlin.daemon.KotlinCompileDaemon" >/dev/null 2>&1 || true
fi
