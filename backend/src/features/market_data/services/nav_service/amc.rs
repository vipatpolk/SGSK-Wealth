use serde_json::{Map, Value};

use crate::utils::symbol_icon_utils::{extract_brand_tokens, extract_domain_candidates};

use super::parsing::{clean_str, strip_fund_or_bk_suffix};
use super::{FundAmcDetails, NavService};

impl NavService {
    pub async fn fetch_mf_amcs(&self) -> Vec<Map<String, Value>> {
        let cache_key = "sec_mf_amcs_directory".to_string();
        if let Some(cached) = self.cache.get::<Vec<Map<String, Value>>>(&cache_key) {
            return cached;
        }

        let this = self.clone();
        let ck = cache_key.clone();
        let res: Result<Vec<Map<String, Value>>, String> = self
            .singleflight
            .execute(&cache_key, move || async move {
                if let Some(c) = this.cache.get::<Vec<Map<String, Value>>>(&ck) {
                    return Ok(c);
                }
                let mut items = Vec::new();
                let mut cursor: Option<String> = None;
                let base_url = format!("{}/general-info/amcs", this.sec_mf_base());

                loop {
                    let payload = if let Some(c) = cursor.as_deref() {
                        this.fetch_sec_json(&base_url, &[("cursor", c)]).await
                    } else {
                        this.fetch_sec_json(&base_url, &[]).await
                    };
                    let batch = Self::extract_items(payload.as_ref());
                    if batch.is_empty() {
                        break;
                    }
                    items.extend(batch);
                    let next_cursor = payload
                        .as_ref()
                        .and_then(|p| clean_str(p.get("next_cursor")));
                    match next_cursor {
                        Some(nc) if cursor.as_deref() != Some(nc.as_str()) => cursor = Some(nc),
                        _ => break,
                    }
                }

                if !items.is_empty() {
                    this.cache.set(ck, items.clone(), Some(86400.0));
                }
                Ok(items)
            })
            .await;

        res.unwrap_or_default()
    }

    pub async fn fetch_pvd_amcs(&self) -> Vec<Map<String, Value>> {
        let cache_key = "sec_pvd_amcs_directory".to_string();
        if let Some(cached) = self.cache.get::<Vec<Map<String, Value>>>(&cache_key) {
            return cached;
        }

        let this = self.clone();
        let ck = cache_key.clone();
        let res: Result<Vec<Map<String, Value>>, String> = self
            .singleflight
            .execute(&cache_key, move || async move {
                if let Some(c) = this.cache.get::<Vec<Map<String, Value>>>(&ck) {
                    return Ok(c);
                }
                let url = format!("{}/factsheet/amc", this.sec_pvd_base());
                let payload = this.fetch_sec_json(&url, &[]).await;
                let items = Self::extract_items(payload.as_ref());
                if !items.is_empty() {
                    this.cache.set(ck, items.clone(), Some(86400.0));
                }
                Ok(items)
            })
            .await;

        res.unwrap_or_default()
    }

    async fn fetch_host_from_proj_id(&self, proj_id: &str) -> Option<String> {
        let url = format!("{}/factsheet/urls", self.sec_mf_base());
        let payload = self.fetch_sec_json(&url, &[("proj_id", proj_id)]).await;
        for item in Self::extract_items(payload.as_ref()) {
            let raw_url =
                clean_str(item.get("amc_url_factsheet")).or_else(|| clean_str(item.get("amc_url")));
            let candidates = extract_domain_candidates(raw_url.as_deref());
            if let Some(first) = candidates.into_iter().next() {
                return Some(first);
            }
        }
        None
    }

