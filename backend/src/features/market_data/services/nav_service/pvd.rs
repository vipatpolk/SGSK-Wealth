use std::collections::{HashMap, HashSet};

use serde_json::{Map, Value};

use super::parsing::{clean_str, pvd_policy_rank};
use super::NavService;

impl NavService {
    pub(crate) fn filter_pvd_rows(
        items: Vec<Map<String, Value>>,
        policy_info: Option<&Map<String, Value>>,
        sym_upper: &str,
    ) -> Vec<Map<String, Value>> {
        if items.is_empty() {
            return Vec::new();
        }
        let unique_id = policy_info
            .and_then(|p| clean_str(p.get("uniqueSubPolicyId")))
            .unwrap_or_default();
        let policy_id = policy_info
            .and_then(|p| clean_str(p.get("policyId")))
            .unwrap_or_default();
        let sub_policy_name = policy_info
            .and_then(|p| clean_str(p.get("name")))
            .unwrap_or_default();

        let has_uid_field = items
            .iter()
            .any(|x| clean_str(x.get("unique_sub_policy_id")).is_some());
        let has_sub_id_field = items
            .iter()
            .any(|x| clean_str(x.get("sub_policy_id")).is_some());

        if !unique_id.is_empty() && has_uid_field {
            let by_unique: Vec<_> = items
                .iter()
                .filter(|x| {
                    clean_str(x.get("unique_sub_policy_id")).as_deref() == Some(unique_id.as_str())
                })
                .cloned()
                .collect();
            if !by_unique.is_empty() {
                return by_unique;
            }
            if !sym_upper.is_empty() && has_sub_id_field {
                return items
                    .into_iter()
                    .filter(|x| {
                        clean_str(x.get("sub_policy_id"))
                            .unwrap_or_default()
                            .to_uppercase()
                            == sym_upper
                    })
                    .collect();
            }
            return Vec::new();
        }

        if !sym_upper.is_empty() && has_sub_id_field {
            return items
                .into_iter()
                .filter(|x| {
                    clean_str(x.get("sub_policy_id"))
                        .unwrap_or_default()
                        .to_uppercase()
                        == sym_upper
                })
                .collect();
        }

        if !sub_policy_name.is_empty() {
            let by_sub_name: Vec<_> = items
                .iter()
                .filter(|x| {
                    clean_str(x.get("sub_policy_name")).as_deref() == Some(sub_policy_name.as_str())
                })
                .cloned()
                .collect();
            if !by_sub_name.is_empty() {
                return by_sub_name;
            }
        }

        if !policy_id.is_empty() && !has_uid_field && !has_sub_id_field {
            return items
                .into_iter()
                .filter(|x| clean_str(x.get("policy_id")).as_deref() == Some(policy_id.as_str()))
                .collect();
        }

        Vec::new()
    }

    pub async fn fetch_pvd_proj_id(&self, fund_name: &str) -> Option<String> {
        self.fetch_pvd_proj_id_with_amc(fund_name, None).await
    }

