pub mod diff;
pub mod expr;
pub mod simplify;

pub use diff::differentiate;
pub use expr::SymExpr;
pub use simplify::{expand, simplify};
