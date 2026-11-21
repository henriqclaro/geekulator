#!/usr/bin/env python3
"""Opaque-box static, XML, ELF, APK, and architectural checks for Geekulator Phase 0 E2E."""

from __future__ import annotations

import argparse
import glob
import os
import re
import subprocess
import sys
import tomllib
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path


def fail(msg: str) -> int:
    print(f"FAIL: {msg}", file=sys.stderr)
    return 1


def _match_rust_raw_string(src: str, pos: int) -> int | None:
    """If src[pos:] starts a Rust raw string (r#*"..."#*, br#*, cr#*), return end index."""
    n = len(src)
    if pos > 0 and (src[pos - 1].isalnum() or src[pos - 1] == "_"):
        return None
    j = pos
    if src[j] in ("b", "c") and j + 1 < n and src[j + 1] == "r":
        j += 2
    elif src[j] == "r":
        j += 1
    else:
        return None
    hashes = 0
    while j < n and src[j] == "#":
        hashes += 1
        j += 1
    if j >= n or src[j] != '"':
        return None
    j += 1
    closer = '"' + ("#" * hashes)
    end = src.find(closer, j)
    return n if end == -1 else end + len(closer)


def _match_rust_char_literal(src: str, pos: int) -> int | None:
    """If src[pos:] starts a Rust char/byte-char literal ('x', '\\n', b'x'), return end index."""
    n = len(src)
    j = pos
    if src[j] == "b" and j + 1 < n and src[j + 1] == "'":
        if j > 0 and (src[j - 1].isalnum() or src[j - 1] == "_"):
            return None
        j += 1
    elif src[j] != "'":
        return None
    m = re.match(r"'(?:[^'\\\n\r]|\\(?:u\{[0-9A-Fa-f_]+\}|x[0-9A-Fa-f]{2}|[^\n\r]))'", src[j:])
    if m:
        return j + m.end()
    return None


def strip_rust_comments_and_tests(src: str) -> str:
    """Lex Rust source to strip //, nested /* */ comments, and #[cfg(test)] items accurately."""
    n = len(src)
    i = 0
    out: list[str] = []
    # State for #[cfg(test)] stripping outside strings/chars/comments
    recent_code: list[str] = []
    saw_cfg_test_attr = False
    in_cfg_test = False
    depth = 0
    cfg_test_re = re.compile(r"#\s*\[\s*cfg\s*\(\s*test\s*\)\s*\]\Z")

    def emit(ch: str) -> None:
        if not saw_cfg_test_attr and not in_cfg_test:
            out.append(ch)

    while i < n:
        ch = src[i]
        # 1. Line comment
        if ch == "/" and i + 1 < n and src[i + 1] == "/":
            i += 2
            while i < n and src[i] != "\n":
                i += 1
            continue

        # 2. Nested block comment
        if ch == "/" and i + 1 < n and src[i + 1] == "*":
            i += 2
            cdepth = 1
            while i < n and cdepth > 0:
                if src[i] == "/" and i + 1 < n and src[i + 1] == "*":
                    cdepth += 1
                    i += 2
                elif src[i] == "*" and i + 1 < n and src[i + 1] == "/":
                    cdepth -= 1
                    i += 2
                else:
                    if src[i] == "\n":
                        emit("\n")
                    i += 1
            continue

        # 3. Raw string literal (r"...", r#"..."#, br#"..."#, cr#"..."#)
        raw_end = _match_rust_raw_string(src, i)
        if raw_end is not None:
            lit = src[i:raw_end]
            if not saw_cfg_test_attr and not in_cfg_test:
                out.append(lit)
            i = raw_end
            continue

        # 4. Normal / byte / c string literal ("...", b"...", c"...")
        if ch == '"' or (
            ch in ("b", "c")
            and i + 1 < n
            and src[i + 1] == '"'
            and (i == 0 or not (src[i - 1].isalnum() or src[i - 1] == "_"))
        ):
            start = i
            i += 2 if ch in ("b", "c") else 1
            while i < n:
                if src[i] == "\\":
                    i += 2
                elif src[i] == '"':
                    i += 1
                    break
                else:
                    i += 1
            if not saw_cfg_test_attr and not in_cfg_test:
                out.append(src[start:i])
            continue

        # 5. Char literal ('x', '\n', b'x') — skip lifetimes ('a)
        char_end = _match_rust_char_literal(src, i)
        if char_end is not None:
            if not saw_cfg_test_attr and not in_cfg_test:
                out.append(src[i:char_end])
            i = char_end
            continue

        # 6. Normal code character
        if in_cfg_test:
            if ch == "{":
                depth += 1
            elif ch == "}":
                depth -= 1
                if depth <= 0:
                    in_cfg_test = False
                    saw_cfg_test_attr = False
            i += 1
            continue

        if saw_cfg_test_attr:
            if ch == "{":
                in_cfg_test = True
                depth = 1
            elif ch == ";":
                saw_cfg_test_attr = False
            i += 1
            continue

        out.append(ch)
        recent_code.append(ch)
        if len(recent_code) > 64:
            del recent_code[:-64]
        if ch == "]":
            tail = "".join(recent_code)
            m_cfg = cfg_test_re.search(tail)
            if m_cfg:
                # Roll back emitted #[cfg(test)] attribute
                del out[-len(m_cfg.group(0)):]
                recent_code.clear()
                saw_cfg_test_attr = True
        i += 1

    return "".join(out)


def _skip_kotlin_template_expr(text: str, pos: int, skip_comments: bool = False) -> int:
    """Skip ${...} interpolation inside a Kotlin string literal; pos is just after '${'."""
    n = len(text)
    depth = 1
    i = pos
    while i < n and depth > 0:
        if skip_comments and text[i] == "/" and i + 1 < n and text[i + 1] == "/":
            i += 2
            while i < n and text[i] != "\n":
                i += 1
            continue
        if skip_comments and text[i] == "/" and i + 1 < n and text[i + 1] == "*":
            i += 2
            cdepth = 1
            while i < n and cdepth > 0:
                if text[i] == "/" and i + 1 < n and text[i + 1] == "*":
                    cdepth += 1
                    i += 2
                elif text[i] == "*" and i + 1 < n and text[i + 1] == "/":
                    cdepth -= 1
                    i += 2
                else:
                    i += 1
            continue
        lit_end = _skip_kotlin_literal(text, i, skip_comments=skip_comments)
        if lit_end is not None:
            i = lit_end
            continue
        if text[i] == "{":
            depth += 1
        elif text[i] == "}":
            depth -= 1
            if depth == 0:
                return i + 1
        i += 1
    return n


def _skip_kotlin_literal(text: str, pos: int, skip_comments: bool = False) -> int | None:
    """If text[pos:] starts a Kotlin string or char literal (with ${...} templates), return end index."""
    n = len(text)
    if text[pos : pos + 3] == '"""':
        i = pos + 3
        while i < n:
            if text[i : i + 2] == "${":
                i = _skip_kotlin_template_expr(text, i + 2, skip_comments=skip_comments)
            elif text[i : i + 3] == '"""':
                i += 3
                while i < n and text[i] == '"':
                    i += 1
                return i
            else:
                i += 1
        return n
    if text[pos] == '"':
        i = pos + 1
        while i < n:
            if text[i] == "\\":
                i += 2
            elif text[i : i + 2] == "${":
                i = _skip_kotlin_template_expr(text, i + 2, skip_comments=skip_comments)
            elif text[i] == '"':
                return i + 1
            else:
                i += 1
        return n
    if text[pos] == "'":
        i = pos + 1
        while i < n:
            if text[i] == "\\":
                i += 2
            elif text[i] == "'" or text[i] == "\n":
                return i + 1
            else:
                i += 1
        return n
    return None


