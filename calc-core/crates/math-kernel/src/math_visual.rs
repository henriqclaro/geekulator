use std::collections::BTreeMap;

use dashu_base::{Abs, Sign};
use dashu_ratio::RBig;

use crate::cas::SymExpr;

/// Flat, FFI-friendly node for native 2D mathematical rendering in Compose.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum MathVisualNode {
    Text {
        value: String,
    },
    Identifier {
        base: String,
        subscript: Option<String>,
    },
    Row {
        children: Vec<u32>,
    },
    Fraction {
        numerator: u32,
        denominator: u32,
    },
    Power {
        base: u32,
        exponent: u32,
    },
    Sqrt {
        radicand: u32,
        index: Option<u32>,
    },
    Paren {
        inner: u32,
        left: String,
        right: String,
    },
    FunctionCall {
        name: String,
        arg: u32,
    },
}

/// Self-contained indexed visual tree returned across UniFFI in a single flat vector.
#[derive(Debug, Clone, PartialEq, Eq, Default)]
pub struct MathVisualTree {
    pub nodes: Vec<MathVisualNode>,
    pub root: u32,
}

impl MathVisualTree {
    pub fn empty() -> Self {
        Self {
            nodes: Vec::new(),
            root: 0,
        }
    }
}

struct TreeBuilder<'a> {
    nodes: Vec<MathVisualNode>,
    symbol_map: &'a BTreeMap<String, String>,
}

impl<'a> TreeBuilder<'a> {
    fn new(symbol_map: &'a BTreeMap<String, String>) -> Self {
        Self {
            nodes: Vec::with_capacity(24),
            symbol_map,
        }
    }

    fn push(&mut self, node: MathVisualNode) -> u32 {
        let id = self.nodes.len() as u32;
        self.nodes.push(node);
        id
    }

    fn text(&mut self, s: impl Into<String>) -> u32 {
        self.push(MathVisualNode::Text { value: s.into() })
    }

    fn ident(&mut self, raw_symbol: &str) -> u32 {
        let mapped = self
            .symbol_map
            .get(raw_symbol)
            .map(String::as_str)
            .unwrap_or(raw_symbol);
        let mapped = if mapped == "pi" { "π" } else { mapped };
        let (base, subscript) = split_symbol_subscript(mapped);
        self.push(MathVisualNode::Identifier { base, subscript })
    }

    fn build_expr(&mut self, expr: &SymExpr) -> u32 {
        match expr {
            SymExpr::Const(r) => self.build_const(r),
            SymExpr::Var(name) => self.ident(name),
            SymExpr::Neg(inner) => {
                let minus = self.text("−");
                let child = match inner.as_ref() {
                    SymExpr::Add(_) => {
                        let inner_id = self.build_expr(inner);
                        self.push(MathVisualNode::Paren {
                            inner: inner_id,
                            left: "(".to_string(),
                            right: ")".to_string(),
                        })
                    }
                    _ => self.build_expr(inner),
                };
                self.push(MathVisualNode::Row {
                    children: vec![minus, child],
                })
            }
            SymExpr::Add(terms) => {
                if terms.is_empty() {
                    return self.text("0");
                }
                let mut children = Vec::with_capacity(terms.len() * 2);
                for (idx, term) in terms.iter().enumerate() {
                    let (negated, inner_term) = extract_leading_neg(term);
                    if idx == 0 {
                        if negated {
                            children.push(self.text("−"));
                        }
                        children.push(self.build_expr(&inner_term));
                    } else {
                        children.push(self.text(if negated { " − " } else { " + " }));
                        children.push(self.build_expr(&inner_term));
                    }
                }
                self.push(MathVisualNode::Row { children })
            }
            SymExpr::Mul(factors) => self.build_mul(factors),
            SymExpr::Pow(base, exp) => self.build_pow(base, exp),
            SymExpr::Call(name, args) => self.build_call(name, args),
        }
    }

    fn build_const(&mut self, r: &RBig) -> u32 {
        let neg = r.sign() == Sign::Negative;
        let abs_r = r.clone().abs();
        let (num, den) = abs_r.into_parts();
        let core = if den == 1u32.into() {
            self.text(num.to_string())
        } else {
            let n = self.text(num.to_string());
            let d = self.text(den.to_string());
            self.push(MathVisualNode::Fraction {
                numerator: n,
                denominator: d,
            })
        };
        if neg {
            let minus = self.text("−");
            self.push(MathVisualNode::Row {
                children: vec![minus, core],
            })
        } else {
            core
        }
    }