    pub async fn fetch_pvd_proj_id_with_amc(
        &self,
        fund_name: &str,
        amc_hint: Option<&str>,
    ) -> Option<String> {
        let clean_name = fund_name.trim().to_string();
        if clean_name.is_empty() {
            return None;
        }
        let clean_amc = amc_hint
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(str::to_string);
        let cache_key = match clean_amc.as_deref() {
            Some(amc) => format!("sec_pvd_proj_id_{clean_name}::{amc}"),
            None => format!("sec_pvd_proj_id_{clean_name}"),
        };
        if let Some(cached) = self.cache.get::<String>(&cache_key) {
            return Some(cached);
        }

        let this = self.clone();
        let sf_key = format!("fetch_{cache_key}");
        let res: Result<Option<String>, String> = self
            .singleflight
            .execute(&sf_key, move || async move {
                if let Some(c) = this.cache.get::<String>(&cache_key) {
                    return Ok(Some(c));
                }

                let mut hint_amc_ids: HashSet<String> = HashSet::new();
                if let Some(hint) = clean_amc.as_deref() {
                    let hint_lower = hint.to_lowercase();
                    for row in this.fetch_pvd_amcs().await {
                        let Some(uid) = clean_str(row.get("unique_id")) else {
                            continue;
                        };
                        let matches_hint = uid.eq_ignore_ascii_case(hint)
                            || clean_str(row.get("abbr_name"))
                                .is_some_and(|s| s.eq_ignore_ascii_case(hint))
                            || clean_str(row.get("name_en"))
                                .is_some_and(|s| s.to_lowercase().contains(&hint_lower))
                            || clean_str(row.get("name_th"))
                                .is_some_and(|s| s.to_lowercase().contains(&hint_lower));
                        if matches_hint {
                            hint_amc_ids.insert(uid);
                        }
                    }
                }

                let url = format!("{}/factsheet/fund", this.sec_pvd_base());
                let body = serde_json::json!({ "FundName": clean_name });
                let mut raw_list: Vec<Value> = Vec::new();
                if let Ok((status, text)) = this.sec_post_json(&url, &body).await {
                    if status != 204 && (200..300).contains(&status) {
                        if let Ok(Value::Array(arr)) = serde_json::from_str::<Value>(&text) {
                            raw_list = arr;
                        }
                    }
                }

                if raw_list.is_empty() && !hint_amc_ids.is_empty() {
                    for uid in &hint_amc_ids {
                        let amc_fund_url =
                            format!("{}/factsheet/{}/fund", this.sec_pvd_base(), uid);
                        if let Ok((status, text)) = this.sec_get(&amc_fund_url).await {
                            if status != 204 && (200..300).contains(&status) {
                                if let Ok(Value::Array(arr)) = serde_json::from_str::<Value>(&text)
                                {
                                    raw_list.extend(arr);
                                }
                            }
                        }
                    }
                }

                let candidates: Vec<&Map<String, Value>> = raw_list
                    .iter()
                    .filter_map(|v| v.as_object())
                    .filter(|obj| clean_str(obj.get("proj_id")).is_some())
                    .collect();
                if candidates.is_empty() {
                    return Ok(None);
                }

                let is_active = |r: &&Map<String, Value>| -> bool {
                    matches!(
                        clean_str(r.get("fund_status")).as_deref(),
                        Some("RG") | Some("SE")
                    )
                };
                let matches_name = |r: &&Map<String, Value>| -> bool {
                    clean_str(r.get("proj_name_th")).as_deref() == Some(clean_name.as_str())
                };
                let matches_amc = |r: &&Map<String, Value>| -> bool {
                    if hint_amc_ids.is_empty() {
                        return false;
                    }
                    clean_str(r.get("unique_id")).is_some_and(|uid| hint_amc_ids.contains(&uid))
                };

                let matched = candidates
                    .iter()
                    .find(|r| is_active(r) && matches_amc(r) && matches_name(r))
                    .or_else(|| candidates.iter().find(|r| is_active(r) && matches_amc(r)))
                    .or_else(|| candidates.iter().find(|r| is_active(r) && matches_name(r)))
                    .or_else(|| candidates.iter().find(|r| is_active(r)))
                    .or_else(|| candidates.iter().find(|r| matches_name(r)))
                    .unwrap_or(&candidates[0]);

                let Some(resolved_proj_id) = clean_str(matched.get("proj_id")) else {
                    return Ok(None);
                };

                if let Some(resolved_fund_name) = clean_str(matched.get("proj_name_th")) {
                    this.cache.set(
                        format!("sec_pvd_fund_name_{resolved_proj_id}"),
                        resolved_fund_name.clone(),
                        Some(86400.0),
                    );
                    if let Some(amc_id) = clean_str(matched.get("unique_id")) {
                        this.cache.set(
                            format!("sec_pvd_amc_id_name_{resolved_fund_name}"),
                            amc_id,
                            Some(86400.0),
                        );
                    }
                }
                if let Some(amc_id) = clean_str(matched.get("unique_id")) {
                    this.cache.set(
                        format!("sec_pvd_amc_id_proj_{resolved_proj_id}"),
                        amc_id.clone(),
                        Some(86400.0),
                    );
                    this.cache.set(
                        format!("sec_pvd_amc_id_name_{clean_name}"),
                        amc_id,
                        Some(86400.0),
                    );
                }

                this.cache
                    .set(cache_key, resolved_proj_id.clone(), Some(86400.0));
                Ok(Some(resolved_proj_id))
            })
            .await;

        res.ok().flatten()
    }