def strip_kotlin_comments(src: str) -> str:
    """Strip // and nested /* */ Kotlin comments while preserving string/char literals."""
    n = len(src)
    i = 0
    out: list[str] = []
    while i < n:
        ch = src[i]
        # Line comment
        if ch == "/" and i + 1 < n and src[i + 1] == "/":
            i += 2
            while i < n and src[i] != "\n":
                i += 1
            continue
        # Nested block comment
        if ch == "/" and i + 1 < n and src[i + 1] == "*":
            i += 2
            cdepth = 1
            while i < n and cdepth > 0:
                if src[i] == "/" and i + 1 < n and src[i + 1] == "*":
                    cdepth += 1
                    i += 2
                elif src[i] == "*" and i + 1 < n and src[i + 1] == "/":
                    cdepth -= 1
                    i += 2
                else:
                    if src[i] == "\n":
                        out.append("\n")
                    i += 1
            continue
        # String or char literal (preserving nested ${...} templates)
        lit_end = _skip_kotlin_literal(src, i, skip_comments=True)
        if lit_end is not None:
            out.append(src[i:lit_end])
            i = lit_end
            continue
        out.append(ch)
        i += 1
    return "".join(out)


def cmd_check_workspace_toml(args: argparse.Namespace) -> int:
    repo = Path(args.repo)
    cargo_toml = repo / "calc-core" / "Cargo.toml"
    if not cargo_toml.is_file():
        return fail(f"Missing {cargo_toml}")
    data = tomllib.loads(cargo_toml.read_text(encoding="utf-8"))
    ws = data.get("workspace")
    if not isinstance(ws, dict):
        return fail("calc-core/Cargo.toml missing [workspace] table")
    if ws.get("resolver") != "2":
        return fail(f"Expected workspace.resolver = '2', got {ws.get('resolver')!r}")
    members = ws.get("members", [])
    joined = " ".join(str(m) for m in members)
    for crate in ("math-kernel", "calc-ffi", "calc-cli"):
        if crate not in joined:
            return fail(f"Workspace members missing '{crate}': {members}")
        crate_toml = repo / "calc-core" / "crates" / crate / "Cargo.toml"
        if not crate_toml.is_file():
            # Fallback: check matching member path
            matched = [
                repo / "calc-core" / m / "Cargo.toml"
                for m in members
                if crate in str(m)
            ]
            if not any(p.is_file() for p in matched):
                return fail(f"Missing Cargo.toml for member '{crate}'")
    return 0


def cmd_check_math_kernel_isolation(args: argparse.Namespace) -> int:
    repo = Path(args.repo)
    mk_toml = repo / "calc-core" / "crates" / "math-kernel" / "Cargo.toml"
    if not mk_toml.is_file():
        return fail(f"Missing {mk_toml}")
    data = tomllib.loads(mk_toml.read_text(encoding="utf-8"))
    deps = set(data.get("dependencies", {}).keys())
    deps.update(data.get("dev-dependencies", {}).keys())
    deps.update(data.get("build-dependencies", {}).keys())

    forbidden = ("uniffi", "jni", "ndk", "android", "clap")
    for bad in forbidden:
        for dep in deps:
            if bad in dep.lower():
                return fail(f"math-kernel Cargo.toml has forbidden dependency '{dep}'")

    if not any(d.startswith("dashu") for d in data.get("dependencies", {}).keys()):
        return fail("math-kernel Cargo.toml missing dashu dependency")
    if "thiserror" not in data.get("dependencies", {}):
        return fail("math-kernel Cargo.toml missing thiserror dependency")

    if args.tree_file and Path(args.tree_file).is_file():
        tree_txt = Path(args.tree_file).read_text(encoding="utf-8", errors="replace").lower()
        for bad in ("uniffi", "jni", "ndk", "android", "clap"):
            if re.search(rf"\b{bad}\b", tree_txt):
                return fail(f"cargo tree for math-kernel contains forbidden crate/feature '{bad}'")
    return 0


def cmd_check_gitignore(args: argparse.Namespace) -> int:
    repo = Path(args.repo)
    gi = repo / ".gitignore"
    if not gi.is_file():
        return fail(f"Missing root {gi}")
    lines = [
        line.strip()
        for line in gi.read_text(encoding="utf-8", errors="replace").splitlines()
        if line.strip() and not line.strip().startswith("#")
    ]
    valid_patterns = ("calc-core/target", "/calc-core/target", "/calc-core/target/", "calc-core/target/", "target/", "/target/")
    if not any(any(p in line for p in valid_patterns) for line in lines):
        return fail(f"Root .gitignore does not ignore calc-core/target/: {lines}")
    return 0


def is_prose_sentence(literal: str) -> bool:
    s = literal.strip()
    if not s:
        return False
    # Strip format placeholders like {0}, {kind:?}, {position}
    cleaned = re.sub(r"\{[^}]*\}", " ", s)
    # Count space-separated natural-language prose words (pure alphabetic + optional punctuation, >=2 letters),
    # while allowing structured key=value tokens like "kind={kind:?}, pos={position}" or single identifiers.
    space_words = [
        w
        for w in cleaned.split()
        if re.fullmatch(r"[A-Za-z][A-Za-z.,!?;:'\"-]*", w)
        and len(re.findall(r"[A-Za-z]", w)) >= 2
    ]
    if len(space_words) >= 2:
        return True
    return False


def cmd_rust_error_prose(args: argparse.Namespace) -> int:
    repo = Path(args.repo)
    crates = [
        repo / "calc-core" / "crates" / "math-kernel" / "src",
        repo / "calc-core" / "crates" / "calc-ffi" / "src",
    ]
    rs_files: list[Path] = []
    for c in crates:
        if c.is_dir():
            rs_files.extend(sorted(c.rglob("*.rs")))
    if not rs_files:
        return fail("No Rust source files found under math-kernel/src or calc-ffi/src")

    error_lit_re = re.compile(
        r'#\s*\[\s*error\s*\(\s*(?:r(#*)"(.*?)"\1|"((?:[^"\\]|\\.)*)")',
        re.DOTALL,
    )
    for rs in rs_files:
        src = strip_rust_comments_and_tests(rs.read_text(encoding="utf-8", errors="replace"))
        for m in error_lit_re.finditer(src):
            lit = m.group(2) if m.group(2) is not None else m.group(3)
            if is_prose_sentence(lit):
                return fail(f"Hardcoded English prose in #[error(...)] at {rs}: {lit!r}")
    return 0