    fn build_mul(&mut self, factors: &[SymExpr]) -> u32 {
        if factors.is_empty() {
            return self.text("1");
        }
        let mut sign_neg = false;
        let mut numerators: Vec<SymExpr> = Vec::new();
        let mut denominators: Vec<SymExpr> = Vec::new();

        for f in factors {
            match f {
                SymExpr::Const(r) => {
                    if r.sign() == Sign::Negative {
                        sign_neg = !sign_neg;
                    }
                    let abs_r = r.clone().abs();
                    let (num, den) = abs_r.into_parts();
                    if num != 1u32.into() {
                        numerators.push(SymExpr::Const(RBig::from(num)));
                    }
                    if den != 1u32.into() {
                        denominators.push(SymExpr::Const(RBig::from(den)));
                    }
                }
                SymExpr::Neg(inner) => {
                    sign_neg = !sign_neg;
                    numerators.push((**inner).clone());
                }
                SymExpr::Pow(b, e) => {
                    if let SymExpr::Const(r) = e.as_ref() {
                        if r.sign() == Sign::Negative {
                            let pos_exp = r.clone().abs();
                            if pos_exp == RBig::ONE {
                                denominators.push((**b).clone());
                            } else {
                                denominators.push(SymExpr::Pow(
                                    b.clone(),
                                    Box::new(SymExpr::Const(pos_exp)),
                                ));
                            }
                            continue;
                        }
                    }
                    numerators.push(f.clone());
                }
                _ => numerators.push(f.clone()),
            }
        }

        let core = if !denominators.is_empty() {
            let num_id = if numerators.is_empty() {
                self.text("1")
            } else {
                self.build_product_sequence(&numerators)
            };
            let den_id = self.build_product_sequence(&denominators);
            self.push(MathVisualNode::Fraction {
                numerator: num_id,
                denominator: den_id,
            })
        } else if numerators.is_empty() {
            self.text("1")
        } else {
            self.build_product_sequence(&numerators)
        };

        if sign_neg {
            let minus = self.text("−");
            self.push(MathVisualNode::Row {
                children: vec![minus, core],
            })
        } else {
            core
        }
    }

    fn build_product_sequence(&mut self, items: &[SymExpr]) -> u32 {
        if items.len() == 1 {
            return self.build_mul_factor(&items[0]);
        }
        let mut children = Vec::with_capacity(items.len() * 2);
        for (idx, item) in items.iter().enumerate() {
            if idx > 0 {
                children.push(self.text(" · "));
            }
            children.push(self.build_mul_factor(item));
        }
        self.push(MathVisualNode::Row { children })
    }

    fn build_mul_factor(&mut self, expr: &SymExpr) -> u32 {
        match expr {
            SymExpr::Add(_) => {
                let inner = self.build_expr(expr);
                self.push(MathVisualNode::Paren {
                    inner,
                    left: "(".to_string(),
                    right: ")".to_string(),
                })
            }
            _ => self.build_expr(expr),
        }
    }

    fn build_pow(&mut self, base: &SymExpr, exp: &SymExpr) -> u32 {
        if let SymExpr::Const(r) = exp {
            if *r == RBig::from_parts(1.into(), 2u32.into()) {
                let rad = self.build_expr(base);
                return self.push(MathVisualNode::Sqrt {
                    radicand: rad,
                    index: None,
                });
            }
            if *r == RBig::from_parts(1.into(), 3u32.into()) {
                let rad = self.build_expr(base);
                let idx = self.text("3");
                return self.push(MathVisualNode::Sqrt {
                    radicand: rad,
                    index: Some(idx),
                });
            }
            if r.sign() == Sign::Negative {
                let pos = r.clone().abs();
                let one = self.text("1");
                let den = if pos == RBig::ONE {
                    self.build_expr(base)
                } else {
                    self.build_pow(base, &SymExpr::Const(pos))
                };
                return self.push(MathVisualNode::Fraction {
                    numerator: one,
                    denominator: den,
                });
            }
        }

        let base_id = match base {
            SymExpr::Add(_) | SymExpr::Mul(_) | SymExpr::Neg(_) | SymExpr::Pow(_, _) => {
                let inner = self.build_expr(base);
                self.push(MathVisualNode::Paren {
                    inner,
                    left: "(".to_string(),
                    right: ")".to_string(),
                })
            }
            SymExpr::Const(r) if r.sign() == Sign::Negative || *r.denominator() != 1u32.into() => {
                let inner = self.build_expr(base);
                self.push(MathVisualNode::Paren {
                    inner,
                    left: "(".to_string(),
                    right: ")".to_string(),
                })
            }
            _ => self.build_expr(base),
        };
        let exp_id = self.build_expr(exp);
        self.push(MathVisualNode::Power {
            base: base_id,
            exponent: exp_id,
        })
    }

