use std::collections::HashSet;
use std::sync::OnceLock;

use base64::engine::general_purpose::STANDARD as BASE64_STANDARD;
use base64::Engine;
use regex::Regex;
use serde_json::{Map, Value};

use crate::features::market_data::models::factsheet::{
    FactsheetAllocationItem, FactsheetHoldingItem,
};

pub(crate) fn management_style_desc(code: &str) -> Option<&'static str> {
    match code {
        "AM" => Some("AM - Active Management"),
        "AN" => Some("AN - Feeder Fund (Active Master)"),
        "PM" => Some("PM - Passive / Index Tracking"),
        "PN" => Some("PN - Feeder Fund (Passive Master)"),
        "IM" => Some("IM - Inverse"),
        "IN" => Some("IN - Feeder Fund (Inverse Master)"),
        "LM" => Some("LM - Leveraged"),
        "LN" => Some("LN - Feeder Fund (Leveraged Master)"),
        "BH" => Some("BH - Buy-and-Hold"),
        "SM" => Some("SM - Index Tracking (Occasional Alpha)"),
        "OT" => Some("OT - Others"),
        _ => None,
    }
}

pub(crate) fn pvd_foreign_risk_desc(code: &str) -> Option<&'static str> {
    match code {
        "01" => Some("Foreign Investment Only"),
        "02" => Some("Domestic & Foreign Investment"),
        "03" => Some("Domestic Investment Only"),
        _ => None,
    }
}

pub fn clean_str(value: Option<&Value>) -> Option<String> {
    let val = value?;
    if val.is_null() {
        return None;
    }
    let text = if let Some(s) = val.as_str() {
        s.trim().to_string()
    } else {
        val.to_string().trim().to_string()
    };
    (!text.is_empty()).then_some(text)
}

pub fn parse_float(value: Option<&Value>) -> Option<f64> {
    let val = value?;
    if val.is_null() || val.is_boolean() {
        return None;
    }
    if let Some(num) = val.as_f64() {
        return num.is_finite().then_some(num);
    }
    let text = val
        .as_str()
        .map(str::to_string)
        .unwrap_or_else(|| val.to_string());
    let cleaned = text.trim().replace(',', "");
    let cleaned = cleaned.trim_end_matches('%');
    if cleaned.is_empty() || cleaned == "-" {
        return None;
    }
    cleaned.parse::<f64>().ok().filter(|num| num.is_finite())
}

pub fn parse_int(value: Option<&Value>, default: i32) -> i32 {
    parse_float(value).map(|n| n as i32).unwrap_or(default)
}

pub fn format_fee_rate(value: Option<&Value>) -> Option<String> {
    let text = clean_str(value)?;
    if let Some(num) = parse_float(value) {
        let formatted = format!("{num:.4}");
        let trimmed = formatted.trim_end_matches('0').trim_end_matches('.');
        return Some(format!("{trimmed}%"));
    }
    Some(text)
}

pub fn decode_policy_text(raw: Option<&Value>) -> Option<String> {
    static HTML_BREAK_RE: OnceLock<Regex> = OnceLock::new();
    static HTML_TAG_RE: OnceLock<Regex> = OnceLock::new();
    static BASE64_RE: OnceLock<Regex> = OnceLock::new();
    static MULTI_SPACE_RE: OnceLock<Regex> = OnceLock::new();

    let mut text = clean_str(raw)?;
    let b64_re = BASE64_RE.get_or_init(|| Regex::new(r"^[A-Za-z0-9+/=]+$").expect("valid regex"));

    if text.len() >= 12 && text.len().is_multiple_of(4) && b64_re.is_match(&text) {
        if let Ok(decoded_bytes) = BASE64_STANDARD.decode(&text) {
            if let Ok(decoded) = String::from_utf8(decoded_bytes) {
                let trimmed = decoded.trim();
                if !trimmed.is_empty()
                    && trimmed
                        .chars()
                        .all(|ch| (ch as u32) >= 32 || matches!(ch, '\r' | '\n' | '\t'))
                {
                    text = trimmed.to_string();
                }
            }
        }
    }

    let br_re = HTML_BREAK_RE
        .get_or_init(|| Regex::new(r"(?i)<(?:br\s*/?|/p|/div|/li|/tr)>").expect("valid regex"));
    let tag_re = HTML_TAG_RE.get_or_init(|| Regex::new(r"<[^>]+>").expect("valid regex"));
    let space_re = MULTI_SPACE_RE.get_or_init(|| Regex::new(r"[ \t]+").expect("valid regex"));

    let with_breaks = br_re.replace_all(&text, "\n");
    let stripped = tag_re.replace_all(&with_breaks, "");
    let unescaped = html_escape::decode_html_entities(&stripped).to_string();

    let lines: Vec<String> = unescaped
        .lines()
        .map(|line| space_re.replace_all(line, " ").trim().to_string())
        .filter(|line| !line.is_empty())
        .collect();

    let cleaned = lines.join("\n");
    (!cleaned.is_empty()).then_some(cleaned)
}

pub(crate) fn extract_items(payload: Option<&Value>) -> Vec<Map<String, Value>> {
    let Some(p) = payload else {
        return Vec::new();
    };
    if let Some(arr) = p.get("items").and_then(|v| v.as_array()) {
        return arr.iter().filter_map(|x| x.as_object().cloned()).collect();
    }
    if let Some(arr) = p.as_array() {
        return arr.iter().filter_map(|x| x.as_object().cloned()).collect();
    }
    Vec::new()
}

