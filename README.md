<div align="center">

  <img src="Docs/refia-banner.svg" alt="Refia Banner" width="100%" />

  <br /><br />

  <p>
    <a href="#-architecture--data-flow"><img src="https://img.shields.io/badge/Architecture-Offline--First_Monorepo-06B6D4?style=for-the-badge&logo=diagramsdotnet&logoColor=white&labelColor=0F172A" alt="Architecture" /></a>
    <a href="#-tech-stack"><img src="https://img.shields.io/badge/Watch-Kotlin_%7C_Wear_OS-06B6D4?style=for-the-badge&logo=wearos&logoColor=white&labelColor=0F172A" alt="Wear OS" /></a>
    <a href="#-tech-stack"><img src="https://img.shields.io/badge/Web-Next.js_%7C_TypeScript-06B6D4?style=for-the-badge&logo=nextdotjs&logoColor=white&labelColor=0F172A" alt="Next.js" /></a>
    <a href="#-tech-stack"><img src="https://img.shields.io/badge/Backend-Supabase_%7C_PostgreSQL-06B6D4?style=for-the-badge&logo=supabase&logoColor=white&labelColor=0F172A" alt="Supabase" /></a>
  </p>

  <p>
    <a href="#-about-refia">Overview</a> •
    <a href="#-core-capabilities">Features</a> •
    <a href="#-architecture--data-flow">Architecture</a> •
    <a href="#-quick-start">Quick Start</a> •
    <a href="#-brand-identity">Brand Kit</a>
  </p>

</div>

<img src="Docs/divider.svg" width="100%" alt="" />

## ⚡ About Refia

> **Ditch the paper match card. Officiate with precision.**

**Refia** is an end-to-end smartwatch assistant and web analytics platform engineered for football (soccer) referees. Built for high-pressure match conditions, it pairs a glove-friendly **Wear OS** interface with an **offline-first batch sync engine** and an automated **Next.js** post-match dashboard.

<br />

<div align="center">

| ⏱️ `< 3s` Event Logging | 📴 `100%` Offline Capable | 🔒 `RLS` Row-Level Security | 📄 `1-Click` FAČR Export |
| :---: | :---: | :---: | :---: |
| **Swipe & 2-tap** recording without looking at the wrist | Local queue with **idempotent UUID** sync on reconnect | Strict **PostgreSQL policies** isolating referee data | Instant structured match report summary |

</div>

<img src="Docs/divider.svg" width="100%" alt="" />

## 🎯 Core Capabilities

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>⌚ On-Pitch Smartwatch (Wear OS)</h3>
      <ul>
        <li><strong>Monotonic Match Timer:</strong> Hardware-backed clock (<code>SystemClock.elapsedRealtime()</code>) handling halves, pauses, and automatic stoppage time.</li>
        <li><strong>Tactile Haptics:</strong> Distinct vibration signatures for kickoff, pause, 45'/90' regulation end, and final whistle.</li>
        <li><strong>Gesture-First Controls:</strong> Swipe <code>← Home</code> or <code>Away →</code> to log goals, yellow/red cards, and substitutions in two taps — with instant <strong>Undo</strong>.</li>
        <li><strong>Biometric & Pitch Telemetry:</strong> Continuous GPS track, optical heart-rate zones, sprint count, and calorie burn.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>📊 Web Analytics Portal (Next.js)</h3>
      <ul>
        <li><strong>Interactive Match Timeline:</strong> Visual breakdown of goals, bookings, substitutions, and added time per period.</li>
        <li><strong>Spatial & Fitness Insights:</strong> GPS pitch movement heatmaps, total distance covered, and heart-rate distribution.</li>
        <li><strong>Disciplinary Trends:</strong> Card distribution across 15-minute intervals (<code>0–15'</code> through <code>76–90+'</code>) and seasonal stats.</li>
        <li><strong>Official Report Generator:</strong> One-click formatted match summary ready for transcription into football association systems.</li>
      </ul>
    </td>
  </tr>
</table>

<img src="Docs/divider.svg" width="100%" alt="" />

## 🏗️ Architecture & Data Flow

Refia is structured as a unified **monorepo** backed by **Supabase (PostgreSQL + PostgREST + PL/pgSQL RPCs)**. Because stadium pitch connectivity is unreliable, the watch persists events locally and dispatches a single transactional payload (`sync_batch`) when online.

```mermaid
flowchart LR
    subgraph Watch ["⌚ Wear OS App (Kotlin)"]
        UI["2-Tap UI & Timer"] --> Queue["Local Offline Queue<br/>(Client UUIDs)"]
    end

    subgraph Cloud ["☁️ Supabase Backend"]
        RPC["POST /rpc/sync_batch<br/>(Atomic & Idempotent)"] --> DB[("PostgreSQL + RLS<br/>9 Tables")]
        DB --> Stats["Analytics RPCs<br/>(stats_overview / cards)"]
    end

    subgraph Web ["💻 Web Portal (Next.js)"]
        Dash["Dashboard, GPS Map<br/>& FAČR Report Export"]
    end

    Queue -- "HTTPS + JWT" --> RPC
    Stats -- "JSON" --> Dash

    style Watch fill:#0F172A,stroke:#06B6D4,stroke-width:2px,color:#FFFFFF
    style Cloud fill:#0F172A,stroke:#38BDF8,stroke-width:2px,color:#FFFFFF
    style Web fill:#0F172A,stroke:#06B6D4,stroke-width:2px,color:#FFFFFF
```