    fn build_call(&mut self, name: &str, args: &[SymExpr]) -> u32 {
        match (name, args) {
            ("sqrt", [arg]) => {
                let rad = self.build_expr(arg);
                self.push(MathVisualNode::Sqrt {
                    radicand: rad,
                    index: None,
                })
            }
            ("cbrt", [arg]) => {
                let rad = self.build_expr(arg);
                let idx = self.text("3");
                self.push(MathVisualNode::Sqrt {
                    radicand: rad,
                    index: Some(idx),
                })
            }
            ("abs", [arg]) => {
                let inner = self.build_expr(arg);
                self.push(MathVisualNode::Paren {
                    inner,
                    left: "|".to_string(),
                    right: "|".to_string(),
                })
            }
            ("exp", [arg]) => {
                let e_base = self.ident("e");
                let exp_id = self.build_expr(arg);
                self.push(MathVisualNode::Power {
                    base: e_base,
                    exponent: exp_id,
                })
            }
            ("factorial", [arg]) => {
                let base_id = match arg {
                    SymExpr::Add(_) | SymExpr::Mul(_) | SymExpr::Neg(_) => {
                        let inner = self.build_expr(arg);
                        self.push(MathVisualNode::Paren {
                            inner,
                            left: "(".to_string(),
                            right: ")".to_string(),
                        })
                    }
                    _ => self.build_expr(arg),
                };
                let bang = self.text("!");
                self.push(MathVisualNode::Row {
                    children: vec![base_id, bang],
                })
            }
            _ => {
                let arg_id = if args.len() == 1 {
                    self.build_expr(&args[0])
                } else {
                    let mut children = Vec::with_capacity(args.len() * 2);
                    for (idx, a) in args.iter().enumerate() {
                        if idx > 0 {
                            children.push(self.text(", "));
                        }
                        children.push(self.build_expr(a));
                    }
                    self.push(MathVisualNode::Row { children })
                };
                self.push(MathVisualNode::FunctionCall {
                    name: name.to_string(),
                    arg: arg_id,
                })
            }
        }
    }
}

fn extract_leading_neg(expr: &SymExpr) -> (bool, SymExpr) {
    match expr {
        SymExpr::Neg(inner) => (true, (**inner).clone()),
        SymExpr::Const(r) if r.sign() == Sign::Negative => (true, SymExpr::Const(r.clone().abs())),
        SymExpr::Mul(factors) => {
            if let Some(SymExpr::Const(r)) = factors.first() {
                if r.sign() == Sign::Negative {
                    let mut rest = Vec::with_capacity(factors.len());
                    let abs_r = r.clone().abs();
                    if abs_r != RBig::ONE {
                        rest.push(SymExpr::Const(abs_r));
                    }
                    rest.extend(factors[1..].iter().cloned());
                    let rebuilt = match rest.len() {
                        0 => SymExpr::one(),
                        1 => rest.into_iter().next().unwrap(),
                        _ => SymExpr::Mul(rest),
                    };
                    return (true, rebuilt);
                }
            }
            (false, expr.clone())
        }
        _ => (false, expr.clone()),
    }
}

/// Splits a display symbol into `(base, optional_subscript)` supporting both underscore
/// notation (`E_k`, `v_0`, `R_eq`) and Unicode subscript characters (`v₀`, `Eₖ`, `R₁`).
pub(crate) fn split_symbol_subscript(symbol: &str) -> (String, Option<String>) {
    if let Some((left, right)) = symbol.split_once('_') {
        if !left.is_empty() && !right.is_empty() {
            return (left.to_string(), Some(right.to_string()));
        }
    }
    let mut base = String::new();
    let mut sub = String::new();
    let mut in_sub = false;
    for ch in symbol.chars() {
        if let Some(plain) = decode_unicode_subscript(ch) {
            in_sub = true;
            sub.push(plain);
        } else if in_sub {
            // Trailing prime or mixed character after subscript stays in subscript
            sub.push(ch);
        } else {
            base.push(ch);
        }
    }
    if !base.is_empty() && !sub.is_empty() {
        (base, Some(sub))
    } else {
        (symbol.to_string(), None)
    }
}

fn decode_unicode_subscript(ch: char) -> Option<char> {
    match ch {
        '₀' => Some('0'),
        '₁' => Some('1'),
        '₂' => Some('2'),
        '₃' => Some('3'),
        '₄' => Some('4'),
        '₅' => Some('5'),
        '₆' => Some('6'),
        '₇' => Some('7'),
        '₈' => Some('8'),
        '₉' => Some('9'),
        'ₐ' => Some('a'),
        'ₑ' => Some('e'),
        'ₕ' => Some('h'),
        'ᵢ' => Some('i'),
        'ⱼ' => Some('j'),
        'ₖ' => Some('k'),
        'ₗ' => Some('l'),
        'ₘ' => Some('m'),
        'ₙ' => Some('n'),
        'ₒ' => Some('o'),
        'ₚ' => Some('p'),
        'ᵣ' => Some('r'),
        'ₛ' => Some('s'),
        'ₜ' => Some('t'),
        'ᵤ' => Some('u'),
        'ᵥ' => Some('v'),
        'ₓ' => Some('x'),
        _ => None,
    }
}

/// Builds a native 2D [MathVisualTree] for a single symbolic expression.
pub fn sym_expr_to_visual(expr: &SymExpr, symbol_map: &BTreeMap<String, String>) -> MathVisualTree {
    let mut builder = TreeBuilder::new(symbol_map);
    let root = builder.build_expr(expr);
    MathVisualTree {
        nodes: builder.nodes,
        root,
    }
}