pub(crate) fn normalize_label(text: &str) -> String {
    static WS_RE: OnceLock<Regex> = OnceLock::new();
    let re = WS_RE.get_or_init(|| Regex::new(r"\s+").expect("valid regex"));
    re.replace_all(text, " ").trim().to_lowercase()
}

pub(crate) fn normalize_period_key(raw: Option<&Value>) -> String {
    let Some(text) = clean_str(raw) else {
        return String::new();
    };
    if text == "-" {
        return String::new();
    }
    let digits: String = text.chars().filter(|ch| ch.is_ascii_digit()).collect();
    if digits.len() == 6 {
        return format!("{digits}00");
    }
    if digits.len() >= 8 {
        return digits[..8].to_string();
    }
    text
}

pub(crate) fn select_latest_period_rows(rows: &[Map<String, Value>]) -> Vec<Map<String, Value>> {
    if rows.is_empty() {
        return Vec::new();
    }
    for key in ["period", "as_of_date", "end_date", "start_date"] {
        let keyed: Vec<(String, &Map<String, Value>)> = rows
            .iter()
            .map(|r| (normalize_period_key(r.get(key)), r))
            .collect();
        if let Some(latest_key) = keyed
            .iter()
            .filter(|(k, _)| !k.is_empty())
            .map(|(k, _)| k.clone())
            .max()
        {
            return keyed
                .into_iter()
                .filter(|(k, _)| k == &latest_key)
                .map(|(_, r)| r.clone())
                .collect();
        }
    }
    rows.to_vec()
}

pub(crate) fn pvd_policy_rank(item: &Map<String, Value>) -> (u8, u8, String) {
    let end_date = clean_str(item.get("sub_policy_end_date"));
    let is_active = match end_date.as_deref() {
        None | Some("-") => 1,
        _ => 0,
    };
    let start_or_incept = clean_str(item.get("sub_policy_inception_date"))
        .or_else(|| clean_str(item.get("sub_policy_start_date")));
    let has_dates = match start_or_incept.as_deref() {
        Some(s) if s != "-" => 1,
        _ => 0,
    };
    let upd_date = clean_str(item.get("last_upd_date"))
        .or_else(|| clean_str(item.get("last_updated")))
        .unwrap_or_default();
    (is_active, has_dates, upd_date)
}

pub(crate) fn build_allocation_items(
    rows: &[Map<String, Value>],
    seq_key: &str,
    name_keys: &[&str],
    ratio_key: &str,
) -> Vec<FactsheetAllocationItem> {
    let mut sorted = rows.to_vec();
    sorted.sort_by_key(|x| parse_int(x.get(seq_key), 99));

    let mut result = Vec::new();
    let mut seen_names = HashSet::new();

    for (idx, row) in sorted.iter().enumerate() {
        let mut name = None;
        for key in name_keys {
            name = clean_str(row.get(*key));
            if name.is_some() {
                break;
            }
        }
        let ratio = parse_float(row.get(ratio_key));
        let (Some(name), Some(ratio)) = (name, ratio) else {
            continue;
        };
        let norm_name = normalize_label(&name);
        if !seen_names.insert(norm_name) {
            continue;
        }
        result.push(FactsheetAllocationItem {
            seq: parse_int(row.get(seq_key), (idx + 1) as i32),
            name,
            ratio,
        });
    }
    result
}

pub(crate) fn build_holding_items(
    rows: &[Map<String, Value>],
    seq_key: &str,
    name_key: &str,
    ratio_key: &str,
    credit_key: Option<&str>,
    isin_key: Option<&str>,
) -> Vec<FactsheetHoldingItem> {
    let mut sorted = rows.to_vec();
    sorted.sort_by_key(|x| parse_int(x.get(seq_key), 99));

    let mut result = Vec::new();
    let mut seen_keys = HashSet::new();

    for (idx, row) in sorted.iter().enumerate() {
        let Some(name) = clean_str(row.get(name_key)) else {
            continue;
        };
        let Some(ratio) = parse_float(row.get(ratio_key)) else {
            continue;
        };
        let isin_val = isin_key.and_then(|k| clean_str(row.get(k)));
        let dedupe_key = (
            normalize_label(&name),
            isin_val.as_deref().unwrap_or("").to_uppercase(),
        );
        if !seen_keys.insert(dedupe_key) {
            continue;
        }
        result.push(FactsheetHoldingItem {
            seq: parse_int(row.get(seq_key), (idx + 1) as i32),
            name,
            ratio,
            credit_rating: credit_key.and_then(|k| clean_str(row.get(k))),
            isin: isin_val,
        });
    }
    result
}

pub fn strip_fund_suffix(symbol: &str) -> String {
    static RE: OnceLock<Regex> = OnceLock::new();
    let re = RE.get_or_init(|| Regex::new(r"(?i)\.(FUND|BKFUND)$").expect("valid regex"));
    re.replace(symbol.trim(), "").trim().to_string()
}

pub fn strip_fund_or_bk_suffix(symbol: &str) -> String {
    static RE: OnceLock<Regex> = OnceLock::new();
    let re = RE.get_or_init(|| Regex::new(r"(?i)\.(FUND|BKFUND|BK)$").expect("valid regex"));
    re.replace(symbol.trim(), "").trim().to_string()
}
