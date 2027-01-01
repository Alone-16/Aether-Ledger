# Aether Ledger

Offline-first, double-entry personal ledger for Android (Kotlin + Jetpack Compose + Room/WAL), tuned for the **Realme GT 7T** (6.8" 1.5K 120Hz 8T AMOLED, Android 15 / Realme UI 6.0) with 1:1 SQLite schema parity for a future Cloudflare D1 web dashboard.

## Defaults
- **App name:** Aether Ledger (launcher label: `Ledger`)
- **Currency:** INR (`₹`, stored as integer paise — zero floating point)
- **Theme:** True-Black AMOLED (`#000000`), plus 6 switchable Aether themes (`Obsidian`, `Midnight Galaxy`, `Ocean Depths`, `Golden Hour`, `Arctic Frost`, `Modern Minimalist`)
- **Storage:** Room SQLite (WAL mode) with `sync_outbox` & UUIDv7 IDs

## Open & Run in Android Studio
1. Install **Android Studio** (default setup installs Android SDK API 35 & Gradle automatically).
2. Choose **File → Open** and select `c:\Users\Blink\Documents\Aether Ledger`.
3. Under **Settings → Build, Execution, Deployment → Build Tools → Gradle**, verify **Gradle JDK** is JDK 17 or JDK 21 (`C:\Program Files\Eclipse Adoptium\jdk-21.0.5.11-hotspot` is already installed).
4. Wait for **Gradle Sync** to finish (it downloads Gradle `8.11.1` automatically from `gradle-wrapper.properties`).
5. Run unit tests:
   - Run `AccountingInvariantsTest` directly from Android Studio, or via terminal after sync generates `gradlew.bat`:
     ```powershell
     .\gradlew.bat testDebugUnitTest
     ```
6. Install on your **Realme GT 7T**:
   - Enable **Developer options → USB debugging** on the phone and connect via USB.
   - Select your Realme GT 7T in Android Studio's device dropdown and press **Run**.
   - Optional 120Hz frame-time check:
     ```powershell
     adb shell dumpsys gfxinfo com.aether.ledger reset
     # scroll Ledger heavily, then:
     adb shell dumpsys gfxinfo com.aether.ledger
     ```

## Design Tokens & Schema Scripts
```powershell
# Regenerate GeneratedTokens.kt from single-source DTCG JSON
node scripts/generate-android-tokens.mjs

# Verify WCAG AA (>= 4.5:1) contrast across all 7 themes
python scripts/validate-tokens.py

# Test canonical SQLite WAL DDL & 12 real-world double-entry scenarios
python scripts/verify-schema-invariants.py
```

## Future Web Companion (Phase 2)
See [design-system/sync-contract.md](design-system/sync-contract.md) and [design-system/schema.sql](design-system/schema.sql) for the frozen Cloudflare Workers + D1 (`aether_ledger_db`) + shared `AUTH_DB` contract.