def cmd_rust_ffi_boundary(args: argparse.Namespace) -> int:
    repo = Path(args.repo)
    ffi_dir = repo / "calc-core" / "crates" / "calc-ffi"
    if not ffi_dir.is_dir():
        return fail(f"Missing {ffi_dir}")

    ffi_toml = ffi_dir / "Cargo.toml"
    if not ffi_toml.is_file():
        return fail(f"Missing {ffi_toml}")
    toml_data = tomllib.loads(ffi_toml.read_text(encoding="utf-8"))
    crate_types = toml_data.get("lib", {}).get("crate-type", [])
    if "cdylib" not in crate_types:
        return fail(f"calc-ffi/Cargo.toml [lib].crate-type must include 'cdylib', got {crate_types}")

    uniffi_toml = ffi_dir / "uniffi.toml"
    if not uniffi_toml.is_file():
        return fail(f"Missing {uniffi_toml}")
    ut = tomllib.loads(uniffi_toml.read_text(encoding="utf-8"))
    kt = ut.get("bindings", {}).get("kotlin", {})
    if kt.get("package_name") != "com.geekulator.app.ffi":
        return fail(f"uniffi.toml package_name expected 'com.geekulator.app.ffi', got {kt.get('package_name')!r}")
    if kt.get("cdylib_name") != "calc_ffi":
        return fail(f"uniffi.toml cdylib_name expected 'calc_ffi', got {kt.get('cdylib_name')!r}")
    if kt.get("android") is not True:
        return fail(f"uniffi.toml android expected true, got {kt.get('android')!r}")

    rs_files = sorted((ffi_dir / "src").rglob("*.rs"))
    if not rs_files:
        return fail("No .rs files found in calc-ffi/src")
    all_src = "\n".join(
        strip_rust_comments_and_tests(f.read_text(encoding="utf-8", errors="replace"))
        for f in rs_files
    )
    if "uniffi::export" not in all_src and "derive(uniffi::" not in all_src:
        return fail("calc-ffi/src does not use UniFFI proc-macros (#[uniffi::export] / #[derive(uniffi::*)])")
    for bad in ("JNIEnv", "jni::", "Java_com_", 'extern "system"'):
        if bad in all_src:
            return fail(f"Manual JNI construct '{bad}' forbidden in calc-ffi/src")
    return 0


def cmd_rust_no_debug_logs(args: argparse.Namespace) -> int:
    repo = Path(args.repo)
    crates = [
        repo / "calc-core" / "crates" / "math-kernel" / "src",
        repo / "calc-core" / "crates" / "calc-ffi" / "src",
    ]
    rs_files: list[Path] = []
    for c in crates:
        if c.is_dir():
            rs_files.extend(sorted(c.rglob("*.rs")))
    if not rs_files:
        return fail("No Rust source files found under math-kernel/src or calc-ffi/src")

    for rs in rs_files:
        src = strip_rust_comments_and_tests(rs.read_text(encoding="utf-8", errors="replace"))
        for pat in (r"\bprintln!\s*\(", r"\beprintln!\s*\(", r"\bdbg!\s*\("):
            m = re.search(pat, src)
            if m:
                return fail(f"Forbidden debug macro matching /{pat}/ in non-test code of {rs}")
    return 0


def cmd_verify_elf(args: argparse.Namespace) -> int:
    so_path = Path(args.file)
    if not so_path.is_file() or so_path.stat().st_size == 0:
        return fail(f"Missing or empty shared library: {so_path}")

    env = dict(os.environ, LC_ALL="C")
    hdr = subprocess.run(["readelf", "-h", str(so_path)], capture_output=True, text=True, env=env)
    if hdr.returncode != 0:
        return fail(f"readelf -h failed on {so_path}: {hdr.stderr.strip()}")
    out = hdr.stdout
    if "ELF64" not in out:
        return fail(f"{so_path} is not ELF64")
    if not re.search(r"Type:\s+DYN", out):
        return fail(f"{so_path} is not DYN shared object")

    if args.arch == "arm64":
        if not re.search(r"Machine:\s+AArch64", out):
            return fail(f"{so_path} Machine is not AArch64")
    elif args.arch == "x86_64":
        if not re.search(r"Machine:\s+Advanced Micro Devices X86-64", out):
            return fail(f"{so_path} Machine is not Advanced Micro Devices X86-64")

    if args.check_bionic:
        dyn = subprocess.run(["readelf", "-d", str(so_path)], capture_output=True, text=True, env=env)
        if dyn.returncode != 0:
            return fail(f"readelf -d failed on {so_path}")
        needed = re.findall(r"\(NEEDED\)\s+Shared library:\s+\[([^\]]+)\]", dyn.stdout)
        allowed = {"libc.so", "libm.so", "libdl.so", "liblog.so", "libandroid.so", "libc++_shared.so"}
        for lib in needed:
            if "libc.so.6" in lib or "ld-linux" in lib:
                return fail(f"{so_path} links against host glibc library '{lib}'")
            if lib not in allowed:
                return fail(f"{so_path} links unexpected shared library '{lib}' (allowed: {sorted(allowed)})")

    if args.check_symbols:
        syms = subprocess.run(["readelf", "--dyn-syms", "--wide", str(so_path)], capture_output=True, text=True, env=env)
        if syms.returncode != 0:
            return fail(f"readelf --dyn-syms failed on {so_path}")
        if not re.search(r"(uniffi_|ffi_calc_ffi)", syms.stdout):
            return fail(f"{so_path} missing exported UniFFI symbols (uniffi_* / ffi_calc_ffi*)")
    return 0


def cmd_verify_calc_ffi_kt(args: argparse.Namespace) -> int:
    repo = Path(args.repo)
    kt_path = repo / "android" / "app" / "src" / "main" / "java" / "com" / "geekulator" / "app" / "ffi" / "calc_ffi.kt"
    if not kt_path.is_file():
        found = list((repo / "android" / "app" / "src" / "main" / "java").rglob("calc_ffi.kt"))
        return fail(f"Missing {kt_path} (found elsewhere: {[str(p) for p in found]})")

    text = kt_path.read_text(encoding="utf-8", errors="replace")
    required = ["package com.geekulator.app.ffi", "calc_ffi", "CalcEngine", "CancelHandle", "EvalResult", "evaluatePreview", "commitExpression"]
    for tok in required:
        if tok not in text:
            return fail(f"{kt_path} missing expected contract symbol '{tok}'")
    if args.strict_integrity:
        stripped = strip_kotlin_comments(text)
        if "TODO(" in stripped or "TODO:" in stripped:
            return fail(f"{kt_path} contains TODO stub")
        if "uniffi" not in text.lower():
            return fail(f"{kt_path} lacks UniFFI API version/checksum markers")
    return 0


def _parse_major_minor(ver: str) -> tuple[int, int] | None:
    m = re.match(r"^\s*(\d+)\.(\d+)", ver)
    if not m:
        return None
    return int(m.group(1)), int(m.group(2))


def _resolve_toml_version(entry_ver: object, versions: dict[str, object]) -> str | None:
    if isinstance(entry_ver, str):
        return entry_ver
    if isinstance(entry_ver, dict):
        ref = entry_ver.get("ref")
        if isinstance(ref, str):
            ref_val = versions.get(ref)
            if isinstance(ref_val, str):
                return ref_val
            if isinstance(ref_val, dict):
                return _resolve_toml_version(ref_val, versions)
        for key in ("strictly", "require", "prefer"):
            v = entry_ver.get(key)
            if isinstance(v, str):
                return v
    return None


