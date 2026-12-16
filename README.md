# RDP.sh for Android

A native Android client for [RDP.sh](https://rdp.sh) built with **Kotlin** and **Jetpack Compose**, bringing visual and functional parity with the official RDP.sh iOS app (`id6758290128`) and the web dashboard.

> **Note for the RDP.sh team:** This is an independent community-built native Android implementation targeting the public RDP.sh REST API v1 (`https://rdp.sh/api/v1`). It is structured cleanly with zero proprietary third-party SDKs and is ready to be adopted, forked, or integrated upstream if useful. Prebuilt signed APKs are available on the [Releases page](https://github.com/DrMaks/rdp-sh-android/releases).

---

## Screenshots

<p align="center">
  <table>
    <tr>
      <td align="center"><b>Overview & Fleet</b></td>
      <td align="center"><b>Power Controls & Live Charts</b></td>
      <td align="center"><b>Settings & Billing</b></td>
    </tr>
    <tr>
      <td align="center"><img src="docs/screenshots/01-overview.png" width="250" alt="Overview and server fleet screen" /></td>
      <td align="center"><img src="docs/screenshots/02-server-performance.png" width="250" alt="Server power controls and live CPU performance chart" /></td>
      <td align="center"><img src="docs/screenshots/03-settings-billing.png" width="250" alt="Settings, billing balance, and preferences" /></td>
    </tr>
  </table>
</p>

*Captured in built-in Interactive Demo Mode — no personal or production data shown.*

---

## Highlights

- **Native Dark Glass Design** — Obsidian surface palette with per-screen ambient radial gradients, floating Liquid Glass pill navigation dock, iOS-inspired grouped cards and Cupertino toggle switches, adaptive monochrome launcher icon (Android 13+), edge-to-edge `WindowInsets`, and WCAG AA contrast.
- **Interactive Demo Mode** — Explore the full app (servers, live graphs, backups, firewall, domains, DNS, tickets, billing) offline with zero credentials required.
- **Full Infrastructure Coverage** — Servers, Power Controls, live performance charts, OS Reinstall, Plan Upgrade, Region Migration, IPv4/IPv6 management, Cloud Firewall, Automated & Manual Backups, Domains & DNS CRUD, Support Tickets, and Billing.

---

## Feature Overview

### Overview & Server Fleet
- Fleet health summary card with animated online progress bar and one-tap status filters (`All`, `Running`, `Stopped`, `Installing`).
- Instant search across hostnames, IPs, nodes, and OS images, with datacenter country flags.

### Server Detail & Performance
- **Power Controls** — `Start`, `Restart` (with confirmation), and `Stop` inside a dedicated Danger Zone.
- **Live Performance Chart** — Custom Compose Canvas cubic-bezier area chart (`1H`, `24H`, `7D`, `30D`) for `CPU`, `Memory`, `Net In`, and `Net Out` with unified touch scrubbing, X-axis timestamps, Y-axis scaling (`B/s`, `KB/s`, `MB/s`), and error retry.
- **Configuration (Web Dashboard Parity)**:
  - **Operating System** → `Reinstall...` (`GET /distros`, `POST /servers/{id}/reinstall` with two-step wipe confirmation).
  - **Plan** → `Upgrade...` (`GET /servers/{id}/upgrades`, `POST /servers/{id}/upgrades`, plus `GET /plans` enrichment).
  - **Location** → `Move...` (`GET /servers/{id}/region-changes`, `POST /servers/{id}/region-changes` supporting both **Keep Data** transfer and **Fresh Install** with OS selection).
  - **Software** → `Open` (validated `https://` deep-link to installed app / web panel).
- **Network & Access** — IPv4 copy + `Change IP...` (`/24` subnet picker via `GET/POST /servers/{id}/ip-changes`), `IPv6` enablement (`POST /servers/{id}/ipv6`), compact Reverse DNS editor (`PUT /rdns`), hostname rename (`PUT /hostname`), SSH/RDP quick-launch, masked root/admin password with sensitive clipboard copy, password reset, and subscription renewal.

### Cloud Firewall
- Dedicated Firewall screen (`GET /servers/{id}/firewall`, `POST /firewall/toggle`, `POST /firewall`, `DELETE /firewall/{pos}`, `POST /firewall/reset`).
- One-tap rule presets (`SSH 22`, `HTTP 80`, `HTTPS 443`, `RDP 3389`, `WireGuard`), custom `Inbound`/`Outbound`, `ACCEPT`/`DROP`, `TCP`/`UDP`/`ICMP`, port ranges, source CIDR, comments, and `sync_error` diagnostics.

### Automated & Manual Backups
- Dedicated Backups screen (`GET /servers/{id}/backups`, `enable`/`disable`, `PUT /schedule`, `POST /backups`, `restore`, `download`, `DELETE`, `slots`).
- UTC schedule & retention editor, free/paid slot counters with `+ Slot` / `− Slot` management, manual snapshot creation, restore with confirmation, and 24-hour VMDK export links.

### Domains & DNS Management
- Domain list with KPI filters (`Active`, `Expiring`, `Total`) and search.
- Domain detail with `Auto-renew`, `WHOIS privacy`, and `Transfer lock` toggles (optimistic UI with serialized rollback), custom/RDP.sh nameserver editor, full DNS record CRUD (`A`, `AAAA`, `CNAME`, `MX`, `TXT`, `NS`, `SRV`), EPP transfer auth code viewer, and domain renewal.

### Support Tickets & Billing
- Ticket list with status filters (`All`, `Answered`, `Open`, `Closed`), threaded conversation view with selectable messages and draft preservation on network failure, ticket close, and new-ticket composer (attempts `POST /tickets` and gracefully offers copy + web dashboard handoff if the API returns `403`/`404`/`405`).
- Settings screen with account balance (`BigDecimal` cents-to-EUR formatting), expandable invoice history, API key verification dialog with inline error reporting, haptic feedback toggle, danger-action confirmations, and throttled `ON_RESUME` auto-refresh.

---

## Architecture & Tech Stack

| Layer | Technology |
|---|---|
| Language | Kotlin (JVM 17) |
| UI | Jetpack Compose (Material 3, Compose BOM `2024.12.01`) |
| State & Navigation | Single-activity MVVM (`RdpViewModel` + `StateFlow` + `SavedStateHandle` backstack + per-domain cancellable `Job`s) |
| Networking | OkHttp 4 (`suspendCancellableCoroutine` + `call.enqueue()`, 45s call timeout, 5 MB response cap) |
| JSON | `kotlinx-serialization-json` (resilient `JsonElement` mappers) |
| Security | Android Keystore (`EncryptedSharedPreferences`, fail-closed), `network_security_config.xml`, `data_extraction_rules.xml`, `EXTRA_IS_SENSITIVE` clipboard |
| Min / Target / Compile SDK | `26` (Android 8.0) / `35` / `36` |

### Project Structure

```text
app/src/main/java/sh/rdp/android/
├── MainActivity.kt                      # Edge-to-edge host, SavedState backstack, haptics, toast overlay
├── data/
│   ├── api/RdpApiClient.kt              # RDP.sh REST API v1 client + resilient JSON/graph parsers
│   ├── model/Models.kt                  # Domain models, BigDecimal MoneyFormatting, Date/Region formatters
│   ├── repository/
│   │   ├── RdpRepository.kt             # Live API / Demo Mode facade
│   │   └── DemoDataProvider.kt          # Thread-safe (Mutex) offline demo backend
│   └── storage/SecurePrefs.kt           # Fail-closed Keystore-backed EncryptedSharedPreferences
└── ui/
    ├── RdpViewModel.kt                  # StateFlow state, SavedStateHandle navigation, Job lifecycle
    ├── theme/                           # Color tokens (WCAG AA), Typography, Dark Theme
    ├── components/                      # LiquidGlassBottomBar, IosComponents, PerformanceChart, UiHelpers
    └── screens/                         # Login, Home, Servers, ServerDetail, Backups, Firewall,
                                         # Domains, DomainDetail, Tickets, TicketDetail, Settings
app/src/test/java/sh/rdp/android/
├── ModelAndFormattingTest.kt            # Currency, dates, Server.isWindows, password redaction, routes
├── RdpApiClientTest.kt                  # Loopback HTTP integration tests for endpoints, graphs & errors
└── DemoDataProviderTest.kt              # 404 handling, reset, slots, concurrent firewall mutations
```

---

## Security Practices

- **Encrypted API Key Storage:** API keys are stored via Android Keystore (`EncryptedSharedPreferences`) with no silent fallback to plaintext `SharedPreferences`. Signing out wipes both encrypted and any legacy preference files.
- **Sensitive Clipboard Protection:** Root/admin passwords, EPP transfer codes, and pre-signed VMDK backup URLs are copied with `ClipDescription.EXTRA_IS_SENSITIVE = true` on Android 13+ so they are redacted from system clipboard previews.
- **Transport & Backup Hardening:** Cleartext HTTP traffic is disabled via `res/xml/network_security_config.xml`; cloud backup and device-to-device data extraction of preferences/files are disabled via `data_extraction_rules.xml` and `backup_rules.xml`.
- **Safe External Intents & Redaction:** External links require `https://` validation, SSH/RDP hosts and usernames are strictly validated before intent construction, `Server.toString()` redacts passwords, and release builds strip `android.util.Log` calls via R8.

---

## Getting Started

### Prerequisites
- JDK 17
- Android SDK (API 35/36)
- Android Studio Ladybug+ (or Gradle CLI via `./gradlew`)

### Build & Run Tests

```bash
# Run all JVM unit tests (21 tests)
./gradlew testDebugUnitTest

# Run Android Lint checks
./gradlew lintDebug

# Build Debug APK
./gradlew assembleDebug
```

Debug APKs are generated at `app/build/outputs/apk/debug/app-debug.apk`.

### Building a Signed Release APK

Release builds (`minifyEnabled = true`, `shrinkResources = true`) require a release keystore configured via either environment variables or `local.properties` (both gitignored):

```properties
# local.properties (never commit)
RDP_STORE_FILE=app/release.keystore
RDP_STORE_PASSWORD=your-store-password
RDP_KEY_ALIAS=rdpsh-release
RDP_KEY_PASSWORD=your-key-password
```

Then run:

```bash
./gradlew assembleRelease
```

Signed release APKs are output to `app/build/outputs/apk/release/app-release.apk`. If signing properties are omitted, Gradle produces an unsigned release APK rather than falling back to the debug keystore.

---

## Authentication

1. Open the [RDP.sh Dashboard](https://rdp.sh/dashboard) → **Settings → API** and enable/generate an API key.
2. Launch the app and paste your API key on the login screen (sent directly in the `Authorization` header as required by RDP.sh API v1).
3. Or tap **Explore Interactive Demo Mode** to try the app immediately without an account.

---

## Disclaimer

This project is an unofficial client created by an independent developer and is not affiliated with or endorsed by 1337 Services GmbH / RDP.sh. All trademarks belong to their respective owners.