### Repository Layout

```text
Refia/
├── 📂 backend/          # PostgreSQL DDL schemas, RLS policies, PL/pgSQL RPCs & bash test suite
├── 📂 watch-wearos/     # Native Wear OS app (Kotlin, Jetpack Compose Material 3, StateFlow)
├── 📂 web/              # Next.js App Router dashboard, Recharts analytics & report exporter
└── 📂 docs/             # Vector brand assets (SVG), wireframes & OpenAPI 3.0 specification
```

<img src="Docs/divider.svg" width="100%" alt="" />

## 🛠️ Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Smartwatch Client** | `Kotlin` • `Jetpack Compose for Wear OS` • `Coroutines & StateFlow` • `Android Health / Location APIs` |
| **Web Frontend** | `Next.js (App Router)` • `React` • `TypeScript` • `Tailwind CSS` • `Recharts` • `Leaflet / Mapbox` |
| **Backend & Database** | `Supabase` • `PostgreSQL` • `PL/pgSQL RPC Functions` • `PostgREST` • `Supabase Auth (JWT)` |
| **Security & Reliability** | `Row Level Security (RLS)` • `Client-Generated UUIDs` • `Soft-Delete Undo Sync` • `OpenAPI Spec` |

<img src="Docs/divider.svg" width="100%" alt="" />

## 🚀 Quick Start

Click any component below to expand its setup instructions:

<details>
<summary><strong>1. Backend & Database Setup (Supabase)</strong></summary>
<br />

1. Create a new project in [Supabase](https://supabase.com) and open the **SQL Editor**.
2. Run `backend/schema.sql` to initialize tables, triggers, indexes, and RLS policies.
3. Run `backend/sync_and_api.sql` to deploy the `sync_batch` and analytics RPC functions.
4. Execute the automated verification suite:
   ```bash
   export SUPABASE_URL="https://<your-project>.supabase.co"
   export ANON_KEY="<your-anon-key>"
   export REFIA_EMAIL="referee@example.com"
   export REFIA_PASSWORD="<your-password>"
   bash backend/test-sync-api.sh
   ```
</details>

<details>
<summary><strong>2. Smartwatch Application (Wear OS)</strong></summary>
<br />

1. Open `watch-wearos/` in **Android Studio**.
2. Configure a **Wear OS 3.0+ (API 30+)** circular emulator or physical watch via ADB.
3. Build and deploy the `app` configuration (`Shift + F10`).
</details>

<details>
<summary><strong>3. Web Analytics Portal (Next.js)</strong></summary>
<br />

1. Navigate to `web/` and create `.env.local`:
   ```env
   NEXT_PUBLIC_SUPABASE_URL=https://<your-project>.supabase.co
   NEXT_PUBLIC_SUPABASE_ANON_KEY=<your-anon-key>
   ```
2. Install dependencies and launch the development server:
   ```bash
   npm install
   npm run dev
   ```
</details>

<img src="Docs/divider.svg" width="100%" alt="" />

## 🎨 Brand Identity

Designed around an **OLED-first high-contrast dark palette** to maximize smartwatch battery life over 90+ minutes and maintain visibility in direct sunlight:

| Token | Name | HEX | Swatch | Usage |
| :--- | :--- | :--- | :---: | :--- |
| `bg-primary` | **Midnight Slate** | `#0F172A` | ![#0F172A](https://placehold.co/28x28/0F172A/0F172A.png) | OLED watch background & dark portal surface |
| `brand-accent` | **Electric Cyan** | `#06B6D4` | ![#06B6D4](https://placehold.co/28x28/06B6D4/06B6D4.png) | Primary logo, active timer & interactive controls |
| `text-primary` | **Pure White** | `#FFFFFF` | ![#FFFFFF](https://placehold.co/28x28/FFFFFF/FFFFFF.png) | High-legibility match clock & score typography |
| `status-caution` | **Card Yellow** | `#FACC15` | ![#FACC15](https://placehold.co/28x28/FACC15/FACC15.png) | Yellow card logging & timeline markers |
| `status-danger` | **Card Red** | `#EF4444` | ![#EF4444](https://placehold.co/28x28/EF4444/EF4444.png) | Red card dismissal & stoppage-time alerts |

<img src="Docs/divider.svg" width="100%" alt="" />

<div align="center">
  <p>
    Engineered by <strong>Patrik Papuča</strong>
  </p>
  <p>
    <sub>© 2026 Refia. All rights reserved. Proprietary software — unauthorized copying, modification, or redistribution is prohibited.</sub>
  </p>
</div>
