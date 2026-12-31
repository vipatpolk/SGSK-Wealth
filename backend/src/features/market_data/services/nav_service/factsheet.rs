use std::collections::HashMap;

use serde_json::{Map, Value};

use crate::features::market_data::models::factsheet::{
    FactsheetFeeItem, FactsheetPerformanceItem, FactsheetStatistics, FactsheetTradeConditions,
    FundFactsheetResponse,
};
use crate::utils::pvd_constants::{default_pvd_metadata, default_pvd_name};

use super::parsing::{
    build_allocation_items, build_holding_items, clean_str, decode_policy_text, format_fee_rate,
    management_style_desc, parse_float, parse_int, pvd_foreign_risk_desc,
    select_latest_period_rows, strip_fund_or_bk_suffix,
};
use super::NavService;

impl NavService {
    fn filter_by_class(
        items: Vec<Map<String, Value>>,
        target_class: Option<&str>,
        sym_upper: &str,
    ) -> Vec<Map<String, Value>> {
        if items.is_empty() {
            return Vec::new();
        }
        let mut candidates = Vec::new();
        if let Some(tc) = target_class.map(str::trim).filter(|s| !s.is_empty()) {
            candidates.push(tc.to_uppercase());
        }
        let sym_up = sym_upper.to_string();
        if !candidates.contains(&sym_up) {
            candidates.push(sym_up);
        }

        for cand in &candidates {
            let exact: Vec<Map<String, Value>> = items
                .iter()
                .filter(|x| {
                    clean_str(x.get("fund_class_name"))
                        .unwrap_or_default()
                        .to_uppercase()
                        == *cand
                })
                .cloned()
                .collect();
            if !exact.is_empty() {
                return exact;
            }
        }

        let main_rows: Vec<Map<String, Value>> = items
            .iter()
            .filter(|x| {
                let fc = clean_str(x.get("fund_class_name"))
                    .unwrap_or_default()
                    .to_uppercase();
                matches!(fc.as_str(), "MAIN" | "-" | "")
            })
            .cloned()
            .collect();
        if main_rows.is_empty() {
            items
        } else {
            main_rows
        }
    }

    pub async fn fetch_fund_factsheet(
        &self,
        symbol: &str,
        asset_type: &str,
        fund_name: Option<&str>,
    ) -> FundFactsheetResponse {
        let sym_clean = symbol.trim().to_string();
        let normalized_type = if asset_type.trim().is_empty() {
            "mutual-fund".to_string()
        } else {
            asset_type.trim().to_lowercase()
        };
        let fund_key = fund_name.unwrap_or("").trim().to_string();
        let cache_key = format!(
            "factsheet_v1_{}_{}_{}",
            normalized_type,
            sym_clean.to_uppercase(),
            fund_key
        );

        if let Some(cached) = self.cache.get::<FundFactsheetResponse>(&cache_key) {
            return cached;
        }

        let this = self.clone();
        let sf_sym = sym_clean.clone();
        let sf_norm = normalized_type.clone();
        let sf_key = format!(
            "factsheet_{}_{}_{}",
            normalized_type,
            sym_clean.to_uppercase(),
            fund_key
        );

        let res: Result<FundFactsheetResponse, String> = self
            .singleflight
            .execute(&sf_key, move || async move {
                if let Some(c) = this.cache.get::<FundFactsheetResponse>(&cache_key) {
                    return Ok(c);
                }

                let model = if sf_norm == "provident-fund" {
                    let fn_opt = (!fund_key.is_empty()).then_some(fund_key.as_str());
                    this.build_pvd_factsheet(&sf_sym, fn_opt).await
                } else {
                    this.build_mutual_fund_factsheet(&sf_sym).await
                };

                this.cache.set(cache_key, model.clone(), Some(3600.0));
                Ok(model)
            })
            .await;

        res.unwrap_or_else(|_| {
            FundFactsheetResponse::empty(&symbol.to_uppercase(), &sym_clean, &normalized_type)
        })
    }