/// Builds a native 2D [MathVisualTree] for an equation `lhs = rhs`.
pub fn sym_equation_to_visual(
    lhs: &SymExpr,
    rhs: &SymExpr,
    symbol_map: &BTreeMap<String, String>,
) -> MathVisualTree {
    let mut builder = TreeBuilder::new(symbol_map);
    let l = builder.build_expr(lhs);
    let eq = builder.text(" = ");
    let r = builder.build_expr(rhs);
    let root = builder.push(MathVisualNode::Row {
        children: vec![l, eq, r],
    });
    MathVisualTree {
        nodes: builder.nodes,
        root,
    }
}

/// Generates clean standard LaTeX for an equation `lhs = rhs`.
pub fn sym_equation_to_latex(
    lhs: &SymExpr,
    rhs: &SymExpr,
    symbol_map: &BTreeMap<String, String>,
) -> String {
    format!(
        "{} = {}",
        sym_expr_to_latex(lhs, symbol_map),
        sym_expr_to_latex(rhs, symbol_map)
    )
}

/// Generates clean standard LaTeX for a symbolic expression.
pub fn sym_expr_to_latex(expr: &SymExpr, symbol_map: &BTreeMap<String, String>) -> String {
    match expr {
        SymExpr::Const(r) => {
            let neg = r.sign() == Sign::Negative;
            let abs_r = r.clone().abs();
            let (num, den) = abs_r.into_parts();
            let body = if den == 1u32.into() {
                num.to_string()
            } else {
                format!("\\frac{{{num}}}{{{den}}}")
            };
            if neg {
                format!("-{body}")
            } else {
                body
            }
        }
        SymExpr::Var(name) => {
            let mapped = symbol_map
                .get(name)
                .map(String::as_str)
                .unwrap_or(name.as_str());
            symbol_to_latex(mapped)
        }
        SymExpr::Neg(inner) => match inner.as_ref() {
            SymExpr::Add(_) => format!("-\\left({}\\right)", sym_expr_to_latex(inner, symbol_map)),
            _ => format!("-{}", sym_expr_to_latex(inner, symbol_map)),
        },
        SymExpr::Add(terms) => {
            if terms.is_empty() {
                return "0".to_string();
            }
            let mut out = String::new();
            for (idx, term) in terms.iter().enumerate() {
                let (negated, inner) = extract_leading_neg(term);
                let rendered = sym_expr_to_latex(&inner, symbol_map);
                if idx == 0 {
                    if negated {
                        out.push('-');
                    }
                    out.push_str(&rendered);
                } else if negated {
                    out.push_str(" - ");
                    out.push_str(&rendered);
                } else {
                    out.push_str(" + ");
                    out.push_str(&rendered);
                }
            }
            out
        }
        SymExpr::Mul(factors) => mul_to_latex(factors, symbol_map),
        SymExpr::Pow(base, exp) => pow_to_latex(base, exp, symbol_map),
        SymExpr::Call(name, args) => call_to_latex(name, args, symbol_map),
    }
}

fn mul_to_latex(factors: &[SymExpr], symbol_map: &BTreeMap<String, String>) -> String {
    if factors.is_empty() {
        return "1".to_string();
    }
    let mut sign_neg = false;
    let mut numerators: Vec<SymExpr> = Vec::new();
    let mut denominators: Vec<SymExpr> = Vec::new();

    for f in factors {
        match f {
            SymExpr::Const(r) => {
                if r.sign() == Sign::Negative {
                    sign_neg = !sign_neg;
                }
                let abs_r = r.clone().abs();
                let (num, den) = abs_r.into_parts();
                if num != 1u32.into() {
                    numerators.push(SymExpr::Const(RBig::from(num)));
                }
                if den != 1u32.into() {
                    denominators.push(SymExpr::Const(RBig::from(den)));
                }
            }
            SymExpr::Neg(inner) => {
                sign_neg = !sign_neg;
                numerators.push((**inner).clone());
            }
            SymExpr::Pow(b, e) => {
                if let SymExpr::Const(r) = e.as_ref() {
                    if r.sign() == Sign::Negative {
                        let pos_exp = r.clone().abs();
                        if pos_exp == RBig::ONE {
                            denominators.push((**b).clone());
                        } else {
                            denominators
                                .push(SymExpr::Pow(b.clone(), Box::new(SymExpr::Const(pos_exp))));
                        }
                        continue;
                    }
                }
                numerators.push(f.clone());
            }
            _ => numerators.push(f.clone()),
        }
    }

    let join_prod = |items: &[SymExpr]| -> String {
        items
            .iter()
            .map(|it| match it {
                SymExpr::Add(_) => format!("\\left({}\\right)", sym_expr_to_latex(it, symbol_map)),
                _ => sym_expr_to_latex(it, symbol_map),
            })
            .collect::<Vec<_>>()
            .join(" \\cdot ")
    };

    let body = if !denominators.is_empty() {
        let num_s = if numerators.is_empty() {
            "1".to_string()
        } else {
            join_prod(&numerators)
        };
        let den_s = join_prod(&denominators);
        format!("\\frac{{{num_s}}}{{{den_s}}}")
    } else if numerators.is_empty() {
        "1".to_string()
    } else {
        join_prod(&numerators)
    };

    if sign_neg {
        format!("-{body}")
    } else {
        body
    }
}

