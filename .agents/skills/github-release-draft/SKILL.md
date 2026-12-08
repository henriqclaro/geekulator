---
name: github-release-draft
description: End-to-end procedure for preparing a Geekulator GitHub Release draft, including SemVer calculation, README version/feature synchronization, curated full changelog with highlights for the in-app updater, signed APK build, and draft publication via scripts/publish-github-release.sh.
---

# GitHub Release Draft Procedure — Geekulator

Use this skill whenever the user asks to prepare a release, bump SemVer for release, update READMEs for a release, or create a GitHub Release draft for Geekulator.

> [!IMPORTANT]
> Releases MUST be created as **Drafts** by default so the user can review the notes and attached signed APK before making them visible to the in-app updater. Never pass `--publish` unless the user explicitly asks to publish.

---

## Preconditions

1. Active branch is `main` with a clean working tree (`git status --porcelain` is empty).
2. GitHub CLI (`gh`) is installed and authenticated (`gh auth status`).
3. Release signing keystore is configured locally for `./scripts/build-release-apk.sh`.

---

## Step 1 — Inspect Accumulated Scope & Choose SemVer Bump

Review all commits since the previous release tag:

```bash
PREV_TAG="$(git describe --tags --abbrev=0)"
git log "${PREV_TAG}..HEAD" --no-merges --oneline
```

Choose the SemVer bump (`MAJOR.MINOR.PATCH`) according to accumulated changes since `PREV_TAG` (unless the user explicitly specifies `X.Y.Z`):

- **`patch` (`X.Y.Z+1`)**: bug fixes (`fix`), visual/style polish (`style`), performance improvements (`perf`), localization updates (`i18n`), or internal refactors (`refactor`).
- **`minor` (`X.Y+1.0`)**: backwards-compatible new features (`feat`), new keypad/workspace capabilities, new formulas, or new math kernel functionality.
- **`major` (`X+1.0.0`)**: breaking architectural/storage changes or explicit major release milestones.

> [!NOTE]
> Between GitHub Releases, everyday tasks only increment `VERSION_BUILD` via `./scripts/bump-version.sh build`. SemVer is bumped **exclusively** here when preparing a GitHub Release.

---

## Step 2 — Bump SemVer & Synchronize Version Files

Run the centralized version bumper:

```bash
./scripts/bump-version.sh <patch|minor|major|X.Y.Z>
```

This automatically updates:
- `version.properties` (`VERSION_MAJOR`, `VERSION_MINOR`, `VERSION_PATCH`, `VERSION_BUILD`, `VERSION_CODE`)
- `calc-core/Cargo.toml` (`[workspace.package].version`)
- Version badges in `README.md` and `README_BR.md` (via `scripts/sync-readme-version.sh`)

Verify badge synchronization:

```bash
./scripts/sync-readme-version.sh --check
```

---

## Step 3 — Update `README.md` and `README_BR.md`

1. **Versioning (mandatory):** Ensure version badges and any versioned links in both `README.md` and `README_BR.md` match `version.properties`.
2. **Notable Features (selective):** Update feature lists/descriptions in **both** `README.md` (English) and `README_BR.md` (Brazilian Portuguese) **if and only if** the release introduces genuinely notable, user-facing headline features (e.g., new major workspace capabilities, significant math engine additions, custom font import, PNG graph export, etc.).
   - Do **not** clutter the READMEs with minor bug fixes, small visual tweaks, or internal refactors.
   - Keep both language files structurally aligned.

---

## Step 4 — Verification Gates & Release Prep Commit

Before creating the tag and draft, ensure all checks pass:

```bash
# If Rust code changed since the last release:
(cd calc-core && cargo test --workspace && cargo clippy --workspace --all-targets -- -D warnings && cargo fmt --all -- --check)

# Android checks:
(cd android && ./gradlew assembleDebug testDebugUnitTest lintDebug)
```

Commit the version bump and any README updates following the repository's Brazilian Portuguese Conventional Commits standard:

```bash
git add version.properties calc-core/Cargo.toml README.md README_BR.md
git commit -m "build(release): preparar versão vX.Y.Z e atualizar READMEs"
```

---

## Step 5 — Author Complete Changelog Notes with Highlights

Create a temporary Markdown notes file (e.g., `/tmp/geekulator-vX.Y.Z-notes.md`) to pass via `--notes-file`.

### Structure & In-App Updater Compatibility

Geekulator's in-app updater (`ReleaseNotesFormatter.extractHighlights`, `maxItems = 8`) extracts the **top bullet items (`- ...`)** from the release body, stripping headings, bold/italic markers, and `Full Changelog` lines.

Therefore, ALWAYS structure the release notes in this exact order:

```markdown
## Highlights

- Concise, user-facing summary of the most impactful change #1
- Concise, user-facing summary of the most impactful change #2
- Concise, user-facing summary of the most impactful change #3
- (Keep 3–6 crisp bullets here so the in-app update popup shows the true headline changes first)

## What's Changed

### Features
- Detailed user-facing description of each new feature

### Improvements & Polish
- Visual, UX, performance, and localization refinements

### Fixes
- Concrete bug fixes included in this release

**Full Changelog**: https://github.com/henriqclaro/geekulator/compare/v<PREV_VERSION>...v<NEW_VERSION>
```

### Guidelines for Great Release Notes
- Write clearly for end users (avoid raw internal class names or commit hashes in `## Highlights`).
- Cover **all** meaningful changes since `PREV_TAG` across the categorized `## What's Changed` subsections so the GitHub Release serves as a complete changelog.
- Keep `## Highlights` concise (1 line per bullet, no nested bullets) so `UpdateAvailableDialog` and Settings render cleanly.

---

## Step 6 — Create the GitHub Release Draft

Run the release publisher script with `--notes-file`:

```bash
./scripts/publish-github-release.sh --notes-file /tmp/geekulator-vX.Y.Z-notes.md
```

What the script executes automatically:
1. Validates `gh` auth, `main` branch, clean working tree, and `./scripts/sync-readme-version.sh --check`.
2. Runs `cargo test --workspace` and `./gradlew testDebugUnitTest lintDebug` (pass `--skip-checks` **only** if you just ran those exact checks on the same `HEAD`).
3. Builds and locally signs `geekulator-vX.Y.Z.apk` + `.sha256` (`--no-bump-build` so `VERSION_BUILD` stays identical to the committed `version.properties`).
4. Creates annotated tag `vX.Y.Z`, pushes `main` and `vX.Y.Z` to `origin`.
5. Uploads the APK and `.sha256` and creates a **Draft** release on GitHub (`--draft`).

Useful flags:
- `--dry-run`: validates preconditions and prints planned commands without pushing or calling GitHub.
- `--publish`: promotes an existing draft to published (ONLY when explicitly requested by the user).

Remove the temporary notes file after creation (`rm -f /tmp/geekulator-vX.Y.Z-notes.md`).

---

## Step 7 — Report Back to the User

Summarize concisely:
- New version (`vX.Y.Z`, `build #N`) and commit hash.
- Whether `README.md` / `README_BR.md` received only badge updates or also notable feature entries.
- Direct URL of the GitHub Draft Release and SHA-256 of the attached APK.
- Reminder that the release is currently in **Draft** state and not yet visible to the in-app updater until published.