    async fn build_mutual_fund_factsheet(&self, symbol: &str) -> FundFactsheetResponse {
        let base_symbol = strip_fund_or_bk_suffix(symbol);
        let sym_upper = base_symbol.to_uppercase();
        let profile = self.fetch_fund_profile(&base_symbol, &sym_upper).await;

        let Some(prof) = profile else {
            let mut empty =
                FundFactsheetResponse::empty(&symbol.to_uppercase(), &base_symbol, "mutual-fund");
            empty.fund_name = Some(base_symbol);
            return empty;
        };
        let Some(proj_id) = clean_str(prof.get("proj_id")) else {
            let mut empty =
                FundFactsheetResponse::empty(&symbol.to_uppercase(), &base_symbol, "mutual-fund");
            empty.fund_name = Some(base_symbol);
            return empty;
        };

        let target_class = clean_str(prof.get("fund_class_name"));
        let base = self.sec_mf_base();

        let u_urls = format!("{base}/factsheet/urls");
        let u_risk = format!("{base}/factsheet/risk-spectrum");
        let u_bench = format!("{base}/factsheet/benchmarks");
        let u_div = format!("{base}/factsheet/dividend-policy");
        let u_fees = format!("{base}/factsheet/fees");
        let u_perf = format!("{base}/factsheet/performance");
        let u_stats = format!("{base}/factsheet/statistics");
        let u_alloc = format!("{base}/factsheet/asset-allocation");
        let u_top5 = format!("{base}/factsheet/top5-holdings");
        let u_mins = format!("{base}/factsheet/subscription-redemption-minimums");
        let u_periods = format!("{base}/factsheet/subscription-redemption-periods");
        let q_pid = [("proj_id", proj_id.as_str())];
        let q_pid_latest = [("proj_id", proj_id.as_str()), ("latest", "true")];

        let (
            urls_raw,
            risk_raw,
            bench_raw,
            div_raw,
            fees_raw,
            perf_raw,
            stats_raw,
            alloc_raw,
            top5_raw,
            mins_raw,
            periods_raw,
        ) = tokio::join!(
            self.fetch_sec_json(&u_urls, &q_pid),
            self.fetch_sec_json(&u_risk, &q_pid_latest),
            self.fetch_sec_json(&u_bench, &q_pid_latest),
            self.fetch_sec_json(&u_div, &q_pid_latest),
            self.fetch_sec_json(&u_fees, &q_pid_latest),
            self.fetch_sec_json(&u_perf, &q_pid_latest),
            self.fetch_sec_json(&u_stats, &q_pid_latest),
            self.fetch_sec_json(&u_alloc, &q_pid_latest),
            self.fetch_sec_json(&u_top5, &q_pid_latest),
            self.fetch_sec_json(&u_mins, &q_pid_latest),
            self.fetch_sec_json(&u_periods, &q_pid_latest),
        );

        let tc_ref = target_class.as_deref();
        let url_items =
            Self::filter_by_class(Self::extract_items(urls_raw.as_ref()), tc_ref, &sym_upper);
        let url_row = url_items.into_iter().next().unwrap_or_default();

        let risk_items = Self::extract_items(risk_raw.as_ref());
        let risk_row = risk_items.into_iter().next().unwrap_or_default();

        let mut bench_items = Self::extract_items(bench_raw.as_ref());
        bench_items.sort_by_key(|x| parse_int(x.get("group_seq"), 99));
        let bench_parts: Vec<String> = bench_items
            .iter()
            .filter_map(|x| clean_str(x.get("benchmark")))
            .collect();
        let benchmark_text = (!bench_parts.is_empty()).then(|| bench_parts.join(" + "));
        let benchmark_remark = bench_items.iter().find_map(|b| {
            clean_str(b.get("benchmark_remark")).or_else(|| clean_str(b.get("remark")))
        });

        let div_items =
            Self::filter_by_class(Self::extract_items(div_raw.as_ref()), tc_ref, &sym_upper);
        let div_row = div_items.into_iter().next().unwrap_or_default();

        let fee_items_raw =
            Self::filter_by_class(Self::extract_items(fees_raw.as_ref()), tc_ref, &sym_upper);
        let mut fees = Vec::new();
        for f_row in fee_items_raw {
            let Some(desc) = clean_str(f_row.get("fee_type_desc"))
                .or_else(|| clean_str(f_row.get("fee_other_desc")))
            else {
                continue;
            };
            fees.push(FactsheetFeeItem {
                description: desc,
                ceiling_rate: format_fee_rate(f_row.get("rate")),
                actual_rate: format_fee_rate(f_row.get("actual_value")),
                note: clean_str(f_row.get("fee_other_desc")),
            });
        }

        let perf_items_raw =
            Self::filter_by_class(Self::extract_items(perf_raw.as_ref()), tc_ref, &sym_upper);
        let mut performance = Vec::new();
        for p_row in perf_items_raw {
            let (Some(category), Some(period)) = (
                clean_str(p_row.get("performance_type_desc")),
                clean_str(p_row.get("reference_period")),
            ) else {
                continue;
            };
            let raw_val = p_row
                .get("performance_value")
                .filter(|v| !v.is_null())
                .or_else(|| p_row.get("performance_val"));
            performance.push(FactsheetPerformanceItem {
                category,
                period,
                value: parse_float(raw_val),
            });
        }

        let stats_items =
            Self::filter_by_class(Self::extract_items(stats_raw.as_ref()), tc_ref, &sym_upper);
        let statistics = stats_items.first().map(|s_row| FactsheetStatistics {
            max_drawdown: parse_float(s_row.get("maximum_drawdown")),
            sharpe_ratio: parse_float(s_row.get("sharpe_ratio")),
            tracking_error: parse_float(s_row.get("tracking_error")),
            fx_hedging: clean_str(s_row.get("fx_hedging")),
            turnover_ratio: parse_float(s_row.get("portfolio_turnover_ratio")),
            beta: parse_float(s_row.get("beta")),
            alpha: parse_float(s_row.get("alpha")),
            yield_to_maturity: parse_float(s_row.get("yield_to_maturity")),
            portfolio_duration: clean_str(s_row.get("portfolio_duration_period")),
            recovering_period: clean_str(s_row.get("recovering_period")),
        });

        let alloc_items_raw = select_latest_period_rows(&Self::extract_items(alloc_raw.as_ref()));
        let asset_allocation = build_allocation_items(
            &alloc_items_raw,
            "asset_seq",
            &["asset_name"],
            "asset_ratio",
        );

        let top5_items_raw = select_latest_period_rows(&Self::extract_items(top5_raw.as_ref()));
        let top_holdings = build_holding_items(
            &top5_items_raw,
            "asset_seq",
            "asset_name",
            "asset_ratio",
            None,
            None,
        );

        let min_items =
            Self::filter_by_class(Self::extract_items(mins_raw.as_ref()), tc_ref, &sym_upper);
        let min_row = min_items.into_iter().next().unwrap_or_default();
        let period_items = Self::filter_by_class(
            Self::extract_items(periods_raw.as_ref()),
            tc_ref,
            &sym_upper,
        );

        let mut sub_period: Option<String> = None;
        let mut redempt_period: Option<String> = None;
        let mut settlement_period: Option<String> = None;
        for per_row in period_items {
            let p_type = clean_str(per_row.get("type"))
                .unwrap_or_default()
                .to_lowercase();
            if p_type == "subscription" && sub_period.is_none() {
                sub_period = clean_str(per_row.get("period"));
            } else if p_type == "redemption" {
                if redempt_period.is_none() {
                    redempt_period = clean_str(per_row.get("period"))
                        .or_else(|| clean_str(per_row.get("redemp_period_oth")));
                }
                if settlement_period.is_none() {
                    settlement_period = clean_str(per_row.get("settlement_period"));
                }
            }
        }

        let min_init = parse_float(min_row.get("minimum_sub_ipo"));
        let min_next = parse_float(min_row.get("minimum_sub"));
        let min_red = parse_float(min_row.get("minimum_redempt"));
        let trade_curr = clean_str(min_row.get("minimum_sub_cur"))
            .or_else(|| clean_str(min_row.get("minimum_redempt_cur")));

        let trade_conditions = if min_init.is_some()
            || min_next.is_some()
            || min_red.is_some()
            || sub_period.is_some()
            || redempt_period.is_some()
            || settlement_period.is_some()
        {
            Some(FactsheetTradeConditions {
                minimum_initial_sub: min_init,
                minimum_next_sub: min_next,
                minimum_redempt: min_red,
                currency: trade_curr,
                subscription_period: sub_period,
                redemption_period: redempt_period,
                settlement_period,
            })
        } else {
            None
        };

        let mgmt_code = clean_str(prof.get("management_style"));
        let mgmt_style = mgmt_code.map(|code| {
            management_style_desc(&code)
                .map(str::to_string)
                .unwrap_or(code)
        });
        let raw_div_policy = clean_str(div_row.get("dividend_policy"));

        FundFactsheetResponse {
            symbol: symbol.to_uppercase(),
            display_symbol: base_symbol.clone(),
            asset_type: "mutual-fund".to_string(),
            proj_id: Some(proj_id),
            fund_name: clean_str(prof.get("proj_name_en"))
                .or_else(|| clean_str(prof.get("proj_name_th")))
                .or(Some(base_symbol)),
            fund_name_th: clean_str(prof.get("proj_name_th")),
            amc_name: clean_str(prof.get("comp_name_en"))
                .or_else(|| clean_str(prof.get("comp_name_th"))),
            amc_name_th: clean_str(prof.get("comp_name_th")),
            fund_class_name: if target_class.as_deref() == Some("main") {
                None
            } else {
                target_class
            },
            policy_desc: clean_str(prof.get("policy_desc")),
            investment_policy_desc: decode_policy_text(prof.get("investment_policy_desc")),
            management_style: mgmt_style,
            objective: None,
            aimc_type: None,
            aimc_description: None,
            risk_level: clean_str(risk_row.get("risk_spectrum")),
            risk_description: clean_str(risk_row.get("risk_spectrum_desc")),
            benchmark: benchmark_text,
            benchmark_remark,
            dividend_policy: raw_div_policy,
            inception_date: clean_str(prof.get("regis_date"))
                .or_else(|| clean_str(prof.get("init_date"))),
            pdf_url: clean_str(url_row.get("pdf_factsheet")),
            amc_url: clean_str(url_row.get("amc_url_factsheet")),
            as_of_date: clean_str(url_row.get("as_of_date")),
            feeder_master_fund: clean_str(prof.get("feederfund_master_fund")),
            feeder_country: clean_str(prof.get("feederfund_country")),
            fx_hedging_policy: clean_str(prof.get("exchange_rate_protection_policy")),
            tax_incentive_type: clean_str(prof.get("fund_class_tax_incentive_type")),
            isin_code: clean_str(prof.get("fund_class_isin_code")),
            fees,
            performance,
            statistics,
            asset_allocation,
            top_holdings,
            trade_conditions,
        }
    }