fn pow_to_latex(base: &SymExpr, exp: &SymExpr, symbol_map: &BTreeMap<String, String>) -> String {
    if let SymExpr::Const(r) = exp {
        if *r == RBig::from_parts(1.into(), 2u32.into()) {
            return format!("\\sqrt{{{}}}", sym_expr_to_latex(base, symbol_map));
        }
        if *r == RBig::from_parts(1.into(), 3u32.into()) {
            return format!("\\sqrt[3]{{{}}}", sym_expr_to_latex(base, symbol_map));
        }
        if r.sign() == Sign::Negative {
            let pos = r.clone().abs();
            let den = if pos == RBig::ONE {
                sym_expr_to_latex(base, symbol_map)
            } else {
                pow_to_latex(base, &SymExpr::Const(pos), symbol_map)
            };
            return format!("\\frac{{1}}{{{den}}}");
        }
    }
    let base_s = match base {
        SymExpr::Add(_) | SymExpr::Mul(_) | SymExpr::Neg(_) | SymExpr::Pow(_, _) => {
            format!("\\left({}\\right)", sym_expr_to_latex(base, symbol_map))
        }
        SymExpr::Const(r) if r.sign() == Sign::Negative || *r.denominator() != 1u32.into() => {
            format!("\\left({}\\right)", sym_expr_to_latex(base, symbol_map))
        }
        _ => sym_expr_to_latex(base, symbol_map),
    };
    let exp_s = sym_expr_to_latex(exp, symbol_map);
    format!("{base_s}^{{{exp_s}}}")
}

fn call_to_latex(name: &str, args: &[SymExpr], symbol_map: &BTreeMap<String, String>) -> String {
    match (name, args) {
        ("sqrt", [arg]) => format!("\\sqrt{{{}}}", sym_expr_to_latex(arg, symbol_map)),
        ("cbrt", [arg]) => format!("\\sqrt[3]{{{}}}", sym_expr_to_latex(arg, symbol_map)),
        ("abs", [arg]) => format!("\\left|{}\\right|", sym_expr_to_latex(arg, symbol_map)),
        ("exp", [arg]) => format!("e^{{{}}}", sym_expr_to_latex(arg, symbol_map)),
        ("factorial", [arg]) => match arg {
            SymExpr::Add(_) | SymExpr::Mul(_) | SymExpr::Neg(_) => {
                format!("\\left({}\\right)!", sym_expr_to_latex(arg, symbol_map))
            }
            _ => format!("{}!", sym_expr_to_latex(arg, symbol_map)),
        },
        _ => {
            let latex_fn = match name {
                "sin" | "cos" | "tan" | "sec" | "csc" | "cot" | "sinh" | "cosh" | "tanh"
                | "arcsin" | "arccos" | "arctan" | "ln" | "log" => format!("\\{name}"),
                "asin" => "\\arcsin".to_string(),
                "acos" => "\\arccos".to_string(),
                "atan" => "\\arctan".to_string(),
                other => format!("\\operatorname{{{other}}}"),
            };
            let args_s = args
                .iter()
                .map(|a| sym_expr_to_latex(a, symbol_map))
                .collect::<Vec<_>>()
                .join(", ");
            format!("{latex_fn}\\left({args_s}\\right)")
        }
    }
}

fn symbol_to_latex(sym: &str) -> String {
    if sym == "pi" {
        return "\\pi".to_string();
    }
    let (base, sub) = split_symbol_subscript(sym);
    let base_latex = greek_to_latex(&base);
    match sub {
        Some(s) => format!("{base_latex}_{{{}}}", greek_to_latex(&s)),
        None => base_latex,
    }
}

fn greek_to_latex(s: &str) -> String {
    let mut out = String::with_capacity(s.len() + 4);
    for ch in s.chars() {
        match ch {
            'π' => out.push_str("\\pi "),
            'Δ' => out.push_str("\\Delta "),
            'θ' => out.push_str("\\theta "),
            'ω' => out.push_str("\\omega "),
            'λ' => out.push_str("\\lambda "),
            'ρ' => out.push_str("\\rho "),
            'μ' => out.push_str("\\mu "),
            'φ' | 'ϕ' => out.push_str("\\phi "),
            'α' => out.push_str("\\alpha "),
            'β' => out.push_str("\\beta "),
            'γ' => out.push_str("\\gamma "),
            'σ' => out.push_str("\\sigma "),
            'η' => out.push_str("\\eta "),
            'τ' => out.push_str("\\tau "),
            'ε' => out.push_str("\\varepsilon "),
            'Ω' => out.push_str("\\Omega "),
            _ => out.push(ch),
        }
    }
    out.trim_end().to_string()
}

