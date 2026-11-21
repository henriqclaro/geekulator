use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Arc;

use crate::error::{CalcError, ResourceLimitKind};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct EvalLimits {
    pub max_ast_depth: usize,
    pub max_steps: usize,
    pub max_operand_bits: usize,
    pub max_exponent_abs: u64,
    pub max_matrix_dim: usize,
    pub working_precision: usize,
    pub display_precision: usize,
}

impl Default for EvalLimits {
    fn default() -> Self {
        Self {
            max_ast_depth: 128,
            max_steps: 10_000,
            max_operand_bits: 16_384,
            max_exponent_abs: 10_000,
            max_matrix_dim: 32,
            working_precision: 64,
            display_precision: 24,
        }
    }
}

#[derive(Debug, Clone, Default)]
pub struct CancellationToken {
    cancelled: Arc<AtomicBool>,
}

impl CancellationToken {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn cancel(&self) {
        self.cancelled.store(true, Ordering::Release);
    }

    pub fn is_cancelled(&self) -> bool {
        self.cancelled.load(Ordering::Acquire)
    }

    pub fn check(&self) -> Result<(), CalcError> {
        if self.is_cancelled() {
            Err(CalcError::Cancelled)
        } else {
            Ok(())
        }
    }
}

pub(crate) fn tick_step(
    steps: &mut usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<(), CalcError> {
    cancel.check()?;
    *steps = steps.saturating_add(1);
    if *steps > limits.max_steps {
        return Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::StepBudget,
        });
    }
    Ok(())
}
