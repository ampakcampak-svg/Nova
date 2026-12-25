# Production Dockerfile for NOVA Creator OS Backend (/render-server)
# Target: Google Cloud Run (or any container host with Node 22.19+).
# NOTE ON FREE-TIER / COST LIMITS:
# - Lightweight API / AI Gateway / n8n / YouTube / Storage endpoints run comfortably in 512MiB RAM (Cloud Run free tier has monthly CPU/RAM/request allowances).
# - Heavy HyperFrames MP4 rendering with headless Chromium + FFmpeg typically requires 2GiB+ RAM and 2 vCPU, which can consume free-tier compute quickly or incur usage charges.

FROM node:22-slim

ARG INSTALL_RENDER_TOOLS=false

RUN apt-get update && apt-get install -y --no-install-recommends \
    ca-certificates \
    curl \
  && if [ "$INSTALL_RENDER_TOOLS" = "true" ]; then \
       apt-get install -y --no-install-recommends \
         ffmpeg \
         chromium \
         fonts-liberation \
         libnss3 \
         libatk-bridge2.0-0 \
         libgbm1 \
         libasound2; \
     fi \
  && rm -rf /var/lib/apt/lists/*

ENV NODE_ENV=production
ENV PORT=8080
ENV PUPPETEER_EXECUTABLE_PATH=/usr/bin/chromium

WORKDIR /app

COPY package*.json ./
RUN npm install --omit=dev --no-audit --no-fund

COPY *.mjs ./

# Run as non-root user and prepare writable render temp dir
RUN mkdir -p /tmp/nova-renders && chown -R node:node /app /tmp/nova-renders
USER node

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=15s --retries=3 \
  CMD curl -fsS http://127.0.0.1:8080/api/health/backend || exit 1

CMD ["node", "server.mjs"]