/// Converts any user expression or formatted result string into clean LaTeX.
/// Uses the Rust parser for mathematical expressions and falls back gracefully
/// for unit-bearing or preformatted strings.
pub fn format_expression_latex(raw: &str) -> String {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return String::new();
    }

    // Handle matrix literal / formatted matrix output: [[a, b], [c, d]]
    if trimmed.starts_with("[[") && trimmed.ends_with("]]") {
        if let Some(latex_mat) = try_format_matrix_latex(trimmed) {
            return latex_mat;
        }
    }

    // Handle indefinite integral suffix ` + C`
    let (core, has_plus_c) = if let Some(prefix) = trimmed.strip_suffix(" + C") {
        (prefix.trim(), true)
    } else {
        (trimmed, false)
    };

    // Normalize display middle-dot and minus signs before lexing
    let normalized = core
        .replace(['·', '×'], "*")
        .replace('÷', "/")
        .replace('−', "-");

    let limits = crate::limits::EvalLimits::default();
    let cancel = crate::limits::CancellationToken::new();
    let mut steps = 0usize;
    if let Ok(tokens) = crate::lexer::tokenize(&normalized, &limits, &cancel, &mut steps) {
        if let Ok(crate::parser::Stmt::Expr(expr)) = crate::parser::parse_stmt(
            &normalized,
            &tokens,
            crate::parser::ParseMode::Strict,
            &limits,
            &cancel,
            &mut steps,
        ) {
            let mut rendered = ast_expr_to_latex(&normalized, &expr, 0);
            if has_plus_c {
                rendered.push_str(" + C");
            }
            return rendered;
        }
    }

    // Fallback: format scientific notation & Greek symbols cleanly
    escape_latex_fallback(trimmed)
}

fn try_format_matrix_latex(raw: &str) -> Option<String> {
    let inner = raw.strip_prefix('[')?.strip_suffix(']')?.trim();
    let mut rows = Vec::new();
    let mut depth = 0i32;
    let mut start = None;
    for (idx, ch) in inner.char_indices() {
        match ch {
            '[' => {
                if depth == 0 {
                    start = Some(idx + 1);
                }
                depth += 1;
            }
            ']' => {
                depth -= 1;
                if depth == 0 {
                    if let Some(s) = start.take() {
                        let row_str = &inner[s..idx];
                        let cells: Vec<String> = row_str
                            .split([',', ';'])
                            .map(|c| format_expression_latex(c.trim()))
                            .collect();
                        rows.push(cells.join(" & "));
                    }
                }
            }
            _ => {}
        }
    }
    if rows.is_empty() {
        return None;
    }
    Some(format!(
        "\\begin{{bmatrix}} {} \\end{{bmatrix}}",
        rows.join(" \\\\ ")
    ))
}

