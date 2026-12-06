//! Image and Video Generator — Rust Cloudflare Worker.
//!
//! The generator page itself is served as Workers Static Assets from
//! `public/` (see `wrangler.toml`). This Worker only handles the JSON API:
//!
//! - `GET  /api/health` — service status.
//! - `GET  /api/config` — the duration limits the UI uses.
//! - `POST /api/plan`   — segment plan for a target duration.
//!
//! Generation and merging run in the visitor's browser; the Worker has no
//! GPU and does not host or run uploaded AI models server-side.

pub mod plan;

#[cfg(target_arch = "wasm32")]
use plan::{compute_plan, PlanRequest, DEFAULT_SEGMENT_SECONDS, MAX_TARGET_SECONDS, MIN_SEGMENT_SECONDS, MIN_TARGET_SECONDS};
#[cfg(target_arch = "wasm32")]
use serde::Serialize;
#[cfg(target_arch = "wasm32")]
use worker::*;

#[cfg(target_arch = "wasm32")]
#[derive(Serialize)]
struct HealthResponse {
    status: &'static str,
    service: &'static str,
    version: &'static str,
}

#[cfg(target_arch = "wasm32")]
#[derive(Serialize)]
struct ConfigResponse {
    max_target_seconds: u64,
    min_target_seconds: u64,
    min_segment_seconds: u64,
    default_segment_seconds: u64,
    max_segments: u64,
}

#[cfg(target_arch = "wasm32")]
#[derive(Serialize)]
struct ErrorResponse {
    error: String,
}

#[cfg(target_arch = "wasm32")]
fn json_response<T: Serialize>(value: &T, status: u16) -> Result<Response> {
    let mut response = Response::from_json(value)?.with_status(status);
    let headers = response.headers_mut();
    headers.set("Access-Control-Allow-Origin", "*")?;
    headers.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS")?;
    headers.set("Access-Control-Allow-Headers", "Content-Type")?;
    Ok(response)
}

#[cfg(target_arch = "wasm32")]
fn error_response(message: impl Into<String>, status: u16) -> Result<Response> {
    json_response(
        &ErrorResponse {
            error: message.into(),
        },
        status,
    )
}

#[cfg(target_arch = "wasm32")]
#[event(fetch)]
async fn main(mut req: Request, _env: Env, _ctx: Context) -> Result<Response> {
    let path = req.path();
    let method = req.method();

    if matches!(method, Method::Options) {
        let mut response = Response::empty()?.with_status(204);
        let headers = response.headers_mut();
        headers.set("Access-Control-Allow-Origin", "*")?;
        headers.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS")?;
        headers.set("Access-Control-Allow-Headers", "Content-Type")?;
        return Ok(response);
    }

    match (method, path.as_str()) {
        (Method::Get, "/api/health") => json_response(
            &HealthResponse {
                status: "ok",
                service: "image-video-generator",
                version: env!("CARGO_PKG_VERSION"),
            },
            200,
        ),
        (Method::Get, "/api/config") => json_response(
            &ConfigResponse {
                max_target_seconds: MAX_TARGET_SECONDS,
                min_target_seconds: MIN_TARGET_SECONDS,
                min_segment_seconds: MIN_SEGMENT_SECONDS,
                default_segment_seconds: DEFAULT_SEGMENT_SECONDS,
                max_segments: MAX_TARGET_SECONDS / MIN_SEGMENT_SECONDS,
            },
            200,
        ),
        (Method::Post, "/api/plan") => {
            let request: PlanRequest = match req.json().await {
                Ok(request) => request,
                Err(_) => {
                    return error_response(
                        "request body must be JSON like {\"target_seconds\": 14400, \"segment_seconds\": 10}",
                        400,
                    )
                }
            };
            match compute_plan(request) {
                Ok(plan) => json_response(&plan, 200),
                Err(message) => error_response(message, 400),
            }
        }
        (Method::Get, "/api/plan") => {
            error_response("use POST /api/plan with a JSON body", 405)
        }
        _ if path.starts_with("/api/") => error_response("not found", 404),
        _ => error_response(
            "not found: the generator page is served from static assets",
            404,
        ),
    }
}
