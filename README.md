# DayTrader Desk — Android Mobile & Tablet App for `day-trader-skill`

A native **Kotlin + Jetpack Compose Adaptive + Chaquopy (Embedded Python 3.11)** Android app for phones, foldables, and tablets that runs all **11 modules** of `Jakeschincariol/day-trader-skill` locally on-device, pinned strictly to audited commit **`3d0f4ef`**.

## Key Capabilities
- **True Native Python Execution (No Cloud Server, No CORS Breaks):** Uses **Chaquopy 17.2.0** to embed official CPython 3.11 (`arm64-v8a` + `x86_64`) inside the Android APK. All 11 standard-library scripts (`scan.py`, `news.py`, `entry.py`, `exit.py`, `timemachine.py`, `size.py`, `check.py`, `ticket.py`, `alerts.py`, `facts.py`, `ptr.py`) run natively inside Android's sandboxed private app storage (`filesDir/trader/`).
- **Adaptive Phone & Tablet UI (`NavigationSuiteScaffold`):**
  - **Phones (< 840dp):** Bottom navigation bar + clean single-pane skill cards and live console.
  - **Tablets & Foldables (≥ 840dp):** Left navigation rail + **two-pane split trading desk** (11 skill controls on the left; live `trader/*.json` state inspector & Python stdout log on the right).
  - **Dual Market Clock Header:** Displays real-time **NYSE Market Time (`America/New_York`)** alongside **Local Device Time** with session & `3:55 PM ET` flatten badges.
- **Hardened Security Architecture:**
  1. **Zero Indirect Prompt Injection:** Scraped SEC 8-K filings and Yahoo news headlines never pass through an autonomous shell-executing LLM.
  2. **Commit-Pinned Supply Chain (`3d0f4ef`):** `scripts/fetch_pinned_skills.sh` verifies commit hash `3d0f4ef` before bundling.
  3. **Analysis-Only Safe Mode by Default:** Ships with brokerage transmission disabled (`Analysis-Only Mode = ON`).
  4. **Android Hardware Keystore (`EncryptedSharedPreferences`):** Optional Alpaca Paper API keys are encrypted with AES-256-GCM inside Android Keystore and never written to `trader/config.json`.
  5. **Session-Expiring SHA-256 Risk Gate + 3-Lock Confirmation:** Fixes upstream Issue #14 by binding `check.py` `PASS` fingerprints to the current NY session date and expiring them at `4:00 PM ET`, plus requiring manual uppercase `YES` entry per order.

---

## Option A: Build the `.apk` in the Cloud (Zero Android Studio Install)
1. Create a new **private** GitHub repository and push this unzipped folder to `main`.
2. Open the **Actions** tab on GitHub and select **Build Android Phone & Tablet APK** (runs automatically on push).
3. Download **`DayTraderDesk-Android-Phone-Tablet-APK`** (`app-debug.apk`) from the workflow summary and install it on your Android phone or tablet (Android 9.0 / API 28+).

## Option B: Build Locally in Android Studio
1. Fetch and verify the pinned `day-trader-skill` Python scripts:
   - macOS / Linux: `chmod +x scripts/fetch_pinned_skills.sh && ./scripts/fetch_pinned_skills.sh`
   - Windows PowerShell: `.\scripts\fetch_pinned_skills.ps1`
2. Open this folder in **Android Studio Ladybug (or newer)** with JDK 17 and Python 3.11 installed on your host machine.
3. Connect your Android phone or tablet (or launch a Pixel / Pixel Tablet emulator) and click **Run (`Shift+F10`)**.

## Option C: Instant Terminal Mode on Android Tablet via Termux (No APK Build)
If you want raw CLI execution on an Android tablet immediately, install **Termux** (from F-Droid) and run `scripts/termux_tablet_quickstart.sh`.
