use std::io::Write;
use std::process::{Command, Stdio};

#[test]
fn cli_binary_evaluates_piped_session_and_quits() {
    let mut child = Command::new(env!("CARGO_BIN_EXE_calc-cli"))
        .stdin(Stdio::piped())
        .stdout(Stdio::piped())
        .stderr(Stdio::piped())
        .spawn()
        .expect("spawn calc-cli");

    {
        let stdin = child.stdin.as_mut().expect("stdin");
        writeln!(stdin, "0.1 + 0.2").expect("write");
        writeln!(stdin, ":preview 2*(3+4").expect("write");
        writeln!(stdin, "9^(9^9)").expect("write");
        writeln!(stdin, ":limits").expect("write");
        writeln!(stdin, ":quit").expect("write");
    }

    let output = child.wait_with_output().expect("wait");
    assert!(output.status.success());
    assert!(output.stderr.is_empty());

    let stdout = String::from_utf8(output.stdout).expect("utf8");
    assert!(stdout.contains("= 0.3\n"));
    assert!(stdout.contains("= 14\n"));
    assert!(stdout.contains("ERR ResourceLimitExceeded { kind: ExponentTooLarge }\n"));
    assert!(stdout.contains("limits: max_ast_depth=128"));
}

#[test]
fn cli_binary_exits_cleanly_on_eof() {
    let mut child = Command::new(env!("CARGO_BIN_EXE_calc-cli"))
        .stdin(Stdio::piped())
        .stdout(Stdio::piped())
        .stderr(Stdio::piped())
        .spawn()
        .expect("spawn calc-cli");

    {
        let stdin = child.stdin.as_mut().expect("stdin");
        writeln!(stdin, "1+2").expect("write");
    }

    let output = child.wait_with_output().expect("wait");
    assert!(output.status.success());
    assert!(output.stderr.is_empty());
    assert_eq!(String::from_utf8(output.stdout).expect("utf8"), "= 3\n");
}