def cmd_gradle_deps(args: argparse.Namespace) -> int:
    repo = Path(args.repo)
    toml_path = repo / "android" / "gradle" / "libs.versions.toml"
    build_path = repo / "android" / "app" / "build.gradle.kts"
    if not toml_path.is_file() or not build_path.is_file():
        return fail("Missing libs.versions.toml or app/build.gradle.kts")

    toml_text = toml_path.read_text(encoding="utf-8")
    build_text = build_path.read_text(encoding="utf-8")
    combined = toml_text + "\n" + build_text
    checks = [
        (r"net\.java\.dev\.jna", "net.java.dev.jna:jna"),
        (r"@aar|artifactType\s*=\s*\"aar\"|jna.*aar", "JNA @aar packaging"),
        (r"material3", "androidx.compose.material3"),
        (r"graphics-shapes|graphics\.shapes|graphicsShapes", "androidx.graphics:graphics-shapes"),
        (r"lifecycle-viewmodel-compose|lifecycle\.viewmodel\.compose|lifecycleViewmodelCompose", "lifecycle-viewmodel-compose"),
        (r"\bjunit\b", "junit"),
        (r"kotlinx-coroutines-test|coroutines\.test|coroutinesTest", "kotlinx-coroutines-test"),
    ]
    for pat, label in checks:
        if not re.search(pat, combined):
            return fail(f"Gradle dependency config missing '{label}'")

    try:
        toml_data = tomllib.loads(toml_text)
    except tomllib.TOMLDecodeError as exc:
        return fail(f"Invalid TOML in {toml_path}: {exc}")

    versions = toml_data.get("versions", {})
    if not isinstance(versions, dict):
        versions = {}
    libraries = toml_data.get("libraries", {})
    if not isinstance(libraries, dict):
        libraries = {}

    material3_versions: list[str] = []
    bom_versions: list[str] = []

    for ver in re.findall(r'androidx\.compose\.material3:material3:([^"\s),]+)', build_text):
        material3_versions.append(ver)
    for ver in re.findall(r'androidx\.compose:compose-bom:([^"\s),]+)', build_text):
        bom_versions.append(ver)

    for lib in libraries.values():
        if isinstance(lib, str):
            if lib.startswith("androidx.compose.material3:material3:"):
                material3_versions.append(lib.split(":", 2)[2])
            elif lib.startswith("androidx.compose:compose-bom:"):
                bom_versions.append(lib.split(":", 2)[2])
        elif isinstance(lib, dict):
            mod = str(lib.get("module", ""))
            grp = str(lib.get("group", ""))
            name = str(lib.get("name", ""))
            if mod == "androidx.compose.material3:material3" or (grp == "androidx.compose.material3" and name == "material3"):
                if "version" in lib:
                    resolved = _resolve_toml_version(lib["version"], versions)
                    if resolved:
                        material3_versions.append(resolved)
            elif mod == "androidx.compose:compose-bom" or (grp == "androidx.compose" and name == "compose-bom"):
                if "version" in lib:
                    resolved = _resolve_toml_version(lib["version"], versions)
                    if resolved:
                        bom_versions.append(resolved)

    for k, v in versions.items():
        kl = k.lower().replace("-", "").replace("_", "")
        if kl in ("material3", "material3version", "composematerial3"):
            resolved = _resolve_toml_version(v, versions)
            if resolved and resolved not in material3_versions:
                material3_versions.append(resolved)
        elif kl in ("composebom", "composebomversion"):
            resolved = _resolve_toml_version(v, versions)
            if resolved and resolved not in bom_versions:
                bom_versions.append(resolved)

    # Explicit material3 version overrides Compose BOM; reject any declared material3 < 1.5.0
    if material3_versions:
        for ver in material3_versions:
            parsed = _parse_major_minor(ver)
            if parsed is None or parsed < (1, 5):
                return fail(f"Material 3 explicit version '{ver}' is below required 1.5.0+")
        return 0

    # Otherwise material3 relies on Compose BOM (must be 2026.x+)
    if bom_versions:
        for ver in bom_versions:
            parsed = _parse_major_minor(ver)
            if parsed is None or parsed[0] < 2026:
                return fail(f"Compose BOM version '{ver}' is below required 2026.x+")
        return 0

    return fail("Material 3 1.5.0+ (or 2026.x Compose BOM) not configured in libs.versions.toml / build.gradle.kts")


def cmd_gradle_config(args: argparse.Namespace) -> int:
    repo = Path(args.repo)
    build_path = repo / "android" / "app" / "build.gradle.kts"
    if not build_path.is_file():
        return fail(f"Missing {build_path}")
    text = build_path.read_text(encoding="utf-8")
    if "arm64-v8a" not in text or "x86_64" not in text:
        return fail("app/build.gradle.kts missing abiFilters for arm64-v8a and x86_64")
    if not re.search(r"MissingTranslation|ExtraTranslation", text):
        return fail("app/build.gradle.kts missing lint MissingTranslation/ExtraTranslation enforcement")

    if args.check_minsdk_match:
        m_sdk = re.search(r"minSdk\s*=\s*(\d+)", text)
        if not m_sdk:
            return fail("Could not parse minSdk in app/build.gradle.kts")
        script = repo / "scripts" / "build-rust-android.sh"
        if not script.is_file():
            return fail(f"Missing {script}")
        stext = script.read_text(encoding="utf-8")
        m_ndk = re.search(r"(?:-[pP]|--platform(?:=|\s+))\s*(\d+)", stext)
        if not m_ndk:
            return fail("Could not parse -P/-p/--platform <platform> flag in scripts/build-rust-android.sh")
        if m_sdk.group(1) != m_ndk.group(1):
            return fail(f"minSdk ({m_sdk.group(1)}) != cargo-ndk platform ({m_ndk.group(1)})")
    return 0


def cmd_verify_apk(args: argparse.Namespace) -> int:
    apk = Path(args.apk)
    if not apk.is_file() or apk.stat().st_size == 0:
        return fail(f"Missing or empty APK: {apk}")
    try:
        with zipfile.ZipFile(apk, "r") as zf:
            infos = {zi.filename: zi for zi in zf.infolist()}
            for abi in ("arm64-v8a", "x86_64"):
                entry = f"lib/{abi}/libcalc_ffi.so"
                if entry not in infos or infos[entry].file_size == 0:
                    return fail(f"APK missing or empty native library '{entry}'")
            if args.check_excluded_abis:
                for name in infos:
                    if name.startswith("lib/armeabi-v7a/") or name.startswith("lib/x86/"):
                        return fail(f"APK contains excluded ABI entry '{name}'")
            if args.check_jna:
                has_jna = any("com/sun/jna" in n for n in infos)
                has_ffi = any("com/geekulator/app/ffi" in n for n in infos)
                if not (has_jna and has_ffi):
                    # Also scan classes*.dex descriptors
                    dex_bytes = b"".join(zf.read(n) for n in infos if re.match(r"classes\d*\.dex$", n))
                    if b"com/sun/jna" in dex_bytes:
                        has_jna = True
                    if b"com/geekulator/app/ffi" in dex_bytes:
                        has_ffi = True
                if not has_jna:
                    return fail("APK missing JNA classes (com/sun/jna)")
                if not has_ffi:
                    return fail("APK missing UniFFI generated classes (com/geekulator/app/ffi)")
    except zipfile.BadZipFile as exc:
        return fail(f"Invalid APK zip {apk}: {exc}")
    return 0


