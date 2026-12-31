use std::collections::{HashMap, HashSet};

use chrono::{Duration, Utc};
use serde_json::{Map, Value};

use crate::features::portfolio::models::transaction::PriceData;

use super::parsing::{clean_str, parse_float, strip_fund_suffix};
use super::{NavService, SingleFundNavResult};

impl NavService {
    pub(crate) async fn fetch_single_fund_metadata(&self, symbol: &str) -> SingleFundNavResult {
        if let Some(cached) = self
            .cache
            .get::<SingleFundNavResult>(&format!("sec_nav_single_{symbol}"))
        {
            return cached;
        }

        let clean_symbol = strip_fund_suffix(symbol);
        let sym_upper = clean_symbol.to_uppercase();

        let Some(profile) = self.fetch_fund_profile(&clean_symbol, &sym_upper).await else {
            return SingleFundNavResult {
                original_symbol: symbol.to_string(),
                data: PriceData {
                    symbol: symbol.to_string(),
                    name: Some(clean_symbol),
                    name_th: Some(String::new()),
                    price: 0.0,
                    currency: "THB".to_string(),
                },
            };
        };

        let name_en = clean_str(profile.get("proj_name_en")).unwrap_or_default();
        let name_th = clean_str(profile.get("proj_name_th")).unwrap_or_default();
        let fund_name = if !name_en.is_empty() {
            name_en
        } else if !name_th.is_empty() {
            name_th.clone()
        } else {
            clean_symbol
        };

        SingleFundNavResult {
            original_symbol: symbol.to_string(),
            data: PriceData {
                symbol: symbol.to_string(),
                name: Some(fund_name),
                name_th: Some(name_th),
                price: 0.0,
                currency: "THB".to_string(),
            },
        }
    }

    pub async fn fetch_single_fund_nav(&self, symbol: &str) -> SingleFundNavResult {
        let cache_key = format!("sec_nav_single_{symbol}");
        if let Some(cached) = self.cache.get::<SingleFundNavResult>(&cache_key) {
            return cached;
        }

        let this = self.clone();
        let sym_owned = symbol.to_string();
        let sf_key = cache_key.clone();

        let res: Result<SingleFundNavResult, String> = self
            .singleflight
            .execute(&sf_key, move || async move {
                if let Some(c) = this.cache.get::<SingleFundNavResult>(&cache_key) {
                    return Ok(c);
                }

                let clean_symbol = strip_fund_suffix(&sym_owned);
                let sym_upper = clean_symbol.to_uppercase();

                let Some(profile) = this.fetch_fund_profile(&clean_symbol, &sym_upper).await else {
                    return Ok(SingleFundNavResult {
                        original_symbol: sym_owned.clone(),
                        data: PriceData {
                            symbol: sym_owned,
                            name: Some(clean_symbol),
                            name_th: Some(String::new()),
                            price: 0.0,
                            currency: "THB".to_string(),
                        },
                    });
                };

                let Some(proj_id) = clean_str(profile.get("proj_id")) else {
                    return Ok(SingleFundNavResult {
                        original_symbol: sym_owned.clone(),
                        data: PriceData {
                            symbol: sym_owned,
                            name: Some(clean_symbol),
                            name_th: Some(String::new()),
                            price: 0.0,
                            currency: "THB".to_string(),
                        },
                    });
                };

                let name_en = clean_str(profile.get("proj_name_en")).unwrap_or_default();
                let name_th = clean_str(profile.get("proj_name_th")).unwrap_or_default();
                let target_class = clean_str(profile.get("fund_class_name"));
                let fund_name = if !name_en.is_empty() {
                    name_en
                } else if !name_th.is_empty() {
                    name_th.clone()
                } else {
                    clean_symbol.clone()
                };

                let nav_res = this
                    .fetch_fund_nav_data(
                        &sym_owned,
                        &clean_symbol,
                        &sym_upper,
                        &proj_id,
                        &fund_name,
                        &name_th,
                        target_class.as_deref(),
                    )
                    .await;

                if nav_res.data.price > 0.0 {
                    this.cache.set(cache_key, nav_res.clone(), Some(1800.0));
                }
                Ok(nav_res)
            })
            .await;

        res.unwrap_or_else(|_| SingleFundNavResult {
            original_symbol: symbol.to_string(),
            data: PriceData {
                symbol: symbol.to_string(),
                name: Some(strip_fund_suffix(symbol)),
                name_th: Some(String::new()),
                price: 0.0,
                currency: "THB".to_string(),
            },
        })
    }

