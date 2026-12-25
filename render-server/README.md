# NOVA Creator OS — Unified Node.js Backend (`/render-server`)

This single Node.js 22+ backend powers all server-side integrations for the NOVA Creator OS Android app:
- **Zero-Cost AI Gateway** (`/api/ai/*`) — Gemini, Groq, OpenRouter (`:free` only) with AES-256-GCM encrypted Firestore vault and zero paid fallbacks
- **HyperFrames MP4 Rendering** (`/api/render-jobs/*`) — programmatic `@hyperframes/producer` job runner with Firestore persistence and idempotency keys
- **Natural Language Automation Plans** (`/api/plans/*`) — persistent draft/approved/cancelled plan records with audit logs
- **n8n Webhook Adapter** (`/api/n8n/*`) — allowlisted HTTPS webhooks signed with HMAC-SHA256
- **Cloud Storage Adapter** (`/api/storage/*`) — GCS signed URLs (and honest S3/R2 configuration checks)
- **YouTube OAuth 2.0 Adapter** (`/api/youtube/*`) — server-side OAuth code exchange, encrypted refresh tokens, channel info, approval-gated drafts
- **Granular Health Endpoints** (`/health`, `/api/health/{backend,firestore,n8n,renderer,storage,youtube,ai}`)

## Android-Only Deployment (No PC Required)
1. Open Google Cloud Console in your Android browser (Desktop Mode optional).
2. Enable **Cloud Run** and connect this repository or upload the `/render-server` directory via **Cloud Shell** (browser terminal).
3. Deploy the API backend (`INSTALL_RENDER_TOOLS=false`, 512MiB RAM — fits within Cloud Run's monthly free allowance for light personal traffic):
   - Build image from `render-server/Dockerfile`.
   - Set env vars from `render-server/.env.example` using **Secret Manager** (never commit secrets).
4. Optional heavy MP4 rendering worker: rebuild with `--build-arg INSTALL_RENDER_TOOLS=true`, allocate **2GiB RAM / 2 vCPU** (note: this can exceed free-tier compute quickly and incur Cloud Run billing).
5. Copy the resulting HTTPS URL and set `HYPERFRAMES_RENDER_URL` in Google AI Studio **Secrets**.

## Honest Free-Tier & Cost Caveats
- **Firebase Auth & Firestore**: Generous Spark free quota; heavy continuous listeners/writes can require Blaze.
- **Cloud Run API**: Monthly free CPU/memory/request quota; requires billing account verification in some regions even for $0 usage — set a **$0/$1 budget alert** immediately.
- **HyperFrames Video Rendering**: Headless Chromium + FFmpeg encoding consumes significant CPU/RAM and is not free at high volume.
- **Cloud Storage (GCS/R2/S3)**: Small free tier; video MP4 egress adds cost at scale.
- **YouTube Data API v3**: Free daily quota (default 10,000 units/day; each video upload uses ~1,600 units).
- **AI Providers**: Gemini AI Studio free tier, Groq free developer tier, and OpenRouter `:free` models enforce rate limits and never permit paid fallback inside NOVA.

## Local Syntax Check
```bash
npm run check
npm start
```