fn ast_expr_to_latex(src: &str, expr: &crate::parser::Expr, parent_prec: u8) -> String {
    use crate::parser::{BinOp, CmpOp, Expr, InlineCalculusExpr, LogicOp, PostfixOp, UnaryOp};
    match expr {
        Expr::Number {
            byte_start,
            byte_len,
        } => format_number_latex(&src[*byte_start..(*byte_start + *byte_len)]),
        Expr::Ident {
            byte_start,
            byte_len,
        } => {
            let name = &src[*byte_start..(*byte_start + *byte_len)];
            match name {
                "pi" | "π" => "\\pi".to_string(),
                "inf" | "∞" => "\\infty".to_string(),
                "theta" => "\\theta".to_string(),
                "alpha" => "\\alpha".to_string(),
                "beta" => "\\beta".to_string(),
                "gamma" => "\\gamma".to_string(),
                "delta" => "\\delta".to_string(),
                "omega" => "\\omega".to_string(),
                "phi" => "\\phi".to_string(),
                "sigma" => "\\sigma".to_string(),
                "lambda" => "\\lambda".to_string(),
                "mu" => "\\mu".to_string(),
                other => greek_to_latex(other),
            }
        }
        Expr::Unary { op, rhs } => match op {
            UnaryOp::Neg => {
                let s = format!("-{}", ast_expr_to_latex(src, rhs, 3));
                if parent_prec > 2 {
                    format!("\\left({s}\\right)")
                } else {
                    s
                }
            }
            UnaryOp::Plus => format!("+{}", ast_expr_to_latex(src, rhs, 3)),
            UnaryOp::Sqrt => format!("\\sqrt{{{}}}", ast_expr_to_latex(src, rhs, 0)),
            UnaryOp::Cbrt => format!("\\sqrt[3]{{{}}}", ast_expr_to_latex(src, rhs, 0)),
            UnaryOp::Not => format!("\\neg {}", ast_expr_to_latex(src, rhs, 3)),
        },
        Expr::Postfix { op, lhs } => {
            let inner_s = ast_expr_to_latex(src, lhs, 4);
            match op {
                PostfixOp::Factorial => format!("{inner_s}!"),
                PostfixOp::Percent => format!("{inner_s}\\%"),
                PostfixOp::PerMille => format!("{inner_s}\\text{{‰}}"),
                PostfixOp::PowInt(n) => format!("{inner_s}^{{{n}}}"),
            }
        }
        Expr::Binary {
            op,
            lhs,
            rhs,
            implicit: _,
        } => match op {
            BinOp::Div => format!(
                "\\frac{{{}}}{{{}}}",
                ast_expr_to_latex(src, lhs, 0),
                ast_expr_to_latex(src, rhs, 0)
            ),
            BinOp::Pow => {
                let b = ast_expr_to_latex(src, lhs, 4);
                let e = ast_expr_to_latex(src, rhs, 0);
                format!("{b}^{{{e}}}")
            }
            BinOp::Mul => {
                let s = format!(
                    "{} \\cdot {}",
                    ast_expr_to_latex(src, lhs, 2),
                    ast_expr_to_latex(src, rhs, 2)
                );
                if parent_prec > 2 {
                    format!("\\left({s}\\right)")
                } else {
                    s
                }
            }
            BinOp::Add => {
                let s = format!(
                    "{} + {}",
                    ast_expr_to_latex(src, lhs, 1),
                    ast_expr_to_latex(src, rhs, 1)
                );
                if parent_prec > 1 {
                    format!("\\left({s}\\right)")
                } else {
                    s
                }
            }
            BinOp::Sub => {
                let s = format!(
                    "{} - {}",
                    ast_expr_to_latex(src, lhs, 1),
                    ast_expr_to_latex(src, rhs, 2)
                );
                if parent_prec > 1 {
                    format!("\\left({s}\\right)")
                } else {
                    s
                }
            }
            BinOp::PolarAngle => format!(
                "{} \\angle {}",
                ast_expr_to_latex(src, lhs, 2),
                ast_expr_to_latex(src, rhs, 2)
            ),
        },
        Expr::ChainedComparison { operands, ops } => {
            let mut out = ast_expr_to_latex(src, &operands[0], 0);
            for (op, rhs) in ops.iter().zip(operands.iter().skip(1)) {
                let sym = match op {
                    CmpOp::Eq => "=",
                    CmpOp::Ne => "\\neq",
                    CmpOp::Lt => "<",
                    CmpOp::Le => "\\le",
                    CmpOp::Gt => ">",
                    CmpOp::Ge => "\\ge",
                };
                out.push(' ');
                out.push_str(sym);
                out.push(' ');
                out.push_str(&ast_expr_to_latex(src, rhs, 0));
            }
            out
        }
        Expr::Logical { op, lhs, rhs } => {
            let sym = match op {
                LogicOp::And => "\\land",
                LogicOp::Or => "\\lor",
                LogicOp::Xor => "\\oplus",
            };
            format!(
                "{} {sym} {}",
                ast_expr_to_latex(src, lhs, 0),
                ast_expr_to_latex(src, rhs, 0)
            )
        }
        Expr::Convert { lhs, rhs_src, .. } => format!(
            "{} \\to \\text{{{}}}",
            ast_expr_to_latex(src, lhs, 0),
            rhs_src.trim()
        ),
        Expr::Call {
            name_start,
            name_len,
            args,
        } => {
            let name = &src[*name_start..(*name_start + *name_len)];
            let rendered_args: Vec<String> =
                args.iter().map(|a| ast_expr_to_latex(src, a, 0)).collect();
            match name {
                "sqrt" if rendered_args.len() == 1 => format!("\\sqrt{{{}}}", rendered_args[0]),
                "cbrt" if rendered_args.len() == 1 => {
                    format!("\\sqrt[3]{{{}}}", rendered_args[0])
                }
                "abs" if rendered_args.len() == 1 => {
                    format!("\\left| {} \\right|", rendered_args[0])
                }
                "sin" | "cos" | "tan" | "csc" | "sec" | "cot" | "sinh" | "cosh" | "tanh" | "ln"
                | "log" | "exp" | "det" | "lim" => {
                    format!("\\{}\\left({}\\right)", name, rendered_args.join(", "))
                }
                "asin" => format!("\\arcsin\\left({}\\right)", rendered_args.join(", ")),
                "acos" => format!("\\arccos\\left({}\\right)", rendered_args.join(", ")),
                "atan" => format!("\\arctan\\left({}\\right)", rendered_args.join(", ")),
                _ => format!(
                    "\\operatorname{{{}}}\\left({}\\right)",
                    name,
                    rendered_args.join(", ")
                ),
            }
        }
        Expr::List(items) => {
            if items.iter().all(|e| matches!(e, Expr::List(_))) && !items.is_empty() {
                let row_strs: Vec<String> = items
                    .iter()
                    .map(|row| {
                        if let Expr::List(cells) = row {
                            cells
                                .iter()
                                .map(|c| ast_expr_to_latex(src, c, 0))
                                .collect::<Vec<_>>()
                                .join(" & ")
                        } else {
                            String::new()
                        }
                    })
                    .collect();
                format!(
                    "\\begin{{bmatrix}} {} \\end{{bmatrix}}",
                    row_strs.join(" \\\\ ")
                )
            } else {
                let parts: Vec<String> =
                    items.iter().map(|e| ast_expr_to_latex(src, e, 0)).collect();
                format!("\\left[ {} \\right]", parts.join(", "))
            }
        }
        Expr::InlineCalculus(calc) => match calc.as_ref() {
            InlineCalculusExpr::SymDiff { expr, var } => format!(
                "\\frac{{d}}{{d{var}}}\\left({}\\right)",
                ast_expr_to_latex(src, expr, 0)
            ),
            InlineCalculusExpr::PointDeriv { expr, var, point } => format!(
                "\\left.\\frac{{d}}{{d{var}}}\\left({}\\right)\\right|_{{{var} = {}}}",
                ast_expr_to_latex(src, expr, 0),
                ast_expr_to_latex(src, point, 0)
            ),
            InlineCalculusExpr::DefiniteIntegral {
                expr,
                var,
                lower,
                upper,
            } => format!(
                "\\int_{{{}}}^{{{}}} {} \\, d{var}",
                ast_expr_to_latex(src, lower, 0),
                ast_expr_to_latex(src, upper, 0),
                ast_expr_to_latex(src, expr, 0)
            ),
            InlineCalculusExpr::IndefiniteIntegral { expr, var } => {
                format!("\\int {} \\, d{var}", ast_expr_to_latex(src, expr, 0))
            }
            InlineCalculusExpr::Summation {
                expr,
                var,
                start,
                end,
            } => format!(
                "\\sum_{{{var} = {}}}^{{{}}} {}",
                ast_expr_to_latex(src, start, 0),
                ast_expr_to_latex(src, end, 0),
                ast_expr_to_latex(src, expr, 0)
            ),
            InlineCalculusExpr::Product {
                expr,
                var,
                start,
                end,
            } => format!(
                "\\prod_{{{var} = {}}}^{{{}}} {}",
                ast_expr_to_latex(src, start, 0),
                ast_expr_to_latex(src, end, 0),
                ast_expr_to_latex(src, expr, 0)
            ),
        },
    }
}