    pub async fn fetch_fund_profile(
        &self,
        clean_symbol: &str,
        sym_upper: &str,
    ) -> Option<Map<String, Value>> {
        let cache_key = format!("sec_profile_{}", clean_symbol.to_uppercase());
        if let Some(cached) = self.cache.get::<Map<String, Value>>(&cache_key) {
            return Some(cached);
        }

        let this = self.clone();
        let clean_owned = clean_symbol.to_string();
        let upper_owned = sym_upper.to_string();
        let sf_key = cache_key.clone();

        let res: Result<Option<Map<String, Value>>, String> = self
            .singleflight
            .execute(&sf_key, move || async move {
                if let Some(c) = this.cache.get::<Map<String, Value>>(&cache_key) {
                    return Ok(Some(c));
                }

                let encoded = urlencoding::encode(&clean_owned);
                let url1 = format!(
                    "{}/general-info/profiles?fund_class_name={}",
                    this.sec_mf_base(),
                    encoded
                );
                let Ok((status1, text1)) = this.sec_get(&url1).await else {
                    return Ok(None);
                };
                if !(200..300).contains(&status1) && status1 != 204 {
                    return Ok(None);
                }

                let class_items = if status1 != 204 && !text1.trim().is_empty() {
                    let parsed = serde_json::from_str::<Value>(&text1).ok();
                    Self::extract_items(parsed.as_ref())
                } else {
                    Vec::new()
                };

                for item in class_items {
                    let fcn = clean_str(item.get("fund_class_name"))
                        .unwrap_or_default()
                        .to_uppercase();
                    let pan = clean_str(item.get("proj_abbr_name"))
                        .unwrap_or_default()
                        .to_uppercase();
                    if fcn == upper_owned || pan == upper_owned {
                        this.cache.set(cache_key, item.clone(), Some(86400.0));
                        return Ok(Some(item));
                    }
                }

                let url2 = format!(
                    "{}/general-info/profiles?project_info={}",
                    this.sec_mf_base(),
                    encoded
                );
                let Ok((status2, text2)) = this.sec_get(&url2).await else {
                    return Ok(None);
                };
                if !(200..300).contains(&status2) && status2 != 204 {
                    return Ok(None);
                }
                let proj_items = if status2 != 204 && !text2.trim().is_empty() {
                    let parsed = serde_json::from_str::<Value>(&text2).ok();
                    Self::extract_items(parsed.as_ref())
                } else {
                    Vec::new()
                };

                if proj_items.is_empty() {
                    return Ok(None);
                }

                let matched = proj_items
                    .iter()
                    .find(|i| {
                        clean_str(i.get("proj_abbr_name"))
                            .unwrap_or_default()
                            .to_uppercase()
                            == upper_owned
                            && clean_str(i.get("fund_class_name")).as_deref() == Some("main")
                    })
                    .or_else(|| {
                        proj_items.iter().find(|i| {
                            clean_str(i.get("fund_class_name"))
                                .unwrap_or_default()
                                .to_uppercase()
                                == upper_owned
                        })
                    })
                    .or_else(|| {
                        proj_items.iter().find(|i| {
                            clean_str(i.get("proj_abbr_name"))
                                .unwrap_or_default()
                                .to_uppercase()
                                == upper_owned
                        })
                    })
                    .unwrap_or(&proj_items[0])
                    .clone();

                this.cache.set(cache_key, matched.clone(), Some(86400.0));
                Ok(Some(matched))
            })
            .await;

        res.ok().flatten()
    }

    #[allow(clippy::too_many_arguments)]
    pub async fn fetch_fund_nav_data(
        &self,
        symbol: &str,
        clean_symbol: &str,
        sym_upper: &str,
        proj_id: &str,
        fund_name: &str,
        name_th: &str,
        target_class: Option<&str>,
    ) -> SingleFundNavResult {
        let end = Utc::now().date_naive();
        let start = end - Duration::days(30);
        let url = format!(
            "{}/daily-info/nav?proj_id={}&start_nav_date={}&end_nav_date={}",
            self.sec_mf_base(),
            urlencoding::encode(proj_id),
            start.format("%Y-%m-%d"),
            end.format("%Y-%m-%d")
        );

        let fallback = || SingleFundNavResult {
            original_symbol: symbol.to_string(),
            data: PriceData {
                symbol: symbol.to_string(),
                name: Some(fund_name.to_string()),
                name_th: Some(name_th.to_string()),
                price: 0.0,
                currency: "THB".to_string(),
            },
        };

        let Ok((status, text)) = self.sec_get(&url).await else {
            return fallback();
        };
        if !(200..300).contains(&status) || text.trim().is_empty() {
            return fallback();
        }
        let Ok(raw_val) = serde_json::from_str::<Value>(&text) else {
            return fallback();
        };
        let data = Self::extract_items(Some(&raw_val));
        if data.is_empty() {
            return fallback();
        }

        let target_upper = target_class.unwrap_or(clean_symbol).to_uppercase();
        let mut filtered: Vec<Map<String, Value>> = data
            .iter()
            .filter(|d| {
                clean_str(d.get("fund_class_name"))
                    .unwrap_or_default()
                    .to_uppercase()
                    == target_upper
            })
            .cloned()
            .collect();

        if filtered.is_empty() && target_class != Some("main") {
            filtered = data
                .iter()
                .filter(|d| {
                    clean_str(d.get("fund_class_name"))
                        .unwrap_or_default()
                        .to_uppercase()
                        == sym_upper
                })
                .cloned()
                .collect();
        }
        if filtered.is_empty() {
            filtered = data
                .iter()
                .filter(|d| clean_str(d.get("fund_class_name")).as_deref() == Some("main"))
                .cloned()
                .collect();
        }
        if filtered.is_empty() {
            filtered = data;
        }

        filtered.sort_by(|a, b| {
            let da = clean_str(a.get("nav_date")).unwrap_or_default();
            let db = clean_str(b.get("nav_date")).unwrap_or_default();
            db.cmp(&da)
        });

        let nav = filtered
            .first()
            .and_then(|latest| parse_float(latest.get("last_val")))
            .unwrap_or(0.0);

        SingleFundNavResult {
            original_symbol: symbol.to_string(),
            data: PriceData {
                symbol: symbol.to_string(),
                name: Some(fund_name.to_string()),
                name_th: Some(name_th.to_string()),
                price: nav,
                currency: "THB".to_string(),
            },
        }
    }

