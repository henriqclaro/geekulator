#!/usr/bin/env bash
set -euo pipefail

# Compila e instala um APK release assinado com a chave de debug e com R8/minify ativado,
# sem modificar android/app/build.gradle.kts (usa um Gradle init script temporário).
#
# Uso:
#   ./scripts/install-release-debug-signed.sh                 # Compila e instala via ADB (installRelease)
#   ./scripts/install-release-debug-signed.sh --assemble-only # Apenas compila o APK (assembleRelease)

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
ANDROID_DIR="${REPO_ROOT}/android"

GRADLE_TASK="installRelease"
if [[ "${1:-}" == "--assemble-only" ]]; then
    GRADLE_TASK="assembleRelease"
elif [[ -n "${1:-}" ]]; then
    echo "Uso: $0 [--assemble-only]" >&2
    exit 1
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
