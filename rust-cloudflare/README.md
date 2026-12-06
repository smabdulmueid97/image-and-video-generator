# Image and Video Generator — Rust + Cloudflare Workers

A very light image/video generator website built as a Rust Cloudflare
Worker with a static browser frontend:

- Upload models and unlimited reference images/videos in the browser.
- Set a target duration (up to 4 hours). Generation auto-continues segment
  by segment until the target is reached, with a progress bar and time
  remaining, then merges the segments into one final output.
- The Rust Worker serves a small JSON API; the page itself is served as
  Workers Static Assets from `public/`.

> **Current status:** the Rust Worker, API, and Cloudflare configuration are
> ready and build-verified (cargo test, Wasm check, and worker-build passed).
> `public/index.html` is the current Gemini-style chat interface.

## Project layout

```
Cargo.toml          Rust package (worker 0.9, serde)
src/lib.rs          Worker entrypoint: /api/health, /api/config, /api/plan
src/plan.rs         Segment-planning logic + unit tests (cargo test)
wrangler.toml       Cloudflare Worker + static assets configuration
package.json        npm scripts: dev, deploy, check, test
public/index.html   The generator page (static asset)
```

## API

- `GET /api/health` → `{"status":"ok","service":"image-video-generator","version":"0.1.0"}`
- `GET /api/config` → duration limits the UI uses (max target 14400s = 4h).
- `POST /api/plan` with JSON `{"target_seconds":14400,"segment_seconds":10}`
  → segment count (1440), per-segment durations with the last segment
  trimmed to hit the target exactly, and totals. Invalid input returns a
  `400` JSON error, e.g. a target above 4 hours or a zero segment length.

## Deploy to Cloudflare

Prerequisites:

- Rust (https://rustup.rs) plus the Wasm target:
  `rustup target add wasm32-unknown-unknown`
- Node.js (https://nodejs.org) — Wrangler runs through npm.
- A free Cloudflare account.

Steps:

1. Unzip the project and open a terminal in the project folder.
2. Install the deploy tool: `npm install`
3. Log in to Cloudflare: `npx wrangler login`
4. Deploy: `npm run deploy`

Wrangler runs the Rust build for you (the `[build]` command in
`wrangler.toml` installs and runs `worker-build`), uploads the Worker and
the static page, and prints your `*.workers.dev` URL.

Local development:

- `npm run dev` — local server at http://localhost:8787 with rebuilds.
- `npm run check` — type-check the Rust for the Wasm target.
- `npm test` — run the segment-planning unit tests.

Custom domain: after the first deploy, open the Cloudflare dashboard →
Workers & Pages → `image-video-generator` → Settings → Domains & Routes,
and add your domain. No code change is needed.

Note: dragging files into the Cloudflare dashboard does not build Rust.
Deploy with Wrangler as above, or connect the project through Cloudflare's
Git integration so Cloudflare runs the build on each push.

## Honest limitations

- Generation and merging run in the visitor's browser. Cloudflare Workers
  has no GPU and cannot host or run large uploaded AI models server-side;
  uploaded model and reference files are handled client-side in the page.
- The Rust API is intentionally small (health, config, planning). It does
  not store uploads or run inference.
- Workers free-tier limits apply (requests, CPU time, bundle size). The
  API routes are tiny, and the page is a static asset, so normal use fits
  comfortably, but heavy traffic may need a paid plan.
- A 4-hour final video is assembled in the browser from many segments;
  very long outputs depend on the visitor's device memory and browser.
