#!/usr/bin/env bash
set -euo pipefail

# Compila e instala um APK release assinado com a chave de debug e com R8/minify ativado,
# sem modificar android/app/build.gradle.kts (usa um Gradle init script temporário).
#
# Uso:
#   ./scripts/install-release-debug-signed.sh                 # Incrementa build, compila e instala via ADB
#   ./scripts/install-release-debug-signed.sh --assemble-only # Incrementa build e apenas compila o APK
#   ./scripts/install-release-debug-signed.sh --no-bump-build # Mantém o número de build atual
#   ./scripts/install-release-debug-signed.sh --keep-daemon   # Mantém os daemons do Gradle/Kotlin vivos após o build

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
ANDROID_DIR="${REPO_ROOT}/android"

GRADLE_TASK="installRelease"
BUMP_BUILD=true
KEEP_DAEMON=false

while [[ $# -gt 0 ]]; do
    case "$1" in
        --assemble-only)
            GRADLE_TASK="assembleRelease"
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
            echo "Uso: $0 [--assemble-only] [--no-bump-build] [--keep-daemon]" >&2
            exit 1
            ;;
    esac
done

if [[ "${BUMP_BUILD}" == "true" ]]; then
    "${SCRIPT_DIR}/bump-version.sh" build
fi

INIT_SCRIPT="$(mktemp "${TMPDIR:-/tmp}/geekulator-release-init.XXXXXX.gradle")"
cleanup() {
    rm -f "${INIT_SCRIPT}"
}
trap cleanup EXIT

cat > "${INIT_SCRIPT}" <<'EOF'
allprojects { proj ->
    proj.plugins.withId("com.android.application") {
        proj.androidComponents.finalizeDsl { ext ->
            def releaseType = ext.buildTypes.getByName("release")
            releaseType.signingConfig = ext.signingConfigs.getByName("debug")
            releaseType.minifyEnabled = true
        }
    }
}
EOF

echo "Executando Gradle (${GRADLE_TASK}) com release assinado em debug e minifyEnabled=true..."
(
    cd "${ANDROID_DIR}"
    ./gradlew --init-script "${INIT_SCRIPT}" "${GRADLE_TASK}"
)

APK_PATH="${ANDROID_DIR}/app/build/outputs/apk/release/app-release.apk"
if [[ -f "${APK_PATH}" ]]; then
    echo "APK gerado em: ${APK_PATH}"
fi

if [[ "${KEEP_DAEMON}" == "false" ]]; then
    echo "Encerrando daemons do Gradle/Kotlin para liberar RAM..."
    (cd "${ANDROID_DIR}" && ./gradlew --stop >/dev/null 2>&1 || true)
    pkill -TERM -f "[o]rg.jetbrains.kotlin.daemon.KotlinCompileDaemon" >/dev/null 2>&1 || true
fi
