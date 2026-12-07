#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
VERSION_FILE="$ROOT_DIR/version.properties"
CARGO_TOML="$ROOT_DIR/calc-core/Cargo.toml"

if [[ ! -f "$VERSION_FILE" ]]; then
  echo "Erro: $VERSION_FILE não encontrado." >&2
  exit 1
fi

read_prop() {
  local key="$1"
  grep -E "^${key}=" "$VERSION_FILE" | head -n1 | cut -d'=' -f2- | tr -d '[:space:]' || true
}

CUR_MAJOR="$(read_prop VERSION_MAJOR)"
CUR_MINOR="$(read_prop VERSION_MINOR)"
CUR_PATCH="$(read_prop VERSION_PATCH)"
CUR_BUILD="$(read_prop VERSION_BUILD)"
CUR_BUILD="${CUR_BUILD:-0}"
CUR_CHANNEL="$(read_prop VERSION_CHANNEL)"
CUR_CHANNEL="${CUR_CHANNEL:-stable}"
CUR_VERSION="${CUR_MAJOR}.${CUR_MINOR}.${CUR_PATCH}"

usage() {
  echo "Uso: $0 <build|patch|minor|major|X.Y.Z|--sync|--print> [channel]"
  echo "  build          Incrementa apenas o número único de build (sem alterar SemVer)"
  echo "  patch|minor|major|X.Y.Z  Atualiza SemVer (para GitHub Release) + incrementa build"
  echo "  --sync         Ressincroniza Cargo.toml e READMEs com version.properties"
  echo "  --print        Exibe versão e build atuais"
  exit 1
}

if [[ $# -lt 1 ]]; then
  usage
fi

ACTION="$1"
NEW_CHANNEL="${2:-$CUR_CHANNEL}"
SEMVER_CHANGED=false

case "$ACTION" in
  --print)
    CUR_CODE=$(((CUR_MAJOR * 10000 + CUR_MINOR * 100 + CUR_PATCH) * 1000 + CUR_BUILD))
    echo "${CUR_VERSION} (build=${CUR_BUILD}, code=${CUR_CODE}, channel=${CUR_CHANNEL})"
    exit 0
    ;;
  --sync)
    NEW_MAJOR="$CUR_MAJOR"
    NEW_MINOR="$CUR_MINOR"
    NEW_PATCH="$CUR_PATCH"
    NEW_BUILD="$CUR_BUILD"
    SEMVER_CHANGED=true
    ;;
  build)
    NEW_MAJOR="$CUR_MAJOR"
    NEW_MINOR="$CUR_MINOR"
    NEW_PATCH="$CUR_PATCH"
    NEW_BUILD=$((CUR_BUILD + 1))
    ;;
  patch)
    NEW_MAJOR="$CUR_MAJOR"
    NEW_MINOR="$CUR_MINOR"
    NEW_PATCH=$((CUR_PATCH + 1))
    NEW_BUILD=$((CUR_BUILD + 1))
    SEMVER_CHANGED=true
    ;;
  minor)
    NEW_MAJOR="$CUR_MAJOR"
    NEW_MINOR=$((CUR_MINOR + 1))
    NEW_PATCH=0
    NEW_BUILD=$((CUR_BUILD + 1))
    SEMVER_CHANGED=true
    ;;
  major)
    NEW_MAJOR=$((CUR_MAJOR + 1))
    NEW_MINOR=0
    NEW_PATCH=0
    NEW_BUILD=$((CUR_BUILD + 1))
    SEMVER_CHANGED=true
    ;;
  *)
    if [[ "$ACTION" =~ ^([0-9]+)\.([0-9]+)\.([0-9]+)$ ]]; then
      NEW_MAJOR="${BASH_REMATCH[1]}"
      NEW_MINOR="${BASH_REMATCH[2]}"
      NEW_PATCH="${BASH_REMATCH[3]}"
      NEW_BUILD=$((CUR_BUILD + 1))
      SEMVER_CHANGED=true
    else
      echo "Erro: argumento inválido '$ACTION'." >&2
      usage
    fi
    ;;
esac

NEW_VERSION="${NEW_MAJOR}.${NEW_MINOR}.${NEW_PATCH}"
NEW_CODE=$(((NEW_MAJOR * 10000 + NEW_MINOR * 100 + NEW_PATCH) * 1000 + NEW_BUILD))

cat > "$VERSION_FILE" <<EOF
# Single Source of Truth for Geekulator versioning (SemVer 2.0.0 + Unique Build Number)
# SemVer (MAJOR.MINOR.PATCH) is bumped ONLY on GitHub Releases:
#   ./scripts/bump-version.sh <patch|minor|major|X.Y.Z>
# Unique build number increments on every build / task:
#   ./scripts/bump-version.sh build
VERSION_MAJOR=${NEW_MAJOR}
VERSION_MINOR=${NEW_MINOR}
VERSION_PATCH=${NEW_PATCH}
VERSION_BUILD=${NEW_BUILD}
VERSION_CODE=${NEW_CODE}
VERSION_CHANNEL=${NEW_CHANNEL}
EOF

if [[ "$SEMVER_CHANGED" == "true" ]]; then
  # Synchronize Rust workspace version in calc-core/Cargo.toml
  if [[ -f "$CARGO_TOML" ]]; then
    sed -i -E "0,/^version = \"[^\"]+\"/s//version = \"${NEW_VERSION}\"/" "$CARGO_TOML"
  fi

  # Synchronize README version badges (README.md & README_BR.md)
  if [[ -x "$ROOT_DIR/scripts/sync-readme-version.sh" ]]; then
    "$ROOT_DIR/scripts/sync-readme-version.sh" >/dev/null
  fi
fi

echo "Versão atualizada: ${CUR_VERSION} (build ${CUR_BUILD}) -> ${NEW_VERSION} (build ${NEW_BUILD}, versionCode=${NEW_CODE}, channel=${NEW_CHANNEL})"
