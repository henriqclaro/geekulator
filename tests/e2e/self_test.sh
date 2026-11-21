#!/usr/bin/env bash
# Isolated positive and negative fault-injection self-test for Geekulator E2E suite.
# Runs entirely inside mktemp -d without modifying the repository or requiring M1/M2.

set -euo pipefail

SELF_TEST_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=lib/common.sh
source "$SELF_TEST_DIR/lib/common.sh"

ST_PASS=0
ST_FAIL=0

st_ok() {
    ST_PASS=$((ST_PASS + 1))
    printf '  [SELF-TEST PASS] %s\n' "$1"
}

st_err() {
    ST_FAIL=$((ST_FAIL + 1))
    printf '  [SELF-TEST FAIL] %s\n' "$1" >&2
}

build_mock_workspace() {
    local root="$1"
    local bin_dir="$2"
    mkdir -p "$root/calc-core/crates/math-kernel/src" \
             "$root/calc-core/crates/calc-ffi/src" \
             "$root/calc-core/crates/calc-cli/src" \
             "$root/calc-core/target/debug" \
             "$root/scripts" \
             "$root/android/gradle" \
             "$root/android/app/src/main/res/values" \
             "$root/android/app/src/main/res/values-pt-rBR" \
             "$root/android/app/src/main/java/com/geekulator/app/domain/model" \
             "$root/android/app/src/main/java/com/geekulator/app/domain/gateway" \
             "$root/android/app/src/main/java/com/geekulator/app/data/engine" \
             "$root/android/app/src/main/java/com/geekulator/app/di" \
             "$root/android/app/src/main/java/com/geekulator/app/ui/features/calculator" \
             "$root/android/app/src/test/java/com/geekulator/app/ui/features/calculator" \
             "$bin_dir"

    cat >"$root/.gitignore" <<'EOF'
/calc-core/target/
EOF

    cat >"$root/calc-core/Cargo.toml" <<'EOF'
[workspace]
resolver = "2"
members = [
    "crates/math-kernel",
    "crates/calc-ffi",
    "crates/calc-cli",
]
EOF

    cat >"$root/calc-core/crates/math-kernel/Cargo.toml" <<'EOF'
[package]
name = "math-kernel"
version = "0.1.0"
edition = "2021"

[dependencies]
dashu-base = "0.4"
dashu-int = "0.4"
dashu-ratio = "0.4"
dashu-float = "0.4"
thiserror = "2.0"
EOF

    cat >"$root/calc-core/crates/math-kernel/src/lib.rs" <<'EOF'
use thiserror::Error;

#[derive(Debug, Clone, PartialEq, Eq, Error)]
pub enum CalcError {
    #[error("EmptyInput")]
    EmptyInput,
    #[error("DivisionByZero")]
    DivisionByZero,
    #[error("ResourceLimitExceeded")]
    ResourceLimitExceeded,
    #[error("Cancelled")]
    Cancelled,
}
EOF

    cat >"$root/calc-core/crates/calc-ffi/Cargo.toml" <<'EOF'
[package]
name = "calc-ffi"
version = "0.1.0"
edition = "2021"

[lib]
crate-type = ["cdylib", "rlib"]

[dependencies]
math-kernel = { path = "../math-kernel" }
uniffi = "0.28"
EOF

    cat >"$root/calc-core/crates/calc-ffi/uniffi.toml" <<'EOF'
[bindings.kotlin]
package_name = "com.geekulator.app.ffi"
cdylib_name = "calc_ffi"
android = true
EOF

    cat >"$root/calc-core/crates/calc-ffi/src/lib.rs" <<'EOF'
#[derive(uniffi::Object)]
pub struct CalcEngine;

#[uniffi::export]
impl CalcEngine {
    #[uniffi::constructor]
    pub fn new() -> std::sync::Arc<Self> {
        std::sync::Arc::new(Self)
    }
}
EOF

    cat >"$root/calc-core/crates/calc-cli/Cargo.toml" <<'EOF'
[package]
name = "calc-cli"
version = "0.1.0"
edition = "2021"

[dependencies]
math-kernel = { path = "../math-kernel" }
EOF

    cat >"$root/calc-core/crates/calc-cli/src/main.rs" <<'EOF'
fn main() {
    println!("geekulator-mock");
}
EOF

    # Mock calc-cli (exact Fraction/Decimal evaluator + limits)
    cat >"$root/calc-core/target/debug/calc-cli" <<'PY'
#!/usr/bin/env python3
import decimal
from decimal import Decimal
from fractions import Fraction
import os
import re
import sys
import time

decimal.getcontext().prec = 64

class CalcErr(Exception):
    def __init__(self, code):
        self.code = code

TOKEN_RE = re.compile(r"\s+|(\d+\.\d*|\.\d+|\d+)(?:[eE]([+-]?\d+))?|(.)")

def tokenize(s):
    s = s.replace("×", "*").replace("÷", "/").replace("−", "-")
    tokens = []
    i = 0
    while i < len(s):
        if s[i].isspace():
            i += 1
            continue
        if s[i] in "+-*/^()":
            tokens.append(("OP", s[i]))
            i += 1
            continue
        if s[i].isdigit() or s[i] == ".":
            m = re.match(r"(\d+(?:\.\d*)?|\.\d+)(?:[eE]([+-]?\d+))?", s[i:])
            if not m or (m.group(0) == "."):
                raise CalcErr("Syntax:InvalidNumber")
            end = i + m.end()
            # Reject trailing malformed dots or incomplete e
            if end < len(s) and (s[end] == "." or s[end] in "eE"):
                raise CalcErr("Syntax:InvalidNumber")
            num_str = m.group(0)
            tokens.append(("NUM", num_str))
            i = end
            continue
        raise CalcErr("Syntax:UnexpectedToken")
    return tokens

class Parser:
    def __init__(self, tokens, preview=False):
        self.tokens = tokens
        self.pos = 0
        self.preview = preview
        self.steps = 0

    def step(self):
        self.steps += 1
        if self.steps > 10000:
            raise CalcErr("ResourceLimitExceeded:StepBudget")

    def peek(self):
        return self.tokens[self.pos] if self.pos < len(self.tokens) else None

    def next_tok(self):
        t = self.tokens[self.pos]
        self.pos += 1
        return t

    def parse(self):
        if not self.tokens:
            raise CalcErr("EmptyInput")
        val = self.parse_expr(1)
        if self.pos < len(self.tokens):
            t = self.peek()
            if t == ("OP", ")"):
                raise CalcErr("Syntax:UnexpectedClosingParenthesis")
            raise CalcErr("Syntax:UnexpectedToken")
        return val

    def parse_expr(self, depth):
        if depth > 128:
            raise CalcErr("ResourceLimitExceeded:AstDepth")
        left = self.parse_term(depth + 1)
        while self.peek() in (("OP", "+"), ("OP", "-")):
            self.step()
            op = self.next_tok()[1]
            right = self.parse_term(depth + 1)
            left = left + right if op == "+" else left - right
        return left

    def parse_term(self, depth):
        if depth > 128:
            raise CalcErr("ResourceLimitExceeded:AstDepth")
        left = self.parse_unary(depth + 1)
        while True:
            pk = self.peek()
            if pk in (("OP", "*"), ("OP", "/")):
                self.step()
                op = self.next_tok()[1]
                right = self.parse_unary(depth + 1)
                if op == "*":
                    left = left * right
                else:
                    if right == 0:
                        raise CalcErr("DivisionByZero")
                    left = left / right
            elif pk is not None and (pk[0] == "NUM" or pk == ("OP", "(")):
                # implicit multiplication
                self.step()
                right = self.parse_unary(depth + 1)
                left = left * right
            else:
                break
            if isinstance(left, Fraction):
                if left.numerator.bit_length() > 16384 or left.denominator.bit_length() > 16384:
                    raise CalcErr("ResourceLimitExceeded:OperandTooLarge")
        return left

    def parse_unary(self, depth):
        if depth > 128:
            raise CalcErr("ResourceLimitExceeded:AstDepth")
        if self.peek() == ("OP", "-"):
            self.step()
            self.next_tok()
            return -self.parse_unary(depth + 1)
        return self.parse_power(depth + 1)

    def parse_power(self, depth):
        if depth > 128:
            raise CalcErr("ResourceLimitExceeded:AstDepth")
        base = self.parse_primary(depth + 1)
        if self.peek() == ("OP", "^"):
            self.step()
            self.next_tok()
            exp = self.parse_unary(depth + 1)
            if isinstance(exp, Fraction) and exp.denominator == 1:
                ei = exp.numerator
                if abs(ei) > 10000:
                    raise CalcErr("ResourceLimitExceeded:ExponentTooLarge")
                if base == 0 and ei < 0:
                    raise CalcErr("DivisionByZero")
                res = base ** int(ei)
                if res.numerator.bit_length() > 16384 or res.denominator.bit_length() > 16384:
                    raise CalcErr("ResourceLimitExceeded:OperandTooLarge")
                return res
            else:
                # Fractional exponent
                if base < 0:
                    raise CalcErr("IndeterminateOrNonReal")
                if base == 0 and exp <= 0:
                    raise CalcErr("DivisionByZero")
                d = (Decimal(base.numerator) / Decimal(base.denominator)) ** (Decimal(exp.numerator) / Decimal(exp.denominator))
                return Fraction(d)
        return base

    def parse_primary(self, depth):
        if depth > 128:
            raise CalcErr("ResourceLimitExceeded:AstDepth")
        pk = self.peek()
        if pk is None:
            raise CalcErr("Syntax:TrailingOperator")
        if pk[0] == "NUM":
            self.step()
            self.next_tok()
            return Fraction(Decimal(pk[1]))
        if pk == ("OP", "("):
            self.step()
            self.next_tok()
            if self.peek() == ("OP", ")"):
                raise CalcErr("Syntax:UnexpectedClosingParenthesis")
            val = self.parse_expr(depth + 1)
            if self.peek() == ("OP", ")"):
                self.next_tok()
            elif not self.preview:
                raise CalcErr("Syntax:UnclosedParenthesis")
            return val
        raise CalcErr("Syntax:UnexpectedToken")

def fmt_val(v):
    if isinstance(v, Fraction):
        if v == 0:
            return "0"
        if v.denominator == 1:
            return str(v.numerator)
        # Check if exact terminating base-10
        d = v.denominator
        while d % 2 == 0:
            d //= 2
        while d % 5 == 0:
            d //= 5
        dec = Decimal(v.numerator) / Decimal(v.denominator)
        if d == 1:
            s = format(dec.normalize(), "f")
        else:
            s = f"{dec:.24f}"
        if "." in s:
            s = s.rstrip("0").rstrip(".")
        return "0" if s == "-0" else s
    return str(v)

def main():
    toggle_only = os.environ.get("MOCK_CLI_TOGGLE_ONLY") == "1"
    toggle_preview_mode = False

    for raw in sys.stdin:
        line = raw.strip()
        if not line:
            continue
        if line == ":quit":
            sys.exit(0)
        if line == ":limits":
            print("max_ast_depth=128 max_steps=10000 max_operand_bits=16384 max_exponent_abs=10000 working_precision=64 display_precision=24")
            continue
        if line.startswith(":"):
            if toggle_only:
                if line == ":preview":
                    toggle_preview_mode = not toggle_preview_mode
                    continue
                print(f"Syntax:UnexpectedToken unknown command {line}")
                continue
            if line == ":preview" or line.startswith(":preview "):
                expr = line[len(":preview"):].strip()
                if not expr:
                    print("EmptyInput")
                    continue
                preview = True
            else:
                print(f"Syntax:UnexpectedToken unknown command {line}")
                continue
        else:
            expr = line
            preview = toggle_preview_mode if toggle_only else False

        if os.environ.get("MOCK_CLI_HANG") == "1" and ("9^(9^9)" in expr or "2^-10001" in expr):
            time.sleep(30)

        if os.environ.get("MOCK_CLI_SLOW") == "1" and ("9^(9^9)" in expr or "2^-10001" in expr):
            time.sleep(2.5)

        if os.environ.get("MOCK_CLI_DRIFT") == "1" and expr.replace(" ", "") == "0.1+0.2":
            print("= 0.30000000000000004")
            continue

        if os.environ.get("MOCK_CLI_NEG_SIGN") == "1" and expr.replace(" ", "") == "0.1+0.2":
            print("= -0.3")
            continue

        try:
            toks = tokenize(expr)
            val = Parser(toks, preview=preview).parse()
            print(f"= {fmt_val(val)}")
        except CalcErr as e:
            print(f"Error: {e.code}")
        except RecursionError:
            print("Error: ResourceLimitExceeded:AstDepth")

if __name__ == "__main__":
    main()
PY
    chmod +x "$root/calc-core/target/debug/calc-cli"

    # Mock cargo shim
    cat >"$bin_dir/cargo" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
sub="${1:-}"
shift || true

manifest=""
for ((i=1; i<=$#; i++)); do
    arg="${!i}"
    if [[ "$arg" == "--manifest-path" ]]; then
        j=$((i+1))
        manifest="${!j}"
    fi
done

if [[ "$sub" == "metadata" ]]; then
    root_dir="$(cd "$(dirname "$manifest")" && pwd)"
    python3 - "$root_dir" <<'PY'
import json, pathlib, sys
root = pathlib.Path(sys.argv[1])
print(json.dumps({
    "target_directory": str(root / "target"),
    "packages": [
        {"name": "math-kernel"},
        {"name": "calc-ffi"},
        {"name": "calc-cli"},
    ],
}))
PY
    exit 0
fi

if [[ "$sub" == "tree" ]]; then
    cat <<'EOF'
math-kernel v0.1.0
├── dashu-base v0.4.1
├── dashu-int v0.4.1
├── dashu-ratio v0.4.1
├── dashu-float v0.4.1
└── thiserror v2.0.0
EOF
    exit 0
fi

if [[ "$sub" == "test" ]]; then
    if [[ " $* " == *" --no-run "* ]]; then
        exit 0
    fi
    if [[ " $* " == *" --exact "* ]]; then
        for a in "$@"; do
            if [[ "$a" =~ ^t[0-9] ]]; then
                echo "test $a ... ok"
            fi
        done
        echo "test result: ok. 1 passed; 0 failed; 0 ignored; 0 measured; 0 filtered out"
        exit 0
    fi
    echo "test result: ok. 12 passed; 0 failed; 0 ignored; 0 measured; 0 filtered out"
    exit 0
fi

if [[ "$sub" == "build" || "$sub" == "check" || "$sub" == "clippy" || "$sub" == "fmt" ]]; then
    exit 0
fi

exit 0
SH
    chmod +x "$bin_dir/cargo"

    # Mock build-rust-android.sh generating genuine valid ELF64 .so files & calc_ffi.kt
    cat >"$root/scripts/build-rust-android.sh" <<'SH'
#!/usr/bin/env bash
set -euo pipefail

if [[ "${ANDROID_NDK_HOME:-}" == "/nonexistent/ndk" ]]; then
    echo "Invalid ANDROID_NDK_HOME" >&2
    exit 1
fi

REPO_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CARGO_NDK_PLATFORM="-P 26"
: "$CARGO_NDK_PLATFORM"
mkdir -p "$REPO_DIR/android/app/src/main/jniLibs/arm64-v8a" \
         "$REPO_DIR/android/app/src/main/jniLibs/x86_64" \
         "$REPO_DIR/android/app/src/main/java/com/geekulator/app/ffi"

python3 - "$REPO_DIR/android/app/src/main/jniLibs/arm64-v8a/libcalc_ffi.so" 183 <<'PY'
import struct, sys

out_path, machine = sys.argv[1], int(sys.argv[2])

dynstr = b"\x00libc.so\x00uniffi_calc_ffi_fn_method_calcengine_evaluate_preview\x00"
shstrtab = b"\x00.dynstr\x00.dynsym\x00.dynamic\x00.shstrtab\x00"

# Alignment helpers
def pad8(b):
    return b + b"\x00" * ((8 - len(b) % 8) % 8)

dynstr_off = 64 + 56
dynstr_p = pad8(dynstr)
dynsym_off = dynstr_off + len(dynstr_p)
# 2 Elf64_Sym entries (24 bytes each): null + uniffi func
sym0 = struct.pack("<IBBHQQ", 0, 0, 0, 0, 0, 0)
sym1 = struct.pack("<IBBHQQ", 9, (1 << 4) | 2, 0, 1, 0x1000, 16)
dynsym = sym0 + sym1
dynamic_off = dynsym_off + len(dynsym)
# DT_NEEDED(1) -> offset 1 ("libc.so"), DT_NULL(0)
dynamic = struct.pack("<qQ", 1, 1) + struct.pack("<qQ", 0, 0)
shstrtab_off = dynamic_off + len(dynamic)
shstrtab_p = pad8(shstrtab)
shoff = shstrtab_off + len(shstrtab_p)

ehdr = struct.pack(
    "<16sHHIQQQIHHHHHH",
    b"\x7fELF\x02\x01\x01" + b"\x00" * 9,
    3,          # ET_DYN
    machine,    # EM_AARCH64=183, EM_X86_64=62
    1,          # EV_CURRENT
    0,          # e_entry
    64,         # e_phoff
    shoff,      # e_shoff
    0,          # e_flags
    64,         # e_ehsize
    56,         # e_phentsize
    1,          # e_phnum
    64,         # e_shentsize
    5,          # e_shnum
    4,          # e_shstrndx
)

phdr = struct.pack("<IIQQQQQQ", 2, 6, dynamic_off, dynamic_off, dynamic_off, len(dynamic), len(dynamic), 8)

sh0 = struct.pack("<IIQQQQIIQQ", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
sh1 = struct.pack("<IIQQQQIIQQ", 1, 3, 2, dynstr_off, dynstr_off, len(dynstr), 0, 0, 1, 0)         # .dynstr
sh2 = struct.pack("<IIQQQQIIQQ", 9, 11, 2, dynsym_off, dynsym_off, len(dynsym), 1, 1, 8, 24)        # .dynsym
sh3 = struct.pack("<IIQQQQIIQQ", 17, 6, 3, dynamic_off, dynamic_off, len(dynamic), 1, 0, 8, 16)     # .dynamic
sh4 = struct.pack("<IIQQQQIIQQ", 26, 3, 0, 0, shstrtab_off, len(shstrtab), 0, 0, 1, 0)              # .shstrtab

blob = ehdr + phdr + dynstr_p + dynsym + dynamic + shstrtab_p + sh0 + sh1 + sh2 + sh3 + sh4
with open(out_path, "wb") as f:
    f.write(blob)
PY

    python3 - "$REPO_DIR/android/app/src/main/jniLibs/arm64-v8a/libcalc_ffi.so" "$REPO_DIR/android/app/src/main/jniLibs/x86_64/libcalc_ffi.so" <<'PY'
import struct, sys
with open(sys.argv[1], "rb") as f:
    data = bytearray(f.read())
struct.pack_into("<H", data, 18, 62)  # EM_X86_64
with open(sys.argv[2], "wb") as f:
    f.write(data)
PY

    cat >"$REPO_DIR/android/app/src/main/java/com/geekulator/app/ffi/calc_ffi.kt" <<'KT'
package com.geekulator.app.ffi

// UniFFI contract checksum verified
object UniffiLib {
    init {
        System.loadLibrary("calc_ffi")
    }
    // TODO: maybe we should log a warning if called more than once?
}

class CancelHandle {
    fun cancel() {}
    fun isCancelled(): Boolean = false
}

data class EvalResult(val ok: Boolean)

class CalcEngine {
    fun evaluatePreview(input: String, cancel: CancelHandle): EvalResult = EvalResult(true)
    fun commitExpression(input: String): EvalResult = EvalResult(true)
}
KT
SH
    chmod +x "$root/scripts/build-rust-android.sh"

    cat >"$root/android/gradle/libs.versions.toml" <<'EOF'
[versions]
agp = "8.7.3"
kotlin = "2.1.20"
composeBom = "2026.06.01"
material3 = "1.5.0-alpha18"
graphicsShapes = "1.1.0"
lifecycleViewmodelCompose = "2.10.0"
jna = "5.16.0"
junit = "4.13.2"
coroutinesTest = "1.10.1"

[libraries]
jna = { group = "net.java.dev.jna", name = "jna", version.ref = "jna" }
androidx-compose-material3 = { group = "androidx.compose.material3", name = "material3", version.ref = "material3" }
androidx-graphics-shapes = { group = "androidx.graphics", name = "graphics-shapes", version.ref = "graphicsShapes" }
androidx-lifecycle-viewmodel-compose = { group = "androidx.lifecycle", name = "lifecycle-viewmodel-compose", version.ref = "lifecycleViewmodelCompose" }
junit = { group = "junit", name = "junit", version.ref = "junit" }
kotlinx-coroutines-test = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-test", version.ref = "coroutinesTest" }
EOF

    cat >"$root/android/app/build.gradle.kts" <<'EOF'
android {
    namespace = "com.geekulator.app"
    compileSdk = 35
    defaultConfig {
        minSdk = 26
        targetSdk = 35
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }
    lint {
        error += setOf("MissingTranslation", "ExtraTranslation")
    }
}
dependencies {
    implementation("net.java.dev.jna:jna:5.16.0@aar")
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.graphics.shapes)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
EOF

    cat >"$root/android/app/proguard-rules.pro" <<'EOF'
-keep class com.sun.jna.** { *; }
-keep class com.geekulator.app.ffi.** { *; }
EOF

    cat >"$root/android/app/src/main/res/values/strings.xml" <<'XML'
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">Geekulator</string>
    <string name="err_division_by_zero">Cannot divide by zero</string>
    <string name="err_syntax_at">Syntax error at %1$d</string>
</resources>
XML

    cat >"$root/android/app/src/main/res/values-pt-rBR/strings.xml" <<'XML'
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">Geekulator</string>
    <string name="err_division_by_zero">Não é possível dividir por zero</string>
    <string name="err_syntax_at">Erro de sintaxe em %1$d</string>
</resources>
XML

    cat >"$root/android/app/src/main/java/com/geekulator/app/domain/model/CalcModels.kt" <<'KT'
package com.geekulator.app.domain.model
interface CancelToken { fun cancel(); fun isCancelled(): Boolean }
KT
    cat >"$root/android/app/src/main/java/com/geekulator/app/domain/gateway/CalcEngineGateway.kt" <<'KT'
package com.geekulator.app.domain.gateway
interface CalcEngineGateway
KT
    cat >"$root/android/app/src/main/java/com/geekulator/app/data/engine/UniFFiCalcEngineGateway.kt" <<'KT'
package com.geekulator.app.data.engine
import com.geekulator.app.ffi.CalcEngine
class UniFFiCalcEngineGateway(private val engine: CalcEngine = CalcEngine())
KT
    cat >"$root/android/app/src/main/java/com/geekulator/app/di/AppContainer.kt" <<'KT'
package com.geekulator.app.di
import com.geekulator.app.data.engine.UniFFiCalcEngineGateway
import com.geekulator.app.ui.features.calculator.CalcErrorMapper
import com.geekulator.app.ui.features.calculator.CalculatorViewModel
class AppContainer {
    fun create(): CalculatorViewModel = CalculatorViewModel(UniFFiCalcEngineGateway(), CalcErrorMapper())
}
KT
    cat >"$root/android/app/src/main/java/com/geekulator/app/ui/features/calculator/CalcErrorMapper.kt" <<'KT'
package com.geekulator.app.ui.features.calculator
import com.geekulator.app.R
class CalcErrorMapper {
    fun map(code: String, isPreview: Boolean, position: Int = 0): Int? {
        if (code == "EmptyInput" && isPreview) return null
        val kinds = listOf(
            "EmptyInput", "Syntax", "DivisionByZero", "ResourceLimitExceeded",
            "Cancelled", "IndeterminateOrNonReal", "InternalError",
            "UnexpectedToken", "UnexpectedEof", "UnclosedParenthesis",
            "UnexpectedClosingParenthesis", "InvalidNumber", "TrailingOperator",
            "AstDepth", "ExponentTooLarge", "OperandTooLarge", "StepBudget"
        )
        return if (position >= 0 && kinds.isNotEmpty()) R.string.err_division_by_zero else R.string.err_syntax_at
    }
}
KT
    cat >"$root/android/app/src/main/java/com/geekulator/app/ui/features/calculator/CalculatorUiState.kt" <<'KT'
package com.geekulator.app.ui.features.calculator
data class CalculatorUiState(val expression: String = "")
KT
    cat >"$root/android/app/src/main/java/com/geekulator/app/ui/features/calculator/CalculatorViewModel.kt" <<'KT'
package com.geekulator.app.ui.features.calculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
class CalculatorViewModel(private val gateway: Any, private val mapper: CalcErrorMapper) {
    private val dispatcher = Dispatchers.Default
    private var previewJob: Job? = null
    private val _uiState = MutableStateFlow(CalculatorUiState())
    val uiState: StateFlow<CalculatorUiState> = _uiState
    fun onInputChanged(input: String) {
        if (input.isBlank()) { _uiState.value = CalculatorUiState(""); return }
        previewJob?.cancel()
        val _cancelled = "Cancelled"
    }
    fun onCommit() { previewJob?.cancel() }
    fun onCleared() { previewJob?.cancel() }
}
KT
    cat >"$root/android/app/src/test/java/com/geekulator/app/ui/features/calculator/CalcErrorMapperTest.kt" <<'KT'
package com.geekulator.app.ui.features.calculator
class CalcErrorMapperTest
KT
    cat >"$root/android/app/src/test/java/com/geekulator/app/ui/features/calculator/CalculatorViewModelTest.kt" <<'KT'
package com.geekulator.app.ui.features.calculator
class CalculatorViewModelTest
KT

    # Mock gradlew
    cat >"$root/android/gradlew" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
ANDROID_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
task="${1:-}"

if [[ "$task" == ":app:dependencies" ]]; then
    echo "+--- androidx.compose.material3:material3:1.5.0-alpha18"
    exit 0
fi

if [[ "$task" == "assembleDebug" ]]; then
    mkdir -p "$ANDROID_DIR/app/build/outputs/apk/debug"
    python3 - "$ANDROID_DIR" <<'PY'
import os, pathlib, sys, zipfile
adir = pathlib.Path(sys.argv[1])
apk = adir / "app/build/outputs/apk/debug/app-debug.apk"
with zipfile.ZipFile(apk, "w") as zf:
    zf.writestr("AndroidManifest.xml", b"mock")
    zf.writestr("classes.dex", b"Lcom/sun/jna/Native;Lcom/geekulator/app/ffi/CalcEngine;")
    arm = adir / "app/src/main/jniLibs/arm64-v8a/libcalc_ffi.so"
    x86 = adir / "app/src/main/jniLibs/x86_64/libcalc_ffi.so"
    if arm.is_file():
        zf.write(arm, "lib/arm64-v8a/libcalc_ffi.so")
    if x86.is_file() and os.environ.get("MOCK_APK_MISSING_X86_64") != "1":
        zf.write(x86, "lib/x86_64/libcalc_ffi.so")
PY
    exit 0
fi

if [[ "$task" == "testDebugUnitTest" ]]; then
    mkdir -p "$ANDROID_DIR/app/build/test-results/testDebugUnitTest"
    tests_count="4"
    if [[ "${MOCK_JUNIT_ZERO:-0}" == "1" ]]; then
        tests_count="0"
    fi
    cat >"$ANDROID_DIR/app/build/test-results/testDebugUnitTest/TEST-CalcErrorMapperTest.xml" <<'XML'
<?xml version="1.0" encoding="UTF-8"?>
<testsuite name="CalcErrorMapperTest" tests="3" failures="0" errors="0" skipped="0"/>
XML
    cat >"$ANDROID_DIR/app/build/test-results/testDebugUnitTest/TEST-CalculatorViewModelTest.xml" <<XML
<?xml version="1.0" encoding="UTF-8"?>
<testsuite name="CalculatorViewModelTest" tests="${tests_count}" failures="0" errors="0" skipped="0"/>
XML
    exit 0
fi

if [[ "$task" == "lintDebug" ]]; then
    mkdir -p "$ANDROID_DIR/app/build/reports"
    if [[ "${MOCK_LINT_ERROR:-0}" == "1" ]]; then
        cat >"$ANDROID_DIR/app/build/reports/lint-results-debug.xml" <<'XML'
<?xml version="1.0" encoding="UTF-8"?>
<issues format="6" by="lint 8.7.3">
    <issue id="MissingTranslation" severity="Error" message="Missing translation"/>
</issues>
XML
    else
        cat >"$ANDROID_DIR/app/build/reports/lint-results-debug.xml" <<'XML'
<?xml version="1.0" encoding="UTF-8"?>
<issues format="6" by="lint 8.7.3"/>
XML
    fi
    exit 0
fi
exit 0
SH
    chmod +x "$root/android/gradlew"
}

run_self_tests() {
    e2e_log "=== Geekulator E2E Self-Test ==="

    # 1. Syntax & compile checks on real harness files
    if bash -n "$SELF_TEST_DIR/run_e2e.sh" "$SELF_TEST_DIR/self_test.sh" "$SELF_TEST_DIR"/lib/*.sh "$SELF_TEST_DIR"/tiers/*.sh; then
        st_ok "bash -n passes on all E2E shell scripts"
    else
        st_err "bash -n syntax check failed"
    fi

    if PYTHONPYCACHEPREFIX="$E2E_TMPDIR/pycache" python3 -m py_compile "$SELF_TEST_DIR/lib/static_checks.py"; then
        st_ok "py_compile passes on static_checks.py"
    else
        st_err "py_compile failed on static_checks.py"
    fi

    local mock_repo="$E2E_TMPDIR/mock_repo"
    local mock_bin="$E2E_TMPDIR/mock_bin"
    build_mock_workspace "$mock_repo" "$mock_bin"

    # 2. Positive full --all run against mock workspace
    local pos_log="$E2E_TMPDIR/selftest_pos.log"
    if E2E_SELFTEST_ACTIVE=1 E2E_SELFTEST_REPO="$mock_repo" PATH="$mock_bin:$PATH" \
        bash "$SELF_TEST_DIR/run_e2e.sh" --all >"$pos_log" 2>&1; then
        if grep -q '169 total | 169 passed | 0 failed' "$pos_log"; then
            st_ok "Positive full --all run passed all 169/169 tests against mock workspace"
        else
            st_err "Positive --all passed but unexpected test count: $(tail -n 5 "$pos_log")"
        fi
    else
        st_err "Positive full --all run failed against mock workspace: $(tail -n 20 "$pos_log")"
    fi

    # 3. Negative fault injection (i): IEEE-754 drift (0.30000000000000004) -> Tier 1 must fail
    local neg1_log="$E2E_TMPDIR/selftest_neg_drift.log"
    if E2E_SELFTEST_ACTIVE=1 E2E_SELFTEST_REPO="$mock_repo" MOCK_CLI_DRIFT=1 PATH="$mock_bin:$PATH" \
        bash "$SELF_TEST_DIR/run_e2e.sh" --tier 1 >"$neg1_log" 2>&1; then
        st_err "Fault injection (IEEE-754 drift) unexpectedly passed Tier 1"
    else
        st_ok "Fault injection (0.30000000000000004 drift) caught by Tier 1"
    fi

    # 4. Negative fault injection (ii): Hanging calc-cli killed by timeout -> Tier 2 must fail
    local neg2_log="$E2E_TMPDIR/selftest_neg_hang.log"
    if E2E_SELFTEST_ACTIVE=1 E2E_SELFTEST_REPO="$mock_repo" MOCK_CLI_HANG=1 PATH="$mock_bin:$PATH" \
        bash "$SELF_TEST_DIR/run_e2e.sh" --tier 2 >"$neg2_log" 2>&1; then
        st_err "Fault injection (hanging calc-cli) unexpectedly passed Tier 2"
    else
        st_ok "Fault injection (hanging calc-cli killed by timeout) caught by Tier 2"
    fi

    # 5. Negative fault injection (iii): Missing x86_64 .so in APK -> Tier 3 must fail
    local neg3_log="$E2E_TMPDIR/selftest_neg_apk.log"
    if E2E_SELFTEST_ACTIVE=1 E2E_SELFTEST_REPO="$mock_repo" MOCK_APK_MISSING_X86_64=1 PATH="$mock_bin:$PATH" \
        bash "$SELF_TEST_DIR/run_e2e.sh" --tier 3 >"$neg3_log" 2>&1; then
        st_err "Fault injection (missing x86_64 .so in APK) unexpectedly passed Tier 3"
    else
        st_ok "Fault injection (missing x86_64 .so in APK) caught by Tier 3"
    fi

    # 6a. Negative fault injection (iv-a): MissingTranslation in lint XML -> Tier 1 must fail
    local neg4a_log="$E2E_TMPDIR/selftest_neg_lint.log"
    if E2E_SELFTEST_ACTIVE=1 E2E_SELFTEST_REPO="$mock_repo" MOCK_LINT_ERROR=1 PATH="$mock_bin:$PATH" \
        bash "$SELF_TEST_DIR/run_e2e.sh" --tier 1 >"$neg4a_log" 2>&1; then
        st_err "Fault injection (MissingTranslation lint error) unexpectedly passed Tier 1"
    else
        st_ok "Fault injection (MissingTranslation lint error) caught by Tier 1"
    fi

    # 6b. Negative fault injection (iv-b): tests="0" JUnit XML -> Tier 1 must fail
    local neg4b_log="$E2E_TMPDIR/selftest_neg_junit0.log"
    if E2E_SELFTEST_ACTIVE=1 E2E_SELFTEST_REPO="$mock_repo" MOCK_JUNIT_ZERO=1 PATH="$mock_bin:$PATH" \
        bash "$SELF_TEST_DIR/run_e2e.sh" --tier 1 >"$neg4b_log" 2>&1; then
        st_err "Fault injection (tests='0' JUnit XML) unexpectedly passed Tier 1"
    else
        st_ok "Fault injection (tests='0' JUnit XML) caught by Tier 1"
    fi

    # 6c. Negative fault injection (iv-c): Hardcoded hex color in ui/features/ -> Tier 4 must fail
    local bad_repo="$E2E_TMPDIR/mock_repo_bad"
    cp -R "$mock_repo" "$bad_repo"
    cat >"$bad_repo/android/app/src/main/java/com/geekulator/app/ui/features/calculator/BadColor.kt" <<'KT'
package com.geekulator.app.ui.features.calculator
val bad = "#1967D2"
KT
    local neg4c_log="$E2E_TMPDIR/selftest_neg_hex.log"
    if E2E_SELFTEST_ACTIVE=1 E2E_SELFTEST_REPO="$bad_repo" PATH="$mock_bin:$PATH" \
        bash "$SELF_TEST_DIR/run_e2e.sh" --tier 4 >"$neg4c_log" 2>&1; then
        st_err "Fault injection (hardcoded hex color in ui/features/) unexpectedly passed Tier 4"
    else
        st_ok "Fault injection (hardcoded hex color in ui/features/) caught by Tier 4"
    fi

    # 6d. Negative fault injection (iv-d): println! in math-kernel/src/ -> Tier 4 must fail
    rm -f "$bad_repo/android/app/src/main/java/com/geekulator/app/ui/features/calculator/BadColor.kt"
    echo 'pub fn debug_leak() { println!("leak"); }' >>"$bad_repo/calc-core/crates/math-kernel/src/lib.rs"
    local neg4d_log="$E2E_TMPDIR/selftest_neg_println.log"
    if E2E_SELFTEST_ACTIVE=1 E2E_SELFTEST_REPO="$bad_repo" PATH="$mock_bin:$PATH" \
        bash "$SELF_TEST_DIR/run_e2e.sh" --tier 4 >"$neg4d_log" 2>&1; then
        st_err "Fault injection (println! in math-kernel/src/) unexpectedly passed Tier 4"
    else
        st_ok "Fault injection (println! in math-kernel/src/) caught by Tier 4"
    fi

    # 7. Slow 2.5s mock calc-cli must fail <2s SLA check (T1-F5-01)
    local neg5_log="$E2E_TMPDIR/selftest_neg_slow.log"
    if E2E_SELFTEST_ACTIVE=1 E2E_SELFTEST_REPO="$mock_repo" MOCK_CLI_SLOW=1 PATH="$mock_bin:$PATH" \
        bash "$SELF_TEST_DIR/run_e2e.sh" --tier 1 >"$neg5_log" 2>&1; then
        st_err "Fault injection (2.5s slow 9^(9^9)) unexpectedly passed Tier 1 SLA check"
    elif grep -q 'T1-F5-01' "$neg5_log"; then
        st_ok "Fault injection (2.5s slow 9^(9^9)) caught by <2s SLA check"
    else
        st_err "Slow 2.5s mock failed Tier 1 for unexpected reason: $(tail -n 10 "$neg5_log")"
    fi

    # 8. Toggle-only :preview mock calc-cli must pass Tier 1 & Tier 4 (T1-F4-06, T1-F10-02, T4-02)
    local pos_tog_log="$E2E_TMPDIR/selftest_pos_toggle.log"
    if E2E_SELFTEST_ACTIVE=1 E2E_SELFTEST_REPO="$mock_repo" MOCK_CLI_TOGGLE_ONLY=1 PATH="$mock_bin:$PATH" \
        bash "$SELF_TEST_DIR/run_e2e.sh" --tier 1 --tier 4 >"$pos_tog_log" 2>&1; then
        st_ok "Toggle-only :preview mock calc-cli passed Tier 1 and Tier 4"
    else
        st_err "Toggle-only :preview mock failed Tier 1/4: $(tail -n 15 "$pos_tog_log")"
    fi

    # 9. D1: @Composable with default lambda `= {}` referencing CalcEngine must be caught
    local d1_repo="$E2E_TMPDIR/mock_repo_d1"
    cp -R "$mock_repo" "$d1_repo"
    cat >"$d1_repo/android/app/src/main/java/com/geekulator/app/ui/features/calculator/BadD1.kt" <<'KT'
package com.geekulator.app.ui.features.calculator
import androidx.compose.runtime.Composable
@Composable
fun Foo(onClick: () -> Unit = {}) {
    val eng = CalcEngine()
}
KT
    if python3 "$SELF_TEST_DIR/lib/static_checks.py" kotlin-hygiene --repo "$d1_repo" --mode composable-purity >/dev/null 2>&1; then
        st_err "D1 fault injection (@Composable with = {} param + CalcEngine) passed composable-purity"
    else
        st_ok "D1 fault injection (@Composable with = {} param + CalcEngine) caught"
    fi

    # 10. D3: #[cfg(test)] with "{" in string literal followed by prod println! must be caught
    local d3_repo="$E2E_TMPDIR/mock_repo_d3"
    cp -R "$mock_repo" "$d3_repo"
    cat >>"$d3_repo/calc-core/crates/math-kernel/src/lib.rs" <<'RS'
#[cfg(test)]
mod d3_tests {
    fn parse_brace() {
        let s = "{";
        let _ = s;
    }
}
pub fn prod_leak_after_cfg_test() {
    println!("leak!");
}
RS
    if python3 "$SELF_TEST_DIR/lib/static_checks.py" rust-no-debug-logs --repo "$d3_repo" >/dev/null 2>&1; then
        st_err "D3 fault injection (#[cfg(test)] with '{' string + prod println!) passed rust-no-debug-logs"
    else
        st_ok "D3 fault injection (#[cfg(test)] with '{' string + prod println!) caught"
    fi

    # 11. D5: TEST-ZeroTest.xml (tests="0") alongside TEST-OkTest.xml (tests="2") must be caught
    local d5_dir="$E2E_TMPDIR/junit_d5"
    mkdir -p "$d5_dir"
    cat >"$d5_dir/TEST-OkTest.xml" <<'XML'
<?xml version="1.0" encoding="UTF-8"?>
<testsuite name="OkTest" tests="2" failures="0" errors="0" skipped="0"/>
XML
    cat >"$d5_dir/TEST-ZeroTest.xml" <<'XML'
<?xml version="1.0" encoding="UTF-8"?>
<testsuite name="ZeroTest" tests="0" failures="0" errors="0" skipped="0"/>
XML
    if python3 "$SELF_TEST_DIR/lib/static_checks.py" junit-xml --dir "$d5_dir" --min-tests 1 >/dev/null 2>&1; then
        st_err "D5 fault injection (TEST-ZeroTest.xml alongside TEST-OkTest.xml) passed junit-xml"
    else
        st_ok "D5 fault injection (TEST-ZeroTest.xml alongside TEST-OkTest.xml) caught"
    fi

    # 12. Wrong-sign output (= -0.3 on 0.1 + 0.2) must fail T1-F2-01
    local neg_sign_log="$E2E_TMPDIR/selftest_neg_sign.log"
    if E2E_SELFTEST_ACTIVE=1 E2E_SELFTEST_REPO="$mock_repo" MOCK_CLI_NEG_SIGN=1 PATH="$mock_bin:$PATH" \
        bash "$SELF_TEST_DIR/run_e2e.sh" --tier 1 >"$neg_sign_log" 2>&1; then
        st_err "Fault injection (= -0.3 wrong sign) unexpectedly passed Tier 1"
    elif grep -q 'T1-F2-01' "$neg_sign_log"; then
        st_ok "Fault injection (= -0.3 wrong sign) caught by T1-F2-01"
    else
        st_err "Wrong-sign mock failed Tier 1 for unexpected reason: $(tail -n 10 "$neg_sign_log")"
    fi

    # 13. strings-and-colors: nested parens in Text(...) must be caught while Text("=") & fontFeatureSettings="tnum" pass
    local nested_text_repo="$E2E_TMPDIR/mock_repo_nested_text"
    cp -R "$mock_repo" "$nested_text_repo"
    cat >"$nested_text_repo/android/app/src/main/java/com/geekulator/app/ui/features/calculator/ValidCompose.kt" <<'KT'
package com.geekulator.app.ui.features.calculator
import androidx.compose.material3.Text
import androidx.compose.ui.text.TextStyle
fun GoodUi() {
    val st = TextStyle(fontFeatureSettings = "tnum")
    Text("=")
}
KT
    if python3 "$SELF_TEST_DIR/lib/static_checks.py" kotlin-hygiene --repo "$nested_text_repo" --mode strings-and-colors >/dev/null 2>&1; then
        cat >"$nested_text_repo/android/app/src/main/java/com/geekulator/app/ui/features/calculator/BadText.kt" <<'KT'
package com.geekulator.app.ui.features.calculator
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
fun BadUi() {
    Text(modifier = Modifier.fillMaxWidth(), text = "Hardcoded Error")
}
KT
        if python3 "$SELF_TEST_DIR/lib/static_checks.py" kotlin-hygiene --repo "$nested_text_repo" --mode strings-and-colors >/dev/null 2>&1; then
            st_err "Fault injection (Text(modifier = Modifier.fillMaxWidth(), text = \"Hardcoded Error\")) passed strings-and-colors"
        else
            st_ok "Fault injection (Text(modifier = Modifier.fillMaxWidth(), text = \"Hardcoded Error\")) caught"
        fi
    else
        st_err "Valid Text(\"=\") + fontFeatureSettings = \"tnum\" unexpectedly failed strings-and-colors"
    fi

    # 14. gradle-deps: material3 = "1.4.0" must fail even when composeBom = "2026.06.01" is present
    local bad_m3_repo="$E2E_TMPDIR/mock_repo_bad_m3"
    cp -R "$mock_repo" "$bad_m3_repo"
    python3 - "$bad_m3_repo/android/gradle/libs.versions.toml" <<'PY'
import pathlib, sys
p = pathlib.Path(sys.argv[1])
p.write_text(p.read_text().replace('material3 = "1.5.0-alpha18"', 'material3 = "1.4.0"'))
PY
    if python3 "$SELF_TEST_DIR/lib/static_checks.py" gradle-deps --repo "$bad_m3_repo" >/dev/null 2>&1; then
        st_err "Fault injection (material3 = 1.4.0 + composeBom = 2026.06.01) passed gradle-deps"
    else
        st_ok "Fault injection (material3 = 1.4.0 + composeBom = 2026.06.01) caught by gradle-deps"
    fi

    # 15. composable-purity: expression body, param default, and "${"}"}" template bypasses must be caught
    local comp_repo="$E2E_TMPDIR/mock_repo_comp_bypass"
    cp -R "$mock_repo" "$comp_repo"
    cat >"$comp_repo/android/app/src/main/java/com/geekulator/app/ui/features/calculator/CleanExpr.kt" <<'KT'
package com.geekulator.app.ui.features.calculator
import androidx.compose.runtime.Composable
@Composable
fun CleanUnit() = Unit
KT
    if python3 "$SELF_TEST_DIR/lib/static_checks.py" kotlin-hygiene --repo "$comp_repo" --mode composable-purity >/dev/null 2>&1; then
        cat >"$comp_repo/android/app/src/main/java/com/geekulator/app/ui/features/calculator/BadExpr.kt" <<'KT'
package com.geekulator.app.ui.features.calculator
import androidx.compose.runtime.Composable
@Composable
fun BadExpr(dao: HistoryDao) = dao.getAll()
KT
        if python3 "$SELF_TEST_DIR/lib/static_checks.py" kotlin-hygiene --repo "$comp_repo" --mode composable-purity >/dev/null 2>&1; then
            st_err "Fault injection (@Composable fun BadExpr(dao: HistoryDao) = dao.getAll()) passed composable-purity"
        else
            st_ok "Fault injection (@Composable expression-body DAO bypass) caught"
        fi
    else
        st_err "Valid @Composable fun CleanUnit() = Unit unexpectedly failed composable-purity"
    fi

    printf '\nSelf-Test Summary: %d passed, %d failed\n' "$ST_PASS" "$ST_FAIL"
    [[ "$ST_FAIL" -eq 0 ]]
}

run_self_tests