    pub async fn fetch_pvd_policies(
        &self,
        proj_id: Option<&str>,
        fund_name: Option<&str>,
    ) -> HashMap<String, Map<String, Value>> {
        let mut target_proj_id = proj_id
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(str::to_string);
        if target_proj_id.is_none() {
            if let Some(fn_name) = fund_name.filter(|s| !s.trim().is_empty()) {
                target_proj_id = self.fetch_pvd_proj_id(fn_name).await;
            }
        }
        let Some(target_pid) = target_proj_id else {
            return HashMap::new();
        };

        let resolved_fund_name = self
            .cache
            .get::<String>(&format!("sec_pvd_fund_name_{target_pid}"))
            .or_else(|| fund_name.map(str::to_string))
            .unwrap_or_default()
            .trim()
            .to_string();
        let resolved_amc_id = self
            .cache
            .get::<String>(&format!("sec_pvd_amc_id_proj_{target_pid}"))
            .unwrap_or_default()
            .trim()
            .to_string();

        let (amc_name_en, amc_name_th, amc_abbr) = if !resolved_amc_id.is_empty() {
            let pvd_amcs = self.fetch_pvd_amcs().await;
            let matched_amc = pvd_amcs
                .iter()
                .find(|row| clean_str(row.get("unique_id")).as_deref() == Some(&resolved_amc_id));
            (
                matched_amc.and_then(|row| clean_str(row.get("name_en"))),
                matched_amc.and_then(|row| clean_str(row.get("name_th"))),
                matched_amc.and_then(|row| clean_str(row.get("abbr_name"))),
            )
        } else {
            (None, None, None)
        };

        let enrich_map =
            |map: HashMap<String, Map<String, Value>>| -> HashMap<String, Map<String, Value>> {
                if !resolved_amc_id.is_empty() {
                    for sym_key in map.keys() {
                        self.cache.set(
                            format!("sec_pvd_symbol_amc_{sym_key}"),
                            resolved_amc_id.clone(),
                            Some(86400.0),
                        );
                    }
                }
                if resolved_fund_name.is_empty()
                    && resolved_amc_id.is_empty()
                    && amc_name_en.is_none()
                    && amc_name_th.is_none()
                    && amc_abbr.is_none()
                {
                    return map;
                }
                map.into_iter()
                    .map(|(k, mut v)| {
                        if !resolved_fund_name.is_empty() && clean_str(v.get("fundName")).is_none()
                        {
                            v.insert(
                                "fundName".to_string(),
                                Value::String(resolved_fund_name.clone()),
                            );
                        }
                        if !resolved_amc_id.is_empty() && clean_str(v.get("amcId")).is_none() {
                            v.insert("amcId".to_string(), Value::String(resolved_amc_id.clone()));
                        }
                        if let Some(ref en) = amc_name_en {
                            if clean_str(v.get("amcName")).is_none() {
                                v.insert("amcName".to_string(), Value::String(en.clone()));
                            }
                        }
                        if let Some(ref th) = amc_name_th {
                            if clean_str(v.get("amcNameTh")).is_none() {
                                v.insert("amcNameTh".to_string(), Value::String(th.clone()));
                            }
                        }
                        if let Some(ref abbr) = amc_abbr {
                            if clean_str(v.get("amcAbbr")).is_none() {
                                v.insert("amcAbbr".to_string(), Value::String(abbr.clone()));
                            }
                        }
                        (k, v)
                    })
                    .collect()
            };

        let cache_key = format!("sec_pvd_policies_{target_pid}");
        if let Some(cached) = self
            .cache
            .get::<HashMap<String, Map<String, Value>>>(&cache_key)
        {
            return enrich_map(cached);
        }

        let this = self.clone();
        let sf_key = format!("fetch_pvd_policies_{target_pid}");
        let pid_clone = target_pid.clone();
        let fund_clone = resolved_fund_name.clone();
        let amc_clone = resolved_amc_id.clone();

        let fetched: Result<HashMap<String, Map<String, Value>>, String> = self
            .singleflight
            .execute(&sf_key, move || async move {
                if let Some(c) = this
                    .cache
                    .get::<HashMap<String, Map<String, Value>>>(&cache_key)
                {
                    return Ok(c);
                }
                let url = format!("{}/factsheet/{}/policy", this.sec_pvd_base(), pid_clone);
                let Ok((status, text)) = this.sec_get(&url).await else {
                    return Ok(HashMap::new());
                };
                if status == 204 || !(200..300).contains(&status) {
                    return Ok(HashMap::new());
                }
                let Ok(Value::Array(raw_list)) = serde_json::from_str::<Value>(&text) else {
                    return Ok(HashMap::new());
                };

                let mut policy_map: HashMap<String, Map<String, Value>> = HashMap::new();
                let mut best_ranks: HashMap<String, (u8, u8, String)> = HashMap::new();

                for item_val in raw_list {
                    let Some(item) = item_val.as_object() else {
                        continue;
                    };
                    let Some(sub_id) = clean_str(item.get("sub_policy_id")) else {
                        continue;
                    };
                    let key = sub_id.to_uppercase();
                    let rank = pvd_policy_rank(item);
                    if let Some(existing_rank) = best_ranks.get(&key) {
                        if &rank < existing_rank {
                            continue;
                        }
                    }
                    best_ranks.insert(key.clone(), rank);

                    let mut entry = Map::new();
                    entry.insert("subPolicyId".to_string(), Value::String(sub_id));
                    entry.insert(
                        "policyId".to_string(),
                        Value::String(clean_str(item.get("policy_id")).unwrap_or_default()),
                    );
                    entry.insert(
                        "uniqueSubPolicyId".to_string(),
                        Value::String(
                            clean_str(item.get("unique_sub_policy_id")).unwrap_or_default(),
                        ),
                    );
                    entry.insert(
                        "name".to_string(),
                        Value::String(clean_str(item.get("sub_policy_name")).unwrap_or_default()),
                    );
                    entry.insert("fundName".to_string(), Value::String(fund_clone.clone()));
                    entry.insert("amcId".to_string(), Value::String(amc_clone.clone()));
                    entry.insert(
                        "policyName".to_string(),
                        Value::String(clean_str(item.get("policy_name")).unwrap_or_default()),
                    );
                    entry.insert(
                        "aimcType".to_string(),
                        Value::String(clean_str(item.get("aimc_type")).unwrap_or_default()),
                    );
                    entry.insert(
                        "aimcDescription".to_string(),
                        Value::String(clean_str(item.get("aimc_description")).unwrap_or_default()),
                    );
                    entry.insert(
                        "riskLevel".to_string(),
                        Value::String(clean_str(item.get("risk_level")).unwrap_or_default()),
                    );
                    entry.insert(
                        "objective".to_string(),
                        Value::String(clean_str(item.get("objective")).unwrap_or_default()),
                    );
                    entry.insert(
                        "inceptionDate".to_string(),
                        Value::String(
                            clean_str(item.get("sub_policy_inception_date")).unwrap_or_default(),
                        ),
                    );
                    entry.insert(
                        "foreignRiskLevel".to_string(),
                        Value::String(
                            clean_str(item.get("foreign_risk_level")).unwrap_or_default(),
                        ),
                    );

                    if !amc_clone.is_empty() {
                        this.cache.set(
                            format!("sec_pvd_symbol_amc_{key}"),
                            amc_clone.clone(),
                            Some(86400.0),
                        );
                    }
                    policy_map.insert(key, entry);
                }

                this.cache.set(cache_key, policy_map.clone(), Some(86400.0));
                Ok(policy_map)
            })
            .await;

        enrich_map(fetched.unwrap_or_default())
    }
}
