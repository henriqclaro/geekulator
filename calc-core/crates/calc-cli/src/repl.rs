use std::io::{self, BufRead, Write};

use math_kernel::{AngleMode, CalcError, CalcSession, CancellationToken, EvalValue};

pub fn run_repl<R: BufRead, W: Write>(
    mut reader: R,
    writer: &mut W,
    interactive: bool,
) -> io::Result<()> {
    let mut session = CalcSession::new();
    let mut line = String::new();

    loop {
        if interactive {
            write!(writer, "> ")?;
            writer.flush()?;
        }

        line.clear();
        if reader.read_line(&mut line)? == 0 {
            if interactive {
                writeln!(writer)?;
            }
            break;
        }

        let trimmed = line.trim();
        if trimmed.is_empty() {
            continue;
        }

        match trimmed {
            ":quit" | ":exit" | ":q" => break,
            ":rad" => {
                session.set_angle_mode(AngleMode::Radians);
                writeln!(writer, "angle_mode: Radians")?;
            }
            ":deg" => {
                session.set_angle_mode(AngleMode::Degrees);
                writeln!(writer, "angle_mode: Degrees")?;
            }
            ":grad" => {
                session.set_angle_mode(AngleMode::Gradians);
                writeln!(writer, "angle_mode: Gradians")?;
            }
            ":limits" => {
                let l = session.limits();
                writeln!(
                    writer,
                    "limits: max_ast_depth={} max_steps={} max_operand_bits={} max_exponent_abs={} working_precision={} display_precision={}",
                    l.max_ast_depth,
                    l.max_steps,
                    l.max_operand_bits,
                    l.max_exponent_abs,
                    l.working_precision,
                    l.display_precision
                )?;
            }
            ":help" | ":h" => {
                writeln!(
                    writer,
                    "commands: :preview <expr> | :rad | :deg | :grad | :limits | :help | :quit | :exit | <expr>"
                )?;
            }
            _ if trimmed == ":preview"
                || trimmed.starts_with(":preview ")
                || trimmed.starts_with(":preview\t") =>
            {
                let expr = trimmed.strip_prefix(":preview").unwrap_or("").trim_start();
                let cancel = CancellationToken::new();
                write_eval_result(writer, session.evaluate_preview(expr, &cancel))?;
            }
            _ if trimmed.starts_with(':') => {
                writeln!(writer, "ERR UnknownCommand({trimmed})")?;
            }
            _ => {
                write_eval_result(writer, session.commit_expression(trimmed))?;
            }
        }
    }

    Ok(())
}

fn write_eval_result<W: Write>(
    writer: &mut W,
    result: Result<EvalValue, CalcError>,
) -> io::Result<()> {
    match result {
        Ok(EvalValue::Scalar {
            formatted,
            exact_rational,
        }) => {
            if let Some((numer, denom)) = exact_rational {
                writeln!(writer, "= {formatted} ({numer}/{denom})")
            } else {
                writeln!(writer, "= {formatted}")
            }
        }
        Ok(EvalValue::Complex {
            formatted_rect,
            formatted_polar,
            ..
        }) => writeln!(writer, "= {formatted_rect} [{formatted_polar}]"),
        Ok(EvalValue::Quantity { formatted, .. }) => writeln!(writer, "= {formatted}"),
        Ok(EvalValue::Symbolic { pretty, .. }) => writeln!(writer, "= {pretty}"),
        Ok(EvalValue::Matrix { rows, cols, cells }) => {
            writeln!(writer, "= Matrix({rows}x{cols}): [{}]", cells.join(", "))
        }
        Ok(EvalValue::Boolean(b)) => writeln!(writer, "= {b}"),
        Ok(_) => writeln!(writer, "= <unknown>"),
        Err(err) => writeln!(writer, "ERR {err:?}"),
    }
}

#[cfg(test)]
mod tests {
    use std::io::Cursor;

    use super::*;

    fn run_script(script: &str, interactive: bool) -> String {
        let mut out = Vec::new();
        run_repl(Cursor::new(script.as_bytes()), &mut out, interactive).expect("repl io ok");
        String::from_utf8(out).expect("valid utf8")
    }

    #[test]
    fn repl_evaluates_expressions_and_preview() {
        let out = run_script("0.1 + 0.2\n1 / 3\n:preview 2*(3+4\n2*(3+4\n", false);
        let lines: Vec<&str> = out.lines().collect();
        assert_eq!(lines[0], "= 0.3");
        assert_eq!(lines[1], "= 0.333333333333333333333333 (1/3)");
        assert_eq!(lines[2], "= 14");
        assert!(
            lines[3].starts_with("ERR Syntax { kind: UnclosedParenthesis"),
            "got: {}",
            lines[3]
        );
    }

    #[test]
    fn repl_handles_limits_help_blank_unknown_and_quit() {
        let out = run_script(
            "\n   \n:limits\n:help\n:foo\n9^(9^9)\n1/0\n:quit\n2+2\n",
            false,
        );
        assert!(out.contains("limits: max_ast_depth=128"));
        assert!(out.contains("commands: :preview <expr>"));
        assert!(out.contains("ERR UnknownCommand(:foo)"));
        assert!(out.contains("ERR ResourceLimitExceeded { kind: ExponentTooLarge }"));
        assert!(out.contains("ERR DivisionByZero"));
        assert!(!out.contains("= 4"));
    }

    #[test]
    fn repl_interactive_prompts_and_exits_cleanly_on_eof() {
        let out = run_script("1+2\n", true);
        assert_eq!(out, "> = 3\n> \n");

        let exit_out = run_script(":exit\n99\n", false);
        assert_eq!(exit_out, "");
    }
}
