<div align="center">

  <img src="Docs/refia-logo.svg" alt="Refia Logo" width="130" height="130" />

  <h1>Refia</h1>

  <p>
    <strong>Precision on Your Wrist. Two Taps on the Pitch. Full Analytics Off It.</strong>
  </p>

  <p>
    <a href="#key-features"><img src="[https://img.shields.io/badge/Platform-Wear%20OS%20%7C%20Web-06B6D4?style=for-the-badge&labelColor=0F172A](https://img.shields.io/badge/Platform-Wear%20OS%20%7C%20Web-06B6D4?style=for-the-badge&labelColor=0F172A)" alt="Platform" /></a>
    <a href="#tech-stack"><img src="[https://img.shields.io/badge/Stack-Kotlin%20%7C%20Next.js%20%7C%20Supabase-06B6D4?style=for-the-badge&labelColor=0F172A](https://img.shields.io/badge/Stack-Kotlin%20%7C%20Next.js%20%7C%20Supabase-06B6D4?style=for-the-badge&labelColor=0F172A)" alt="Tech Stack" /></a>
    <a href="#architecture--security"><img src="[https://img.shields.io/badge/Sync-Offline--First%20%26%20Idempotent-06B6D4?style=for-the-badge&labelColor=0F172A](https://img.shields.io/badge/Sync-Offline--First%20%26%20Idempotent-06B6D4?style=for-the-badge&labelColor=0F172A)" alt="Sync" /></a>
    <a href="#author--license"><img src="[https://img.shields.io/badge/License-Proprietary-FFFFFF?style=for-the-badge&labelColor=0F172A](https://img.shields.io/badge/License-Proprietary-FFFFFF?style=for-the-badge&labelColor=0F172A)" alt="License" /></a>
  </p>

</div>

---

## Overview

**Refia** is an all-in-one smartwatch assistant and web analytics platform built for football (soccer) referees. It replaces traditional paper match cards and manual post-match note transcription with a fast, glove-friendly smartwatch interface paired with an automated cloud analytics dashboard.

---

## Key Features

### Smartwatch App (On-Pitch)
* **Smart Match Timer:** Monotonic high-precision clock (`SystemClock.elapsedRealtime()`) tracking halves, pauses, and automatic stoppage time with distinct haptic vibration patterns.
* **2-Tap & Swipe Event Logging:** Swipe left for **Home** or right for **Away** to log goals, yellow/red cards, and substitutions in under 3 seconds — plus instant **Undo** support.
* **Physical & Pitch Telemetry:** Continuous GPS movement tracking, heart-rate monitoring, sprint detection, and calorie estimation.
* **Offline-First Queue:** Stores all match events locally on-device when off-grid and syncs automatically once connectivity is restored.

### Web Analytics Portal
* **Match Dashboard:** Complete timeline of officiated matches, scores, cards, and stoppage periods.
* **Performance & GPS Insights:** Pitch movement heatmaps/tracks, total distance covered, heart-rate zones, and card distribution across match intervals (`0–15` to `76–90+`).
* **One-Click Match Report Export:** Generates structured match summaries formatted for official football association systems (FAČR).

---

## Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Smartwatch App** | Kotlin, Jetpack Compose for Wear OS (Material 3), Coroutines & StateFlow |
| **Web Portal** | Next.js (App Router), React, TypeScript, Tailwind CSS, Recharts, Leaflet / Mapbox |
| **Backend & Database** | Supabase (PostgreSQL, PostgREST, PL/pgSQL RPC Functions, Supabase Auth) |
| **Security & Sync** | JWT Authentication, Row Level Security (RLS), Client-Generated UUIDs for Idempotency |

---

## Repository Structure

```text
Refia/
├── backend/          # PostgreSQL schemas, RLS policies, PL/pgSQL RPCs & API test scripts
├── watch-wearos/     # Native Wear OS smartwatch application (Kotlin + Jetpack Compose)
├── web/              # Next.js web analytics dashboard & report generator
└── docs/             # Brand assets (SVG logo), UI/UX wireframes & OpenAPI specification
```

---

## Architecture & Security

* **Atomic & Idempotent Batch Sync (`sync_batch`):** The watch sends the entire match payload (events, periods, GPS track, and biometrics) in a single transactional RPC call. Client-generated UUIDs ensure duplicate retries on unstable stadium networks never create duplicate records.
* **Strict Row Level Security (RLS):** Every table is protected by PostgreSQL RLS policies tied to `auth.uid()`. Referees can only read and modify their own matches, and subscription tiers (`free` / `premium`) are protected from unauthorized client-side elevation.

---

## Brand Palette

Refia uses a high-contrast dark theme optimized for OLED smartwatch battery life and outdoor daylight visibility:

| Role | Color | HEX | Preview |
| :--- | :--- | :--- | :--- |
| **Background (OLED Dark)** | Midnight Slate | `#0F172A` | ![#0F172A](https://placehold.co/24x24/0F172A/0F172A.png) |
| **Primary Brand Accent** | Electric Cyan | `#06B6D4` | ![#06B6D4](https://placehold.co/24x24/06B6D4/06B6D4.png) |
| **Primary Text** | Pure White | `#FFFFFF` | ![#FFFFFF](https://placehold.co/24x24/FFFFFF/FFFFFF.png) |
| **Caution / Yellow Card** | Card Yellow | `#FACC15` | ![#FACC15](https://placehold.co/24x24/FACC15/FACC15.png) |
| **Dismissal / Red Card** | Card Red | `#EF4444` | ![#EF4444](https://placehold.co/24x24/EF4444/EF4444.png) |

---

## Getting Started

### 1. Backend Setup (Supabase)
1. Create a new project in [Supabase](https://supabase.com).
2. Execute `backend/schema.sql` and `backend/sync_and_api.sql` in the **SQL Editor**.
3. Verify the endpoints using the automated test suite:
   ```bash
   export SUPABASE_URL="https://<your-project>.supabase.co"
   export ANON_KEY="<your-anon-key>"
   export REFIA_EMAIL="referee@example.com"
   export REFIA_PASSWORD="<your-password>"
   bash backend/test-sync-api.sh
   ```

### 2. Smartwatch App (Wear OS)
1. Open `watch-wearos/` in **Android Studio**.
2. Select a Wear OS 3.0+ (API 30+) emulator or physical device and click **Run**.

### 3. Web Portal (Next.js)
1. Navigate to `web/`, configure `.env.local` with `NEXT_PUBLIC_SUPABASE_URL` and `NEXT_PUBLIC_SUPABASE_ANON_KEY`.
2. Install dependencies and start the dev server:
   ```bash
   npm install
   npm run dev
   ```

---

## Author & License

Created and maintained by **Patrik Papuča**.  
All rights reserved. Unauthorized copying, redistribution, or resale of this software without explicit written consent from the author is prohibited.