def cmd_junit_xml(args: argparse.Namespace) -> int:
    results_dir = Path(args.dir)
    if not results_dir.is_dir():
        return fail(f"Missing JUnit results directory: {results_dir}")
    files = sorted(Path(p) for p in glob.glob(str(results_dir / args.pattern)))
    if not files:
        return fail(f"No JUnit XML files matching '{args.pattern}' in {results_dir}")

    total_tests = 0
    total_failures = 0
    total_errors = 0
    total_skipped = 0
    for f in files:
        try:
            root = ET.parse(f).getroot()
        except ET.ParseError as exc:
            return fail(f"Malformed XML {f}: {exc}")
        suites = [root] if root.tag == "testsuite" else root.findall(".//testsuite")
        if not suites:
            return fail(f"No <testsuite> elements found in {f}")
        for s in suites:
            suite_tests = int(s.attrib.get("tests", "0"))
            if suite_tests < args.min_tests:
                return fail(
                    f"Expected >= {args.min_tests} executed tests in {f} "
                    f"(testsuite={s.attrib.get('name', '?')!r}), got {suite_tests}"
                )
            total_tests += suite_tests
            total_failures += int(s.attrib.get("failures", "0"))
            total_errors += int(s.attrib.get("errors", "0"))
            total_skipped += int(s.attrib.get("skipped", "0"))

    if total_tests < args.min_tests:
        return fail(f"Expected >= {args.min_tests} executed tests in {results_dir}/{args.pattern}, got {total_tests}")
    if total_failures > 0 or total_errors > 0 or total_skipped > 0:
        return fail(
            f"JUnit failures/errors/skipped > 0 in {results_dir}/{args.pattern}: "
            f"tests={total_tests} failures={total_failures} errors={total_errors} skipped={total_skipped}"
        )
    return 0


def cmd_lint_xml(args: argparse.Namespace) -> int:
    lint_file = Path(args.file)
    if not lint_file.is_file():
        return fail(f"Missing lint report: {lint_file}")
    try:
        root = ET.parse(lint_file).getroot()
    except ET.ParseError as exc:
        return fail(f"Malformed lint XML {lint_file}: {exc}")

    bad: list[str] = []
    for issue in root.findall(".//issue"):
        sev = issue.attrib.get("severity", "")
        iid = issue.attrib.get("id", "")
        if sev in ("Error", "Fatal") or iid in ("MissingTranslation", "ExtraTranslation"):
            bad.append(f"{iid}({sev})")
    if bad:
        return fail(f"Lint errors found in {lint_file}: {', '.join(bad)}")
    return 0


def parse_strings_xml(path: Path) -> tuple[dict[str, tuple[str, bool]], list[str]]:
    tree = ET.parse(path)
    root = tree.getroot()
    entries: dict[str, tuple[str, bool]] = {}
    dups: list[str] = []
    for elem in root.findall("string"):
        name = elem.attrib.get("name")
        if not name:
            continue
        if name in entries:
            dups.append(name)
        text = "".join(elem.itertext())
        translatable = elem.attrib.get("translatable", "true").lower() != "false"
        entries[name] = (text, translatable)
    return entries, dups


FORMAT_SPEC_RE = re.compile(
    r"%(\d+\$)?[-#+0,(]*\d*(?:\.\d+)?(?:[bBhHsScCdoxXeEfgGaA]|[tT][A-Za-z])"
)
POSITIONAL_SPEC_RE = re.compile(r"^%\d+\$")


def extract_format_specs(val: str) -> list[str]:
    # Consume literal %% escapes first so "100%%safe" does not produce %s
    cleaned = val.replace("%%", "")
    return [m.group(0) for m in FORMAT_SPEC_RE.finditer(cleaned)]


def cmd_strings_parity(args: argparse.Namespace) -> int:
    repo = Path(args.repo)
    en_path = repo / "android" / "app" / "src" / "main" / "res" / "values" / "strings.xml"
    pt_path = repo / "android" / "app" / "src" / "main" / "res" / "values-pt-rBR" / "strings.xml"
    for p in (en_path, pt_path):
        if not p.is_file():
            return fail(f"Missing strings file: {p}")

    try:
        en_map, en_dups = parse_strings_xml(en_path)
        pt_map, pt_dups = parse_strings_xml(pt_path)
    except ET.ParseError as exc:
        return fail(f"Invalid strings.xml XML: {exc}")

    if en_dups or pt_dups:
        return fail(f"Duplicate string keys found: en={en_dups}, pt-rBR={pt_dups}")

    if args.mode == "keys":
        en_trans = {k for k, (_, tr) in en_map.items() if tr}
        pt_keys = set(pt_map.keys())
        missing = sorted(en_trans - pt_keys)
        extra = sorted(pt_keys - set(en_map.keys()))
        if missing or extra:
            return fail(f"strings.xml key mismatch: missing_in_pt={missing}, extra_in_pt={extra}")
        for k, (val, _) in list(en_map.items()) + list(pt_map.items()):
            if not val.strip():
                return fail(f"Empty string value for key '{k}'")
        if len(en_map) <= 1:
            return fail("values/strings.xml only has app_name; Phase 0 localized error strings missing")
        return 0

    if args.mode == "formats":
        translated_diffs = 0
        for k, (en_val, tr) in en_map.items():
            if not tr or k not in pt_map:
                continue
            pt_val, _ = pt_map[k]
            en_specs = extract_format_specs(en_val)
            pt_specs = extract_format_specs(pt_val)
            both_positional = (
                bool(en_specs or pt_specs)
                and all(POSITIONAL_SPEC_RE.match(s) for s in en_specs)
                and all(POSITIONAL_SPEC_RE.match(s) for s in pt_specs)
            )
            mismatch = (
                sorted(en_specs) != sorted(pt_specs)
                if both_positional
                else en_specs != pt_specs
            )
            if mismatch:
                return fail(f"Format specifier mismatch for key '{k}': en={en_specs} vs pt-rBR={pt_specs}")
            if k != "app_name" and en_val.strip() != pt_val.strip():
                translated_diffs += 1
        if translated_diffs == 0:
            return fail("No translated strings differ between values/strings.xml and values-pt-rBR/strings.xml")
        return 0

    if args.mode == "apostrophes":
        for p, entries in ((en_path, en_map), (pt_path, pt_map)):
            for k, (val, _) in entries.items():
                stripped = val.strip()
                if stripped.startswith('"') and stripped.endswith('"'):
                    continue
                if re.search(r"(?<!\\)'", val):
                    return fail(f"Unescaped single apostrophe in {p} key '{k}': {val!r}")
        return 0

    return fail(f"Unknown strings-parity mode: {args.mode}")


def _skip_kotlin_balanced(text: str, pos: int, open_ch: str, close_ch: str) -> int:
    """Skip balanced open_ch..close_ch in comment-stripped Kotlin text, ignoring literals."""
    n = len(text)
    depth = 0
    i = pos
    while i < n:
        lit_end = _skip_kotlin_literal(text, i)
        if lit_end is not None:
            i = lit_end
            continue
        if text[i] == open_ch:
            depth += 1
        elif text[i] == close_ch:
            depth -= 1
            if depth <= 0:
                return i + 1
        i += 1
    return n


