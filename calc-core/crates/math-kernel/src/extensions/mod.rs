//! Pluggable Domain Extension Architecture (`ExtensionDomain`)
//!
//! This module defines the extension contract that enables future specialized calculation
//! domains to plug into `math-kernel` **without modifying `lexer/` or `parser/`**.
//!
//! ## Plugging in Future Domains
//!
//! ### 1. Programmer Mode (`DomainKind::Programmer`)
//! Future bitwise, radix, and IEEE-754 operations register as a domain implementing
//! [`ExtensionDomain`]:
//! - Functions: `bit_and(a; b)`, `bit_or(a; b)`, `bit_xor(a; b)`, `bit_not(a)`, `shl(a; n)`,
//!   `shr(a; n)`, `rotl(a; n)`, `rotr(a; n)`, `ieee754_bits(x)`.
//! - Display overrides: [`ExtensionDomain::format_override`] formats integer scalars into
//!   hexadecimal (`0x...`), binary (`0b...`), or octal (`0o...`) representations when
//!   Programmer mode is active.
//!
//! ### 2. Financial Mode (`DomainKind::Financial`)
//! Future time-value-of-money and cashflow routines register as a domain implementing
//! [`ExtensionDomain`]:
//! - Functions: `pmt(rate; nper; pv)`, `pv(rate; nper; pmt)`, `fv(rate; nper; pmt; pv)`,
//!   `npv(rate; cf1; cf2; ...)`, `irr(cf0; cf1; ...)`, `amort_interest(rate; per; nper; pv)`.
//! - Display overrides: [`ExtensionDomain::format_override`] can format monetary scalars
//!   with fixed currency precision without altering the underlying arbitrary-precision value.
//!
//! All extension hooks receive [`EvalLimits`] and [`CancellationToken`] so custom domain
//! routines obey the exact same memory, iteration-budget, and cooperative-cancellation
//! guardrails as built-in math primitives.

use std::sync::Arc;

use crate::error::CalcError;
use crate::limits::{CancellationToken, EvalLimits};
use crate::value::{DomainKind, EvalValue};

/// Contract for pluggable mathematical domains (e.g., Programmer, Financial).
pub trait ExtensionDomain: Send + Sync {
    /// Identifies the domain category for routing and UI presentation.
    fn kind(&self) -> DomainKind;

    /// Stable machine-readable name (e.g., `"standard"`, `"programmer"`, `"financial"`).
    fn domain_name(&self) -> &'static str {
        match self.kind() {
            DomainKind::Standard => "standard",
            DomainKind::Programmer => "programmer",
            DomainKind::Financial => "financial",
        }
    }

    /// Evaluates a domain-specific function call (e.g. `bit_xor(a; b)` or `pmt(r; n; pv)`).
    ///
    /// Return `None` if this domain does not own `name` so dispatch continues to other
    /// registered domains or user-defined functions.
    fn eval_function(
        &self,
        name: &str,
        args: &[f64],
        limits: &EvalLimits,
        cancel: &CancellationToken,
    ) -> Option<Result<f64, CalcError>> {
        let _ = (name, args, limits, cancel);
        None
    }

    /// Evaluates a domain-specific binary operator hook when invoked by an extension router.
    ///
    /// Return `None` if this domain does not handle `symbol`.
    fn eval_binary_operator(
        &self,
        symbol: &str,
        lhs: f64,
        rhs: f64,
        limits: &EvalLimits,
        cancel: &CancellationToken,
    ) -> Option<Result<f64, CalcError>> {
        let _ = (symbol, lhs, rhs, limits, cancel);
        None
    }

    /// Optional display formatter override for values produced while this domain is active.
    fn format_override(&self, value: &EvalValue) -> Option<String> {
        let _ = value;
        None
    }
}

/// Default built-in scientific/symbolic domain.
#[derive(Debug, Clone, Copy, Default)]
pub struct StandardDomain;

impl ExtensionDomain for StandardDomain {
    fn kind(&self) -> DomainKind {
        DomainKind::Standard
    }
}

/// Ordered registry of active [`ExtensionDomain`] plugins attached to a [`crate::CalcSession`].
#[derive(Clone, Default)]
pub struct ExtensionRegistry {
    domains: Vec<Arc<dyn ExtensionDomain>>,
}

impl std::fmt::Debug for ExtensionRegistry {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        let names: Vec<&'static str> = self.domains.iter().map(|d| d.domain_name()).collect();
        f.debug_struct("ExtensionRegistry")
            .field("domains", &names)
            .finish()
    }
}

impl ExtensionRegistry {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn register(&mut self, domain: Arc<dyn ExtensionDomain>) {
        self.domains.push(domain);
    }

    pub fn is_empty(&self) -> bool {
        self.domains.is_empty()
    }

    pub fn len(&self) -> usize {
        self.domains.len()
    }

    pub fn dispatch_function(
        &self,
        name: &str,
        args: &[f64],
        limits: &EvalLimits,
        cancel: &CancellationToken,
    ) -> Option<Result<f64, CalcError>> {
        for domain in &self.domains {
            if let Some(res) = domain.eval_function(name, args, limits, cancel) {
                return Some(res);
            }
        }
        None
    }

    pub fn dispatch_binary_operator(
        &self,
        symbol: &str,
        lhs: f64,
        rhs: f64,
        limits: &EvalLimits,
        cancel: &CancellationToken,
    ) -> Option<Result<f64, CalcError>> {
        for domain in &self.domains {
            if let Some(res) = domain.eval_binary_operator(symbol, lhs, rhs, limits, cancel) {
                return Some(res);
            }
        }
        None
    }

    pub fn format_override(&self, value: &EvalValue) -> Option<String> {
        for domain in &self.domains {
            if let Some(formatted) = domain.format_override(value) {
                return Some(formatted);
            }
        }
        None
    }
}