fn format_number_latex(s: &str) -> String {
    if let Some((mantissa, exp)) = s.split_once(['e', 'E']) {
        let exp_clean = exp.trim_start_matches('+');
        format!("{mantissa} \\times 10^{{{exp_clean}}}")
    } else {
        s.to_string()
    }
}

fn escape_latex_fallback(s: &str) -> String {
    greek_to_latex(s)
        .replace('·', " \\cdot ")
        .replace('×', " \\times ")
        .replace('÷', " \\div ")
        .replace('∞', "\\infty")
        .replace('≠', "\\neq")
        .replace('≤', "\\le")
        .replace('≥', "\\ge")
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::formulas::{find_formula, isolate_formula_variable};
    use crate::limits::{CancellationToken, EvalLimits};

    #[test]
    fn kinetic_energy_isolated_velocity_produces_sqrt_fraction_tree_and_latex() {
        let limits = EvalLimits::default();
        let cancel = CancellationToken::new();
        let iso = isolate_formula_variable("phys_en_kinetic", "v", &limits, &cancel)
            .expect("should isolate v");
        assert!(iso.isolated_latex.contains("\\sqrt{"));
        assert!(iso.isolated_latex.contains("\\frac{"));
        assert!(iso
            .isolated_visual
            .nodes
            .iter()
            .any(|n| matches!(n, MathVisualNode::Sqrt { .. })));
        assert!(iso
            .isolated_visual
            .nodes
            .iter()
            .any(|n| matches!(n, MathVisualNode::Fraction { .. })));
    }

    #[test]
    fn torricelli_has_standard_form_and_power_nodes() {
        let def = find_formula("phys_kin_torricelli").expect("torricelli exists");
        assert!(crate::formulas::formula_has_standard_form(def));
        let (visual, latex, ascii) = crate::formulas::build_formula_canonical_representations(def);
        assert!(latex.contains("v^{2}"));
        assert!(ascii.contains("v^2"));
        assert!(visual
            .nodes
            .iter()
            .any(|n| matches!(n, MathVisualNode::Power { .. })));
    }

    #[test]
    fn hooke_does_not_have_separate_standard_form() {
        let def = find_formula("phys_dyn_hooke").expect("hooke exists");
        assert!(!crate::formulas::formula_has_standard_form(def));
    }

    #[test]
    fn format_expression_latex_handles_fractions_roots_matrices_and_scientific() {
        assert_eq!(format_expression_latex("3/4"), "\\frac{3}{4}");
        assert_eq!(format_expression_latex("sqrt(2)"), "\\sqrt{2}");
        assert_eq!(format_expression_latex("12·x"), "12 \\cdot x");
        assert_eq!(format_expression_latex("x^2 + C"), "x^{2} + C");
        assert_eq!(
            format_expression_latex("[[1, 2], [3, 4]]"),
            "\\begin{bmatrix} 1 & 2 \\\\ 3 & 4 \\end{bmatrix}"
        );
        assert_eq!(format_expression_latex("1.5e-4"), "1.5 \\times 10^{-4}");
    }
}