def _extract_kotlin_expr_body(text: str, pos: int) -> tuple[str, int]:
    """Extract a single-expression Kotlin body starting after '=' up to statement end."""
    n = len(text)
    i = pos
    while i < n and text[i].isspace():
        i += 1
    start = i
    depth = 0
    cont_next_re = re.compile(r"(?:\.|[?:]=|\?:|\?\s*:|&&|\|\||[+\-*/%]|==|!=|<=|>=|else\b)")
    while i < n:
        lit_end = _skip_kotlin_literal(text, i)
        if lit_end is not None:
            i = lit_end
            continue
        ch = text[i]
        if ch in "([{":
            depth += 1
            i += 1
            continue
        if ch in ")]}":
            if depth == 0:
                break
            depth -= 1
            i += 1
            continue
        if depth == 0:
            if ch == ";":
                break
            if ch == "\n":
                prev_chunk = text[start:i].rstrip()
                prev_ch = prev_chunk[-1] if prev_chunk else ""
                k = i + 1
                while k < n and text[k].isspace():
                    k += 1
                if k >= n:
                    break
                if prev_ch in "+-*/%=.,>&|:?" or cont_next_re.match(text[k:]):
                    i = k
                    continue
                break
        i += 1
    return text[start:i], i


def extract_composable_block_bodies(src: str) -> list[str]:
    """Extract parameter lists, block bodies ({...}), and expr bodies (= ...) of @Composable fun declarations."""
    text = strip_kotlin_comments(src)
    n = len(text)
    bodies: list[str] = []
    modifiers = {
        "public", "private", "internal", "protected",
        "inline", "noinline", "crossinline", "suspend",
        "operator", "infix", "tailrec", "override",
        "open", "final", "abstract", "actual", "expect",
    }

    i = 0
    while i < n:
        lit_end = _skip_kotlin_literal(text, i)
        if lit_end is not None:
            i = lit_end
            continue
        if text.startswith("@Composable", i) and (
            i == 0 or not (text[i - 1].isalnum() or text[i - 1] == "_")
        ) and (
            i + 11 == n or not (text[i + 11].isalnum() or text[i + 11] == "_")
        ):
            j = i + 11
            # Advance across other annotations & modifiers to see if attached to `fun`
            found_fun = False
            while j < n:
                while j < n and text[j].isspace():
                    j += 1
                if j >= n:
                    break
                if text[j] == "@":
                    j += 1
                    while j < n and (text[j].isalnum() or text[j] in "_."):
                        j += 1
                    while j < n and text[j].isspace():
                        j += 1
                    if j < n and text[j] == "(":
                        j = _skip_kotlin_balanced(text, j, "(", ")")
                    continue
                m_ident = re.match(r"[A-Za-z_][A-Za-z0-9_]*", text[j:])
                if not m_ident:
                    break
                word = m_ident.group(0)
                if word == "fun":
                    j += 3
                    found_fun = True
                    break
                if word in modifiers:
                    j += len(word)
                    continue
                break

            if not found_fun:
                i += 11
                continue

            # Advance to opening '(' of parameter list (skipping optional <...> type params and name)
            while j < n:
                lit_end = _skip_kotlin_literal(text, j)
                if lit_end is not None:
                    j = lit_end
                    continue
                if text[j] == "<":
                    j = _skip_kotlin_balanced(text, j, "<", ">")
                    continue
                if text[j] == "(":
                    break
                if text[j] in "{=;":
                    break
                j += 1

            if j >= n or text[j] != "(":
                i = j + 1
                continue

            # Extract balanced (...) parameter list (covers param types and default initializers)
            param_end = _skip_kotlin_balanced(text, j, "(", ")")
            params_inner = text[j + 1 : param_end - 1].strip()
            if params_inner:
                bodies.append(params_inner)
            j = param_end

            # Scan return type / where clause until '{' (block body), '=' (expr body), or next decl
            while j < n:
                lit_end = _skip_kotlin_literal(text, j)
                if lit_end is not None:
                    j = lit_end
                    continue
                if text[j].isspace():
                    j += 1
                    continue
                if text[j] == "(":
                    j = _skip_kotlin_balanced(text, j, "(", ")")
                    continue
                if text[j] == "[":
                    j = _skip_kotlin_balanced(text, j, "[", "]")
                    continue
                if text[j] == "<":
                    j = _skip_kotlin_balanced(text, j, "<", ">")
                    continue
                if text[j] == "{":
                    body_end = _skip_kotlin_balanced(text, j, "{", "}")
                    bodies.append(text[j:body_end])
                    j = body_end
                    break
                if text[j] == "=":
                    expr_body, expr_end = _extract_kotlin_expr_body(text, j + 1)
                    if expr_body.strip():
                        bodies.append(expr_body)
                    j = expr_end
                    break
                if text[j] == "}" or re.match(r"(?:fun|class|interface|object|val|var)\b", text[j:]):
                    break
                j += 1

            i = max(i + 11, j)
            continue

        i += 1

    return bodies


def iter_kotlin_call_args(text: str, func_name: str) -> list[str]:
    """Return balanced (...) inner argument strings for all calls to func_name outside literals."""
    n = len(text)
    flen = len(func_name)
    results: list[str] = []
    i = 0
    while i < n:
        lit_end = _skip_kotlin_literal(text, i)
        if lit_end is not None:
            i = lit_end
            continue
        if (
            text.startswith(func_name, i)
            and (i == 0 or not (text[i - 1].isalnum() or text[i - 1] == "_"))
            and (i + flen == n or not (text[i + flen].isalnum() or text[i + flen] == "_"))
        ):
            j = i + flen
            while j < n and text[j].isspace():
                j += 1
            if j < n and text[j] == "(":
                end = _skip_kotlin_balanced(text, j, "(", ")")
                results.append(text[j + 1 : end - 1])
                i = j + 1
                continue
        i += 1
    return results


def split_kotlin_top_level_args(args_str: str) -> list[str]:
    """Split Kotlin call arguments on top-level commas, respecting literals and ()[]{}."""
    parts: list[str] = []
    n = len(args_str)
    depth = 0
    start = 0
    i = 0
    while i < n:
        lit_end = _skip_kotlin_literal(args_str, i)
        if lit_end is not None:
            i = lit_end
            continue
        ch = args_str[i]
        if ch in "([{":
            depth += 1
        elif ch in ")]}":
            depth = max(0, depth - 1)
        elif ch == "," and depth == 0:
            parts.append(args_str[start:i].strip())
            start = i + 1
        i += 1
    tail = args_str[start:].strip()
    if tail:
        parts.append(tail)
    return parts


def collect_kt_files(repo: Path, include_ffi: bool = False) -> list[Path]:
    base = repo / "android" / "app" / "src" / "main" / "java" / "com" / "geekulator" / "app"
    if not base.is_dir():
        return []
    files = sorted(base.rglob("*.kt"))
    if not include_ffi:
        files = [f for f in files if "ffi" not in f.relative_to(base).parts]
    return files


