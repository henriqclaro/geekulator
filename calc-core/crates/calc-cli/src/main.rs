mod repl;

use std::io::{self, IsTerminal, Write};
use std::process::ExitCode;

fn main() -> ExitCode {
    let stdin = io::stdin();
    let stdout = io::stdout();
    let interactive = stdin.is_terminal();

    let mut out = stdout.lock();
    match repl::run_repl(stdin.lock(), &mut out, interactive) {
        Ok(()) => ExitCode::SUCCESS,
        Err(err) => {
            let _ = writeln!(io::stderr(), "E_IO:{err}");
            ExitCode::FAILURE
        }
    }
}
