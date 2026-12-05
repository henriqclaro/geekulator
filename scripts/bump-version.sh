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
  grep -E "^${key}=" "$VERSION_FILE" | head -n1 | cut -d'=' -f2- | tr -d '[:space:]'
}

CUR_MAJOR="$(read_prop VERSION_MAJOR)"
CUR_MINOR="$(read_prop VERSION_MINOR)"
CUR_PATCH="$(read_prop VERSION_PATCH)"
CUR_CHANNEL="$(read_prop VERSION_CHANNEL)"
CUR_CHANNEL="${CUR_CHANNEL:-stable}"
CUR_VERSION="${CUR_MAJOR}.${CUR_MINOR}.${CUR_PATCH}"

usage() {
  echo "Uso: $0 <patch|minor|major|X.Y.Z|--sync|--print> [channel]"
  exit 1
}

if [[ $# -lt 1 ]]; then
  usage
fi

ACTION="$1"
NEW_CHANNEL="${2:-$CUR_CHANNEL}"

case "$ACTION" in
  --print)
    CUR_CODE=$((CUR_MAJOR * 10000 + CUR_MINOR * 100 + CUR_PATCH))
    echo "${CUR_VERSION} (code=${CUR_CODE}, channel=${CUR_CHANNEL})"
    exit 0
    ;;
  --sync)
    NEW_MAJOR="$CUR_MAJOR"
    NEW_MINOR="$CUR_MINOR"
    NEW_PATCH="$CUR_PATCH"
    ;;
  patch)
    NEW_MAJOR="$CUR_MAJOR"
    NEW_MINOR="$CUR_MINOR"
    NEW_PATCH=$((CUR_PATCH + 1))
    ;;
  minor)
    NEW_MAJOR="$CUR_MAJOR"
    NEW_MINOR=$((CUR_MINOR + 1))
    NEW_PATCH=0
    ;;
  major)
    NEW_MAJOR=$((CUR_MAJOR + 1))
    NEW_MINOR=0
    NEW_PATCH=0
    ;;
  *)
    if [[ "$ACTION" =~ ^([0-9]+)\.([0-9]+)\.([0-9]+)$ ]]; then
      NEW_MAJOR="${BASH_REMATCH[1]}"
      NEW_MINOR="${BASH_REMATCH[2]}"
      NEW_PATCH="${BASH_REMATCH[3]}"
    else
      echo "Erro: argumento inválido '$ACTION'." >&2
      usage
    fi
    ;;
esac

NEW_VERSION="${NEW_MAJOR}.${NEW_MINOR}.${NEW_PATCH}"
NEW_CODE=$((NEW_MAJOR * 10000 + NEW_MINOR * 100 + NEW_PATCH))

cat > "$VERSION_FILE" <<EOF
# Single Source of Truth for Geekulator versioning (SemVer 2.0.0)
# Update via: ./scripts/bump-version.sh <patch|minor|major|X.Y.Z>
VERSION_MAJOR=${NEW_MAJOR}
VERSION_MINOR=${NEW_MINOR}
VERSION_PATCH=${NEW_PATCH}
VERSION_CODE=${NEW_CODE}
VERSION_CHANNEL=${NEW_CHANNEL}
EOF

# Synchronize Rust workspace version in calc-core/Cargo.toml
if [[ -f "$CARGO_TOML" ]]; then
  sed -i -E "0,/^version = \"[^\"]+\"/s//version = \"${NEW_VERSION}\"/" "$CARGO_TOML"
fi

# Synchronize README version badges (README.md & README_BR.md)
if [[ -x "$ROOT_DIR/scripts/sync-readme-version.sh" ]]; then
  "$ROOT_DIR/scripts/sync-readme-version.sh" >/dev/null
fi

echo "Versão atualizada: ${CUR_VERSION} -> ${NEW_VERSION} (versionCode=${NEW_CODE}, channel=${NEW_CHANNEL})"
