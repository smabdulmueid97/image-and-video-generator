**🚀 Try the live demo — [See it in action](https://smabdulmueid97.github.io/image-and-video-generator/)**

![Live](https://img.shields.io/badge/Live-GitHub_Pages-222222?style=flat-square&logo=githubpages&logoColor=white) ![License: MIT](https://img.shields.io/github/license/smabdulmueid97/image-and-video-generator?style=flat-square) ![Android APK](https://img.shields.io/badge/Android-APK-3DDC84?style=flat-square&logo=android&logoColor=white) ![Stars](https://img.shields.io/github/stars/smabdulmueid97/image-and-video-generator?style=flat-square)

# image-and-video-generator

A light, chat-first generator that turns plain words into **pictures, videos, and music** — with an Android APK and a Rust + Cloudflare Workers setup.

Chat with it like Gemini: ask for a picture, a video, or a song, and it generates inside the chat. Long videos auto-continue segment by segment until your target length, then merge into one final download.

🔗 **Live: https://smabdulmueid97.github.io/image-and-video-generator/**

Try it • Use it • Features • Status • Layout

---

```mermaid
flowchart LR

    A[You chat] --> B[Picture / Video / Music]
    B --> C[Progress + time remaining]
    C --> D[Merged final download]

```

## 🚀 Try it

- **Web:** open the live link above, or open `index.html` in any browser.
- **Android:** download [`apk/ImageVideoGenerator.apk`](apk/ImageVideoGenerator.apk) and install it (Android 7+; allow installs from your browser/files app if asked).
- **Cloudflare (Rust):** see [`rust-cloudflare/README.md`](rust-cloudflare/README.md) — `npm install`, `npx wrangler login`, `npm run deploy`.

## 💬 Use it

```
make a picture of a cat in space
create a 30 second video of ocean waves
make a 4 hour video of a forest
make a chill song
```

- Upload models and unlimited reference images/videos from Settings and the + button.
- Set a target length (up to 4 hours); generation auto-continues by segment with a progress bar and time remaining, then merges into one WebM.
- Pictures download as PNG, music as WAV.
- **Girlfriend Mode** (Settings): set up a full-body companion — name, female or male, personality, colors — who stays present in the chat with changing feelings and random little actions. Type or tap to speak, and optionally use the companion in every picture and video.
- Dark mode only. Write in any language and it replies in that language.
- Memory has a Clear option, and deleting a message removes it from memory too.

## 📏 Output specs

| Type | Output | Notes |
| --- | --- | --- |
| Picture | PNG | Generated in the chat, downloadable |
| Video | WebM | Segment-by-segment auto-continue, merged final file, target up to 4 h |
| Music | WAV | Plays in the chat, downloadable |
| Android | APK | WebView app with file uploads and downloads |
| Cloudflare | Rust Worker | JSON API + static page, deploy with Wrangler |

## 🛑 Status & limits

- Generation currently runs in the browser. Uploaded model files are listed by name/size — **model weights are not executed yet**. Running real models (browser ONNX, a GPU/API backend, or Cloudflare Workers AI) is the next step.
- Chat memory has no cap while the page is open, but it resets on reload in this web version.
- One generation runs at a time; pictures are capped at 4 per request and music at 3 minutes in this build.
- No blocked-words list or content filter is included.

## 🗂️ Layout

```
index.html                  # the whole website in one file (GitHub Pages)
apk/ImageVideoGenerator.apk  # ready-to-install Android app
android-source/             # Android WebView source + build.sh
rust-cloudflare/            # Rust Worker + Wrangler config for Cloudflare
```

## License

MIT