    async fn fetch_host_from_company_info(&self, amc_id: &str) -> Option<String> {
        let url = format!("{}/general-info/profiles", self.sec_mf_base());
        let payload = self
            .fetch_sec_json(
                &url,
                &[
                    ("company_info", amc_id),
                    ("fund_status", "Registered"),
                    ("page_size", "5"),
                ],
            )
            .await;
        for proj in Self::extract_items(payload.as_ref()).into_iter().take(5) {
            let Some(pid) = clean_str(proj.get("proj_id")) else {
                continue;
            };
            if let Some(host) = self.fetch_host_from_proj_id(&pid).await {
                return Some(host);
            }
        }
        None
    }

    pub async fn resolve_amc_website_host(
        &self,
        amc_id: &str,
        proj_id: Option<&str>,
        amc_name: Option<&str>,
        abbr_name: Option<&str>,
    ) -> Option<String> {
        let clean_id = amc_id.trim();
        if clean_id.is_empty() {
            return None;
        }
        let cache_key = format!("sec_amc_host_{clean_id}");
        if let Some(cached) = self.cache.get::<String>(&cache_key) {
            return (!cached.is_empty()).then_some(cached);
        }

        let this = self.clone();
        let ck = cache_key.clone();
        let clean_id_owned = clean_id.to_string();
        let proj_id_owned = proj_id.map(str::to_string);
        let amc_name_owned = amc_name.map(str::to_string);
        let abbr_name_owned = abbr_name.map(str::to_string);

        let res: Result<Option<String>, String> = self
            .singleflight
            .execute(&cache_key, move || async move {
                if let Some(c) = this.cache.get::<String>(&ck) {
                    return Ok((!c.is_empty()).then_some(c));
                }

                let mut host: Option<String> = None;
                if let Some(pid) = proj_id_owned.as_deref() {
                    host = this.fetch_host_from_proj_id(pid).await;
                }
                if host.is_none() {
                    host = this.fetch_host_from_company_info(&clean_id_owned).await;
                }
                if host.is_none() && (amc_name_owned.is_some() || abbr_name_owned.is_some()) {
                    let hint = amc_name_owned.as_deref().or(abbr_name_owned.as_deref());
                    let brand_tokens = extract_brand_tokens(hint);
                    let abbr_upper: String = abbr_name_owned
                        .as_deref()
                        .unwrap_or("")
                        .to_uppercase()
                        .chars()
                        .filter(|c| c.is_ascii_alphanumeric())
                        .collect();

                    if !brand_tokens.is_empty() {
                        let mf_amcs = this.fetch_mf_amcs().await;
                        for row in mf_amcs {
                            let Some(sister_id) = clean_str(row.get("unique_id")) else {
                                continue;
                            };
                            if sister_id == clean_id_owned {
                                continue;
                            }
                            let row_name = clean_str(row.get("comp_name_en")).unwrap_or_default();
                            let sister_tokens = extract_brand_tokens(Some(&row_name));
                            if sister_tokens.is_empty() {
                                continue;
                            }
                            if sister_tokens[0] == brand_tokens[0]
                                || (!abbr_upper.is_empty() && abbr_upper == sister_tokens[0])
                            {
                                host = this.fetch_host_from_company_info(&sister_id).await;
                                if host.is_some() {
                                    break;
                                }
                            }
                        }
                    }
                }

                if let Some(h) = host {
                    this.cache.set(ck, h.clone(), Some(604800.0));
                    return Ok(Some(h));
                }

                this.cache.set(ck, String::new(), Some(3600.0));
                Ok(None)
            })
            .await;

        res.ok().flatten()
    }