def cmd_kotlin_hygiene(args: argparse.Namespace) -> int:
    repo = Path(args.repo)
    base = repo / "android" / "app" / "src" / "main" / "java" / "com" / "geekulator" / "app"
    if not base.is_dir():
        return fail(f"Missing Kotlin source root: {base}")

    kt_files = collect_kt_files(repo, include_ffi=False)
    if not kt_files:
        return fail(f"No Kotlin source files found under {base}")

    mode = args.mode
    if mode == "strings-and-colors":
        for f in kt_files:
            rel = f.relative_to(base).as_posix()
            text = strip_kotlin_comments(f.read_text(encoding="utf-8", errors="replace"))
            # Hex colors forbidden outside ui/theme/
            if not rel.startswith("ui/theme/"):
                m_hex_str = re.search(r'"#[0-9A-Fa-f]{6,8}"', text)
                if m_hex_str:
                    return fail(f"Hardcoded hex color '{m_hex_str.group(0)}' in {rel}")
                for color_args in iter_kotlin_call_args(text, "Color"):
                    m_hex = re.search(r"\b0x[0-9A-Fa-f_]{6,8}", color_args)
                    if m_hex:
                        return fail(f"Hardcoded hex color 'Color(...{m_hex.group(0)}...)' in {rel}")
            # Hardcoded UI prose strings in ui/ (excluding ui/theme/) or CalcErrorMapper
            if rel.startswith("ui/") and not rel.startswith("ui/theme/"):
                for text_args in iter_kotlin_call_args(text, "Text"):
                    for idx, arg in enumerate(split_kotlin_top_level_args(text_args)):
                        m_named = re.match(r"^([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.+)$", arg, re.DOTALL)
                        if m_named:
                            if m_named.group(1) != "text":
                                continue
                            val_expr = m_named.group(2).strip()
                        elif idx == 0:
                            val_expr = arg
                        else:
                            continue
                        m_hardcoded = re.search(r'"(?:[^"\\]|\\.){2,}"', val_expr)
                        if m_hardcoded:
                            return fail(f"Hardcoded UI string {m_hardcoded.group(0)!r} in Text(...) of {rel}")
                m_cd = re.search(r'contentDescription\s*=\s*"(?:[^"\\]|\\.){2,}"', text)
                if m_cd:
                    return fail(f"Hardcoded UI string {m_cd.group(0)!r} in {rel}")
                if "CalcErrorMapper" in rel:
                    for m_lit in re.finditer(r'"([^"]+)"', text):
                        if is_prose_sentence(m_lit.group(1)):
                            return fail(f"Hardcoded prose string {m_lit.group(1)!r} in {rel}")
        return 0

    if mode == "math-free":
        for pkg in ("domain", "data", "di", "ui"):
            if not (base / pkg).is_dir():
                return fail(f"Missing required Kotlin package directory: {base / pkg}")
        forbidden = (
            r"\bBigDecimal\b",
            r"\bBigInteger\b",
            r"\bScriptEngine\b",
            r"javax\.script",
            r"\bexp4j\b",
            r"\bmxparser\b",
            r"kotlin\.math\.",
            r"java\.lang\.Math",
            r"\bparseExpression\b",
            r"\bevaluateExpression\b",
            r"\bPrattParser\b",
        )
        for f in kt_files:
            rel = f.relative_to(base).as_posix()
            text = strip_kotlin_comments(f.read_text(encoding="utf-8", errors="replace"))
            for pat in forbidden:
                if re.search(pat, text):
                    return fail(f"Forbidden math construct /{pat}/ in {rel}")
        return 0

    if mode == "ffi-isolation":
        imported_somewhere = False
        for f in kt_files:
            rel = f.relative_to(base).as_posix()
            text = strip_kotlin_comments(f.read_text(encoding="utf-8", errors="replace"))
            if re.search(r"\b(com\.geekulator\.app\.ffi|uniffi\.calc_ffi)\b", text):
                imported_somewhere = True
                if not rel.startswith("data/engine/"):
                    return fail(f"FFI package imported outside data/engine/ in {rel}")
        if not imported_somewhere:
            return fail("No file in data/engine/ imports com.geekulator.app.ffi")
        return 0

    if mode == "composable-purity":
        forbidden = ("CalcEngine", "CalcEngineGateway", "UniFFiCalcEngineGateway", "RoomDatabase", "com.geekulator.app.ffi")
        for f in kt_files:
            rel = f.relative_to(base).as_posix()
            raw = f.read_text(encoding="utf-8", errors="replace")
            for block in extract_composable_block_bodies(raw):
                for bad in forbidden:
                    if bad in block:
                        return fail(f"@Composable block in {rel} references '{bad}'")
                if re.search(r"\b\w+Dao\b", block):
                    return fail(f"@Composable block in {rel} references a DAO")
        return 0

    if mode == "viewmodel-contract":
        vm_files = [f for f in kt_files if f.name == "CalculatorViewModel.kt"]
        state_files = [f for f in kt_files if f.name == "CalculatorUiState.kt"]
        if not vm_files or not state_files:
            return fail("Missing CalculatorViewModel.kt or CalculatorUiState.kt")
        vm_text = strip_kotlin_comments(vm_files[0].read_text(encoding="utf-8", errors="replace"))
        for req in ("StateFlow<CalculatorUiState>", "Dispatchers.Default", ".cancel()", "onCleared"):
            if req not in vm_text:
                return fail(f"CalculatorViewModel.kt missing required contract token '{req}'")
        return 0

    if mode == "di-contract":
        di_files = [f for f in kt_files if f.relative_to(base).as_posix().startswith("di/")]
        if not di_files:
            return fail("No Kotlin files found in di/ package")
        di_text = "\n".join(strip_kotlin_comments(f.read_text(encoding="utf-8", errors="replace")) for f in di_files)
        for req in ("UniFFiCalcEngineGateway", "CalcErrorMapper", "CalculatorViewModel"):
            if req not in di_text:
                return fail(f"di/ package missing wiring reference '{req}'")
        return 0

    if mode == "error-mapper":
        mapper_files = [f for f in kt_files if f.name == "CalcErrorMapper.kt"]
        if not mapper_files:
            return fail("Missing CalcErrorMapper.kt")
        text = strip_kotlin_comments(mapper_files[0].read_text(encoding="utf-8", errors="replace"))
        required = (
            "EmptyInput",
            "Syntax",
            "DivisionByZero",
            "ResourceLimitExceeded",
            "Cancelled",
            "IndeterminateOrNonReal",
            "InternalError",
            "R.string.",
        )
        for tok in required:
            if tok not in text:
                return fail(f"CalcErrorMapper.kt missing variant/resource '{tok}'")
        if args.check_subkinds:
            syntax_subkinds = (
                ("UnexpectedToken", "UNEXPECTED_TOKEN"),
                ("UnexpectedEof", "UNEXPECTED_EOF"),
                ("UnclosedParenthesis", "UNCLOSED_PARENTHESIS"),
                ("UnexpectedClosingParenthesis", "UNEXPECTED_CLOSING_PARENTHESIS"),
                ("InvalidNumber", "INVALID_NUMBER"),
                ("TrailingOperator", "TRAILING_OPERATOR"),
            )
            for pascal, screaming in syntax_subkinds:
                if pascal not in text and screaming not in text:
                    return fail(f"CalcErrorMapper.kt missing SyntaxErrorKind '{pascal}'")
            limit_subkinds = (
                ("AstDepth", "AST_DEPTH"),
                ("ExponentTooLarge", "EXPONENT_TOO_LARGE"),
                ("OperandTooLarge", "OPERAND_TOO_LARGE"),
                ("StepBudget", "STEP_BUDGET"),
            )
            for pascal, screaming in limit_subkinds:
                if pascal not in text and screaming not in text:
                    return fail(f"CalcErrorMapper.kt missing ResourceLimitKind '{pascal}'")
        return 0

    if mode == "no-debug-logs":
        for f in kt_files:
            rel = f.relative_to(base).as_posix()
            text = strip_kotlin_comments(f.read_text(encoding="utf-8", errors="replace"))
            for pat in (r"\bLog\.d\s*\(", r"\bprintln\s*\(", r"System\.out\.print"):
                if re.search(pat, text):
                    return fail(f"Forbidden debug log /{pat}/ in {rel}")
        return 0

    return fail(f"Unknown kotlin-hygiene mode: {mode}")


