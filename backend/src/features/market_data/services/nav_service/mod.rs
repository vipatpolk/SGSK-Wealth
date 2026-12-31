use std::collections::{HashMap, HashSet};
use std::sync::Arc;

use serde_json::{Map, Value};
use tokio::sync::Semaphore;

use crate::config::settings::{Settings, DEFAULT_SEC_MF_BASE_URL, DEFAULT_SEC_PVD_BASE_URL};
use crate::features::portfolio::models::transaction::PriceData;
use crate::utils::cache::{AsyncSingleflight, TTLCache};
use crate::utils::http_client::HttpResources;

pub mod amc;
pub mod factsheet;
pub mod mutual_fund;
pub mod parsing;
pub mod pvd;

pub use parsing::{
    clean_str, decode_policy_text, format_fee_rate, parse_float, parse_int,
    strip_fund_or_bk_suffix, strip_fund_suffix,
};

const MAX_CONCURRENT_SEC: usize = 6;

#[derive(Debug, Clone, Default)]
pub struct FundAmcDetails {
    pub amc_id: Option<String>,
    pub amc_name: Option<String>,
    pub abbr_name: Option<String>,
    pub website_host: Option<String>,
    pub proj_id: Option<String>,
}

#[derive(Debug, Clone)]
pub struct SingleFundNavResult {
    pub original_symbol: String,
    pub data: PriceData,
}

#[derive(Clone)]
pub struct NavService {
    pub(crate) settings: Arc<Settings>,
    pub(crate) http: Arc<HttpResources>,
    pub(crate) cache: Arc<TTLCache>,
    pub(crate) singleflight: Arc<AsyncSingleflight>,
}

impl NavService {
    pub fn new(
        settings: Arc<Settings>,
        http: Arc<HttpResources>,
        cache: Arc<TTLCache>,
        singleflight: Arc<AsyncSingleflight>,
    ) -> Self {
        Self {
            settings,
            http,
            cache,
            singleflight,
        }
    }

    pub(crate) fn sec_mf_base(&self) -> &str {
        self.settings.sec_mf_base_url.trim_end_matches('/')
    }

    pub(crate) fn sec_pvd_base(&self) -> &str {
        self.settings.sec_pvd_base_url.trim_end_matches('/')
    }

    pub(crate) fn has_sec_access(&self) -> bool {
        !self.settings.sec_subscription_key.trim().is_empty()
            || self.sec_mf_base() != DEFAULT_SEC_MF_BASE_URL
            || self.sec_pvd_base() != DEFAULT_SEC_PVD_BASE_URL
    }

    pub(crate) async fn sec_get(&self, url: &str) -> Result<(u16, String), String> {
        let _permit = self
            .http
            .sec_sem
            .acquire()
            .await
            .map_err(|e| e.to_string())?;
        let resp = self
            .http
            .client
            .get(url)
            .header(
                "Ocp-Apim-Subscription-Key",
                self.settings.sec_subscription_key.as_str(),
            )
            .header("Accept", "application/json")
            .timeout(std::time::Duration::from_secs(8))
            .send()
            .await
            .map_err(|e| e.to_string())?;
        let status = resp.status().as_u16();
        let text = resp.text().await.unwrap_or_default();
        Ok((status, text))
    }

    pub(crate) async fn sec_post_json(
        &self,
        url: &str,
        body: &Value,
    ) -> Result<(u16, String), String> {
        let _permit = self
            .http
            .sec_sem
            .acquire()
            .await
            .map_err(|e| e.to_string())?;
        let resp = self
            .http
            .client
            .post(url)
            .header(
                "Ocp-Apim-Subscription-Key",
                self.settings.sec_subscription_key.as_str(),
            )
            .header("Accept", "application/json")
            .json(body)
            .timeout(std::time::Duration::from_secs(8))
            .send()
            .await
            .map_err(|e| e.to_string())?;
        let status = resp.status().as_u16();
        let text = resp.text().await.unwrap_or_default();
        Ok((status, text))
    }

    pub(crate) async fn fetch_sec_json(&self, url: &str, params: &[(&str, &str)]) -> Option<Value> {
        let target_url = if params.is_empty() {
            url.to_string()
        } else {
            let qs: Vec<String> = params
                .iter()
                .map(|(k, v)| format!("{}={}", urlencoding::encode(k), urlencoding::encode(v)))
                .collect();
            format!("{url}?{}", qs.join("&"))
        };

        let (status, text) = self.sec_get(&target_url).await.ok()?;
        if status == 204 || text.trim().is_empty() || !(200..300).contains(&status) {
            return None;
        }
        serde_json::from_str::<Value>(&text).ok()
    }

    pub fn extract_items(payload: Option<&Value>) -> Vec<Map<String, Value>> {
        parsing::extract_items(payload)
    }

    pub async fn fetch_fund_navs(&self, symbols: &[String]) -> HashMap<String, PriceData> {
        let unique: Vec<String> = symbols
            .iter()
            .cloned()
            .collect::<HashSet<_>>()
            .into_iter()
            .collect();
        if unique.is_empty() {
            return HashMap::new();
        }

        let sem = Arc::new(Semaphore::new(MAX_CONCURRENT_SEC));
        let mut handles = Vec::with_capacity(unique.len());
        for sym in unique {
            let svc = self.clone();
            let sem_clone = Arc::clone(&sem);
            handles.push(tokio::spawn(async move {
                let _permit = sem_clone.acquire_owned().await.ok();
                svc.fetch_single_fund_nav(&sym).await
            }));
        }

        let mut price_map = HashMap::new();
        for handle in handles {
            if let Ok(r) = handle.await {
                let has_name_diff =
                    r.data.name.as_deref().is_some_and(|n| {
                        !n.is_empty() && n != r.original_symbol && n != r.data.symbol
                    });
                if r.data.price > 0.0 || has_name_diff {
                    price_map.insert(r.original_symbol, r.data);
                }
            }
        }
        price_map
    }

    pub async fn fetch_fund_metadata_only(&self, symbols: &[String]) -> HashMap<String, PriceData> {
        let unique: Vec<String> = symbols
            .iter()
            .cloned()
            .collect::<HashSet<_>>()
            .into_iter()
            .collect();
        if unique.is_empty() {
            return HashMap::new();
        }

        let sem = Arc::new(Semaphore::new(MAX_CONCURRENT_SEC));
        let mut handles = Vec::with_capacity(unique.len());
        for sym in unique {
            let svc = self.clone();
            let sem_clone = Arc::clone(&sem);
            handles.push(tokio::spawn(async move {
                let _permit = sem_clone.acquire_owned().await.ok();
                svc.fetch_single_fund_metadata(&sym).await
            }));
        }

        let mut price_map = HashMap::new();
        for handle in handles {
            if let Ok(r) = handle.await {
                let has_name_diff =
                    r.data.name.as_deref().is_some_and(|n| {
                        !n.is_empty() && n != r.original_symbol && n != r.data.symbol
                    });
                if r.data.price > 0.0 || has_name_diff {
                    price_map.insert(r.original_symbol, r.data);
                }
            }
        }
        price_map
    }
}