    async fn build_pvd_factsheet(
        &self,
        symbol: &str,
        fund_name: Option<&str>,
    ) -> FundFactsheetResponse {
        let sym_upper = symbol.trim().to_uppercase();
        let effective_fund_name = fund_name
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(str::to_string);
        let default_meta = default_pvd_metadata(&sym_upper);
        let default_name = default_pvd_name(&sym_upper).unwrap_or(sym_upper.as_str());

        let proj_id = if let Some(ref fn_name) = effective_fund_name {
            self.fetch_pvd_proj_id(fn_name).await
        } else {
            None
        };
        let policy_map = if let Some(pid) = proj_id.as_deref() {
            self.fetch_pvd_policies(Some(pid), effective_fund_name.as_deref())
                .await
        } else {
            HashMap::new()
        };
        let policy_info = policy_map.get(&sym_upper);

        let (returns_raw, trail_raw, fees_raw, stats_raw, asset_raw, sec_raw) =
            if let Some(pid) = proj_id.as_deref() {
                let pvd_base = format!("{}/factsheet/{}", self.sec_pvd_base(), pid);
                let u_ret = format!("{pvd_base}/return");
                let u_trail = format!("{pvd_base}/trailreturn");
                let u_fee = format!("{pvd_base}/fee");
                let u_stat = format!("{pvd_base}/statistics");
                let u_asset = format!("{pvd_base}/top5/assettype");
                let u_sec = format!("{pvd_base}/top5/securities");
                tokio::join!(
                    self.fetch_sec_json(&u_ret, &[]),
                    self.fetch_sec_json(&u_trail, &[]),
                    self.fetch_sec_json(&u_fee, &[]),
                    self.fetch_sec_json(&u_stat, &[]),
                    self.fetch_sec_json(&u_asset, &[]),
                    self.fetch_sec_json(&u_sec, &[]),
                )
            } else {
                (None, None, None, None, None, None)
            };

        let mut performance = Vec::new();
        for (cat_label, raw_payload) in [
            ("Calendar / Cumulative Return", returns_raw.as_ref()),
            ("Trailing Return", trail_raw.as_ref()),
        ] {
            let mut rows =
                Self::filter_pvd_rows(Self::extract_items(raw_payload), policy_info, &sym_upper);
            rows.sort_by_key(|x| parse_int(x.get("seq"), 99));
            for row in rows {
                let Some(period) = clean_str(row.get("return_year")) else {
                    continue;
                };
                performance.push(FactsheetPerformanceItem {
                    category: cat_label.to_string(),
                    period,
                    value: parse_float(row.get("return_rate")),
                });
            }
        }

        let mut fee_rows = Self::filter_pvd_rows(
            Self::extract_items(fees_raw.as_ref()),
            policy_info,
            &sym_upper,
        );
        fee_rows.sort_by_key(|x| parse_int(x.get("seq"), 99));
        let mut fees = Vec::new();
        for f_row in fee_rows {
            let Some(desc) = clean_str(f_row.get("fee_type_desc")) else {
                continue;
            };
            let rate_str = format_fee_rate(f_row.get("fee_rate"));
            let is_ceiling = desc == "TotalFeeMax";
            fees.push(FactsheetFeeItem {
                description: desc,
                ceiling_rate: if is_ceiling { rate_str.clone() } else { None },
                actual_rate: if is_ceiling { None } else { rate_str },
                note: None,
            });
        }

        let stat_rows = select_latest_period_rows(&Self::filter_pvd_rows(
            Self::extract_items(stats_raw.as_ref()),
            policy_info,
            &sym_upper,
        ));
        let mut stats_as_of = None;
        let statistics = stat_rows.first().map(|s_row| {
            stats_as_of = clean_str(s_row.get("period"));
            let ytm_val = s_row
                .get("yield_to_maturity")
                .filter(|v| !v.is_null())
                .or_else(|| s_row.get("yeild_to_maturity"));
            FactsheetStatistics {
                max_drawdown: parse_float(s_row.get("max_drawdown")),
                sharpe_ratio: parse_float(s_row.get("sharpe_ratio")),
                tracking_error: parse_float(s_row.get("tracking_error")),
                fx_hedging: clean_str(s_row.get("fx_hedging")),
                turnover_ratio: parse_float(s_row.get("port_turnover")),
                beta: parse_float(s_row.get("beta")),
                alpha: parse_float(s_row.get("alpha")),
                yield_to_maturity: parse_float(ytm_val),
                portfolio_duration: clean_str(s_row.get("port_duration")),
                recovering_period: clean_str(s_row.get("recovering_period")),
            }
        });

        let asset_rows = select_latest_period_rows(&Self::filter_pvd_rows(
            Self::extract_items(asset_raw.as_ref()),
            policy_info,
            &sym_upper,
        ));
        let asset_allocation = build_allocation_items(
            &asset_rows,
            "asset_allocation_seq",
            &["asset_allocation", "assetliab_name_th"],
            "asset_ratio",
        );

        let sec_rows = select_latest_period_rows(&Self::filter_pvd_rows(
            Self::extract_items(sec_raw.as_ref()),
            policy_info,
            &sym_upper,
        ));
        let top_holdings = build_holding_items(
            &sec_rows,
            "secur_seq",
            "secur_name",
            "secur_invest_size",
            Some("secur_credit_rating"),
            Some("secur_isin_code"),
        );

        let fallback_period = asset_rows
            .first()
            .and_then(|r| clean_str(r.get("period")))
            .or_else(|| sec_rows.first().and_then(|r| clean_str(r.get("period"))));

        let sub_policy_name = policy_info
            .and_then(|p| clean_str(p.get("name")))
            .unwrap_or_else(|| default_name.to_string());
        let foreign_code = policy_info.and_then(|p| clean_str(p.get("foreignRiskLevel")));
        let master_fund_name = policy_info
            .and_then(|p| clean_str(p.get("fundName")))
            .or(effective_fund_name);
        let mut resolved_amc_en = policy_info.and_then(|p| clean_str(p.get("amcName")));
        let mut resolved_amc_th = policy_info.and_then(|p| clean_str(p.get("amcNameTh")));
        if resolved_amc_en.is_none() && resolved_amc_th.is_none() {
            if let Some(pid) = proj_id.as_deref() {
                if let Some(aid) = self
                    .cache
                    .get::<String>(&format!("sec_pvd_amc_id_proj_{pid}"))
                    .filter(|s| !s.is_empty())
                {
                    let pvd_amcs = self.fetch_pvd_amcs().await;
                    if let Some(row) = pvd_amcs
                        .iter()
                        .find(|r| clean_str(r.get("unique_id")).as_deref() == Some(aid.as_str()))
                    {
                        resolved_amc_en = clean_str(row.get("name_en"));
                        resolved_amc_th = clean_str(row.get("name_th"));
                    }
                }
            }
        }
        let resolved_amc_en = resolved_amc_en.or_else(|| master_fund_name.clone());
        let resolved_amc_th = resolved_amc_th
            .or_else(|| resolved_amc_en.clone())
            .or_else(|| master_fund_name.clone());
        let fund_class_name = master_fund_name.filter(|mf| {
            resolved_amc_en.as_deref() != Some(mf.as_str())
                && resolved_amc_th.as_deref() != Some(mf.as_str())
        });

        FundFactsheetResponse {
            symbol: sym_upper.clone(),
            display_symbol: sym_upper,
            asset_type: "provident-fund".to_string(),
            proj_id,
            fund_name: Some(sub_policy_name.clone()),
            fund_name_th: Some(sub_policy_name),
            amc_name: resolved_amc_en,
            amc_name_th: resolved_amc_th,
            fund_class_name,
            policy_desc: policy_info
                .and_then(|p| clean_str(p.get("policyName")))
                .or_else(|| default_meta.map(|m| m.policy_name.to_string())),
            investment_policy_desc: None,
            management_style: None,
            objective: policy_info
                .and_then(|p| clean_str(p.get("objective")))
                .or_else(|| default_meta.map(|m| m.objective.to_string())),
            aimc_type: policy_info
                .and_then(|p| clean_str(p.get("aimcType")))
                .or_else(|| default_meta.map(|m| m.aimc_type.to_string())),
            aimc_description: policy_info
                .and_then(|p| clean_str(p.get("aimcDescription")))
                .or_else(|| default_meta.map(|m| m.aimc_description.to_string())),
            risk_level: policy_info
                .and_then(|p| clean_str(p.get("riskLevel")))
                .or_else(|| default_meta.map(|m| m.risk_level.to_string())),
            risk_description: None,
            benchmark: None,
            benchmark_remark: None,
            dividend_policy: None,
            inception_date: policy_info.and_then(|p| clean_str(p.get("inceptionDate"))),
            pdf_url: None,
            amc_url: None,
            as_of_date: stats_as_of.or(fallback_period),
            feeder_master_fund: None,
            feeder_country: None,
            fx_hedging_policy: foreign_code.map(|code| {
                pvd_foreign_risk_desc(&code)
                    .map(str::to_string)
                    .unwrap_or(code)
            }),
            tax_incentive_type: None,
            isin_code: None,
            fees,
            performance,
            statistics,
            asset_allocation,
            top_holdings,
            trade_conditions: None,
        }
    }
}