def cmd_git_hygiene(args: argparse.Namespace) -> int:
    repo = Path(args.repo)
    if (repo / ".agents").exists():
        return fail(f"Forbidden .agents directory exists inside repo: {repo / '.agents'}")

    for rel_forbidden in (
        Path("tests/e2e/rust_api_tests/Cargo.lock"),
        Path("tests/e2e/rust_api_tests/target"),
    ):
        if (repo / rel_forbidden).exists():
            return fail(f"Forbidden E2E build artifact exists: {repo / rel_forbidden}")

    e2e_dir = repo / "tests" / "e2e"
    if e2e_dir.is_dir():
        for cache_dir in e2e_dir.rglob("__pycache__"):
            return fail(f"Forbidden __pycache__ directory in {cache_dir}")

    if (repo / ".git").exists():
        st = subprocess.run(["git", "-C", str(repo), "status", "--porcelain"], capture_output=True, text=True)
        if st.returncode == 0:
            lines = [ln for ln in st.stdout.splitlines() if ln.strip()]
            if args.require_clean_tree and lines:
                return fail(f"Working tree is not clean (--require-clean-tree): {lines[0]}")
            for line in lines:
                path_part = line[3:].strip()
                for forbidden in (
                    "calc-core/target/",
                    "/build/",
                    "tests/e2e/rust_api_tests/Cargo.lock",
                    "tests/e2e/rust_api_tests/target/",
                    ".udl",
                    ".agents/",
                    "__pycache__",
                ):
                    if forbidden in path_part:
                        return fail(f"Dirty/forbidden artifact in git status: {line}")
                if path_part.endswith((".tmp", ".bak", ".orig")):
                    return fail(f"Temporary artifact in git status: {line}")

        if args.check_commits:
            log = subprocess.run(
                ["git", "-C", str(repo), "log", "-n", "5", "--format=%s"],
                capture_output=True,
                text=True,
            )
            if log.returncode == 0:
                cc_re = re.compile(
                    r"^(feat|fix|perf|refactor|test|i18n|style|build|docs|chore)(\([a-z0-9_-]+\))?: [a-z\u00e0-\u00fa0-9].*$"
                )
                for subj in log.stdout.splitlines():
                    s = subj.strip()
                    if not s:
                        continue
                    if len(s) > 72 or s.endswith(".") or not cc_re.match(s):
                        return fail(f"Commit subject violates pt-BR Conventional Commits rule: {s!r}")
    return 0


def main() -> int:
    p = argparse.ArgumentParser(prog="static_checks.py")
    sub = p.add_subparsers(dest="cmd", required=True)

    s = sub.add_parser("check-workspace-toml")
    s.add_argument("--repo", required=True)
    s.set_defaults(func=cmd_check_workspace_toml)

    s = sub.add_parser("check-math-kernel-isolation")
    s.add_argument("--repo", required=True)
    s.add_argument("--tree-file", default="")
    s.set_defaults(func=cmd_check_math_kernel_isolation)

    s = sub.add_parser("check-gitignore")
    s.add_argument("--repo", required=True)
    s.set_defaults(func=cmd_check_gitignore)

    s = sub.add_parser("rust-error-prose")
    s.add_argument("--repo", required=True)
    s.set_defaults(func=cmd_rust_error_prose)

    s = sub.add_parser("rust-ffi-boundary")
    s.add_argument("--repo", required=True)
    s.set_defaults(func=cmd_rust_ffi_boundary)

    s = sub.add_parser("rust-no-debug-logs")
    s.add_argument("--repo", required=True)
    s.set_defaults(func=cmd_rust_no_debug_logs)

    s = sub.add_parser("verify-elf")
    s.add_argument("--file", required=True)
    s.add_argument("--arch", choices=["arm64", "x86_64"], required=True)
    s.add_argument("--check-bionic", action="store_true")
    s.add_argument("--check-symbols", action="store_true")
    s.set_defaults(func=cmd_verify_elf)

    s = sub.add_parser("verify-calc-ffi-kt")
    s.add_argument("--repo", required=True)
    s.add_argument("--strict-integrity", action="store_true")
    s.set_defaults(func=cmd_verify_calc_ffi_kt)

    s = sub.add_parser("gradle-deps")
    s.add_argument("--repo", required=True)
    s.set_defaults(func=cmd_gradle_deps)

    s = sub.add_parser("gradle-config")
    s.add_argument("--repo", required=True)
    s.add_argument("--check-minsdk-match", action="store_true")
    s.set_defaults(func=cmd_gradle_config)

    s = sub.add_parser("verify-apk")
    s.add_argument("--apk", required=True)
    s.add_argument("--check-excluded-abis", action="store_true")
    s.add_argument("--check-jna", action="store_true")
    s.set_defaults(func=cmd_verify_apk)

    s = sub.add_parser("junit-xml")
    s.add_argument("--dir", required=True)
    s.add_argument("--pattern", default="TEST-*.xml")
    s.add_argument("--min-tests", type=int, default=1)
    s.set_defaults(func=cmd_junit_xml)

    s = sub.add_parser("lint-xml")
    s.add_argument("--file", required=True)
    s.set_defaults(func=cmd_lint_xml)

    s = sub.add_parser("strings-parity")
    s.add_argument("--repo", required=True)
    s.add_argument("--mode", choices=["keys", "formats", "apostrophes"], required=True)
    s.set_defaults(func=cmd_strings_parity)

    s = sub.add_parser("kotlin-hygiene")
    s.add_argument("--repo", required=True)
    s.add_argument(
        "--mode",
        choices=[
            "strings-and-colors",
            "math-free",
            "ffi-isolation",
            "composable-purity",
            "viewmodel-contract",
            "di-contract",
            "error-mapper",
            "no-debug-logs",
        ],
        required=True,
    )
    s.add_argument("--check-subkinds", action="store_true")
    s.set_defaults(func=cmd_kotlin_hygiene)

    s = sub.add_parser("git-hygiene")
    s.add_argument("--repo", required=True)
    s.add_argument("--check-commits", action="store_true")
    s.add_argument("--require-clean-tree", action="store_true")
    s.set_defaults(func=cmd_git_hygiene)

    args = p.parse_args()
    return args.func(args)


if __name__ == "__main__":
    sys.exit(main())
