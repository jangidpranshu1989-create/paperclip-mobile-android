# Paperclip Mobile (Native Kotlin Android)

A standalone, **mobile-first native Kotlin + Jetpack Compose Android app** that brings **Paperclip's core AI-agent control plane** directly to your phone — **no PC or external database required**.

## Why a Native On-Device Core?

The upstream [`paperclipai/paperclip`](https://github.com/paperclipai/paperclip) repository is a web-only control plane powered by ~2.5M lines of Node.js 24, 381 PostgreSQL 18 tables, 137k lines of Rust (`paperclip-runnerd`), and desktop CLI coding harnesses.

Paperclip Mobile preserves **Paperclip's exact core invariants and workflows** natively inside an Android APK using **Room (SQLite) + Coroutines + WorkManager + OkHttp + Android Keystore**:

- **Multi-Company Isolation** — strict `companyId` scoping, company switcher, unique issue prefixes (`ACM-1`, `ACM-2`, ...)
- **Goals & Goal Ancestry** — hierarchical goal tree automatically injected into every agent heartbeat prompt
- **Org Chart & Agents** — CEO / CTO / CMO / CFO / Security / Engineer / Designer / PM / QA / DevOps / Researcher / General roles with reporting lines
- **Atomic Task Checkout** — Room `@Transaction` locks (`checkoutRunId`, `executionRunId`, `claimEpoch`) prevent double-claiming and safely adopt stale terminal locks
- **On-Device Heartbeat Engine** — context assembly, structured JSON actions (`comment`, `save_document`, `create_subtask`, `delegate`, `request_hire_approval`, `request_action_approval`, `update_status`, `mark_blocked`, `complete_task`), persistent task sessions, live run events
- **Real Direct AI Adapters** —
  - OpenAI-compatible (OpenAI, OpenRouter, Groq, DeepSeek, LAN Ollama)
  - Anthropic Claude Messages API
  - Google Gemini `generateContent` API
  - Paperclip-compatible HTTP Agent Webhook
  - Local Offline Deterministic Runner (zero API key required for offline testing)
- **Governance & Approvals** — hire requests, budget overrides, and gated actions execute atomically when approved
- **Budget Guard & Hard-Stop Auto-Pause** — token cost ledger, 80% warning incidents, 100% hard-stop auto-pause cancelling queued runs, automatic resume when limit is raised
- **Encrypted Secrets Vault** — Android Keystore `AES-256-GCM` encryption; plaintext secrets never touch Room DB or exports
- **Scheduled Routines** — Android WorkManager periodic background ticks (15m+ intervals)
- **Company Portability** — export/import JSON templates with automatic secret scrubbing & ID remapping
- **Optional Remote Server Companion** — connect to a full self-hosted/cloud Paperclip server to check health & list remote companies

## UI & Design System

Built with **Paperclip v0.4 · Paperclip Blue** design tokens (dark `#212220` / rail `#18181b` + light + system theme), 5-tab mobile navigation (`Home`, `Tasks`, `Team`, `Inbox`, `More`), and large thumb-friendly touch targets.

## Build & Test (GitHub Actions)

```bash
gradle testDebugUnitTest
gradle assembleDebug
gradle assembleRelease
```

Unit tests cover real in-memory Room SQLite control-plane invariants (via Robolectric), AES-256-GCM crypto round-trip & tamper rejection, token pricing estimates, action protocol parsing, and real HTTP adapter calls (via `MockWebServer`).