    pub async fn resolve_fund_amc_details(
        &self,
        symbol: &str,
        asset_type: &str,
        fund_name: Option<&str>,
    ) -> FundAmcDetails {
        let sym_clean = strip_fund_or_bk_suffix(symbol);
        let sym_upper = sym_clean.to_uppercase();
        let normalized_type = asset_type.trim().to_lowercase();
        let has_sec_access = self.has_sec_access();

        let mut amc_id: Option<String> = None;
        let mut amc_name: Option<String> = None;
        let mut abbr_name: Option<String> = None;
        let mut proj_id: Option<String> = None;

        if normalized_type == "provident-fund" {
            let clean_fund = fund_name.unwrap_or("").trim();
            if !clean_fund.is_empty() {
                if let Some(cached_by_name) = self
                    .cache
                    .get::<String>(&format!("sec_pvd_amc_id_name_{clean_fund}"))
                    .filter(|s| !s.is_empty())
                {
                    amc_id = Some(cached_by_name);
                }
                if let Some(cached_proj) = self
                    .cache
                    .get::<String>(&format!("sec_pvd_proj_id_{clean_fund}"))
                    .filter(|s| !s.is_empty())
                {
                    proj_id = Some(cached_proj);
                }
                if amc_id.is_none() && has_sec_access {
                    proj_id = self.fetch_pvd_proj_id(clean_fund).await;
                    if let Some(pid) = proj_id.as_deref() {
                        if let Some(cached_proj_amc) = self
                            .cache
                            .get::<String>(&format!("sec_pvd_amc_id_proj_{pid}"))
                            .filter(|s| !s.is_empty())
                        {
                            amc_id = Some(cached_proj_amc);
                        }
                    }
                }
                amc_name = Some(clean_fund.to_string());
            } else if !sym_upper.is_empty() {
                if let Some(cached_by_sym) = self
                    .cache
                    .get::<String>(&format!("sec_pvd_symbol_amc_{sym_upper}"))
                    .filter(|s| !s.is_empty())
                {
                    amc_id = Some(cached_by_sym);
                }
            }

            if let Some(aid) = amc_id.as_deref() {
                if has_sec_access {
                    let pvd_amcs = self.fetch_pvd_amcs().await;
                    for row in pvd_amcs {
                        if clean_str(row.get("unique_id")).as_deref() == Some(aid) {
                            abbr_name = clean_str(row.get("abbr_name"));
                            amc_name = clean_str(row.get("name_en"))
                                .or_else(|| clean_str(row.get("name_th")))
                                .or(amc_name);
                            break;
                        }
                    }
                }
            }
        } else {
            if sym_upper.is_empty() {
                return FundAmcDetails::default();
            }
            let mut profile = self
                .cache
                .get::<Map<String, Value>>(&format!("sec_profile_{sym_upper}"));
            if profile.is_none() && has_sec_access {
                profile = self.fetch_fund_profile(&sym_clean, &sym_upper).await;
            }
            if let Some(prof) = profile {
                amc_id = clean_str(prof.get("unique_id"));
                amc_name = clean_str(prof.get("comp_name_en"))
                    .or_else(|| clean_str(prof.get("comp_name_th")));
                proj_id = clean_str(prof.get("proj_id"));
            }
        }

        let Some(aid) = amc_id else {
            return FundAmcDetails::default();
        };

        let mut website_host: Option<String> = None;
        if let Some(cached_host) = self.cache.get::<String>(&format!("sec_amc_host_{aid}")) {
            website_host = (!cached_host.is_empty()).then_some(cached_host);
        } else if has_sec_access {
            let mf_proj_id = if normalized_type != "provident-fund" {
                proj_id.as_deref()
            } else {
                None
            };
            website_host = self
                .resolve_amc_website_host(
                    &aid,
                    mf_proj_id,
                    amc_name.as_deref(),
                    abbr_name.as_deref(),
                )
                .await;
        }

        FundAmcDetails {
            amc_id: Some(aid),
            amc_name,
            abbr_name,
            website_host,
            proj_id,
        }
    }

    pub async fn resolve_fund_amc(
        &self,
        symbol: &str,
        asset_type: &str,
        fund_name: Option<&str>,
    ) -> (Option<String>, Option<String>) {
        let details = self
            .resolve_fund_amc_details(symbol, asset_type, fund_name)
            .await;
        (details.amc_id, details.amc_name)
    }
}