    pub async fn fetch_fund_dividend_history(&self, symbol: &str) -> Vec<Map<String, Value>> {
        let cache_key = format!("sec_div_{symbol}");
        if let Some(cached) = self.cache.get::<Vec<Map<String, Value>>>(&cache_key) {
            return cached;
        }

        let this = self.clone();
        let sym_owned = symbol.to_string();
        let sf_key = cache_key.clone();

        let res: Result<Vec<Map<String, Value>>, String> = self
            .singleflight
            .execute(&sf_key, move || async move {
                if let Some(c) = this.cache.get::<Vec<Map<String, Value>>>(&cache_key) {
                    return Ok(c);
                }

                let clean_symbol = strip_fund_suffix(&sym_owned);
                let sym_upper = clean_symbol.to_uppercase();

                let url1 = format!(
                    "{}/daily-info/dividend-history?class_abbr_name={}",
                    this.sec_mf_base(),
                    urlencoding::encode(&clean_symbol)
                );
                if let Ok((200, text1)) = this.sec_get(&url1).await {
                    if let Ok(val1) = serde_json::from_str::<Value>(&text1) {
                        let items = Self::extract_items(Some(&val1));
                        if !items.is_empty() {
                            this.cache.set(cache_key, items.clone(), Some(3600.0));
                            return Ok(items);
                        }
                    }
                }

                if let Some(profile) = this.fetch_fund_profile(&clean_symbol, &sym_upper).await {
                    if let Some(proj_id) = clean_str(profile.get("proj_id")) {
                        let url2 = format!(
                            "{}/daily-info/dividend-history?proj_id={}",
                            this.sec_mf_base(),
                            urlencoding::encode(&proj_id)
                        );
                        if let Ok((200, text2)) = this.sec_get(&url2).await {
                            if let Ok(val2) = serde_json::from_str::<Value>(&text2) {
                                let items2 = Self::extract_items(Some(&val2));
                                let filtered: Vec<Map<String, Value>> = items2
                                    .iter()
                                    .filter(|i| {
                                        clean_str(i.get("class_abbr_name"))
                                            .or_else(|| clean_str(i.get("fund_class_name")))
                                            .unwrap_or_default()
                                            .to_uppercase()
                                            == sym_upper
                                    })
                                    .cloned()
                                    .collect();
                                let final_res = if filtered.is_empty() {
                                    items2
                                } else {
                                    filtered
                                };
                                this.cache.set(cache_key, final_res.clone(), Some(3600.0));
                                return Ok(final_res);
                            }
                        }
                    }
                }

                // Negative-cache empty dividend history so non-dividend funds don't re-hit 2-4 SEC endpoints per refresh.
                this.cache
                    .set(cache_key, Vec::<Map<String, Value>>::new(), Some(600.0));
                Ok(Vec::new())
            })
            .await;

        res.unwrap_or_default()
    }

    pub async fn fetch_all_fund_dividends(
        &self,
        symbols: &[String],
    ) -> HashMap<String, Vec<Map<String, Value>>> {
        let unique: Vec<String> = symbols
            .iter()
            .cloned()
            .collect::<HashSet<_>>()
            .into_iter()
            .collect();
        if unique.is_empty() {
            return HashMap::new();
        }

        let mut handles = Vec::with_capacity(unique.len());
        for sym in unique {
            let svc = self.clone();
            handles.push(tokio::spawn(async move {
                let hist = svc.fetch_fund_dividend_history(&sym).await;
                (sym, hist)
            }));
        }

        let mut out = HashMap::new();
        for handle in handles {
            if let Ok((sym, hist)) = handle.await {
                out.insert(sym, hist);
            }
        }
        out
    }
}
