# Exter (v0.3)

**Exter** is an offline-first Android personal finance, debt, EMI, and credit card rewards tracker built with Jetpack Compose, Room, and Firebase. Designed with an AMOLED dark UI, built-in privacy masking, and low-footprint delta cloud sync.

---

## Download APK

Get the latest signed Android APK from GitHub Releases:

**[Download Exter v0.3 APK](https://github.com/nirman-deb/Exter_v0.3/releases/latest)**

> **Installing on Android:** Tap the downloaded `Exter-v0.3.apk` file and enable **Install unknown apps** for your browser or file manager when prompted.

---

## Features

- **Dual-Ledger Isolation:** The Dashboard tracks your **Main Wallet** cash balance and daily expenses cleanly, keeping separate bank accounts, friend debts, and split-bill ghost entries isolated.
- **Multi-Account Tracking:** Manage Bank accounts, Cash wallets, Credit Cards, and Friend ledgers with automatic balance updates on every add, edit, or delete.
- **Debts, Loans & EMI Scheduler:** Track money lent/borrowed with friends, manage active loans with full installment schedules, get EMI reminders, mark installments paid, or preclose loans.
- **Rewards & Cashback Engine:** Set up card cashback rates, monthly/quarterly/unlimited caps, category rules, and credit card statement/due dates with one-tap cashback collection.
- **SMS Auto-Detection Queue:** Detects incoming bank/UPI alerts locally and queues them on the Dashboard for one-tap approval or dismissal.
- **Monthly Analytics & PDF Export:** Interactive category pie chart, monthly income/spend summaries, and native **A4 PDF statement export** directly to device storage.
- **Privacy & Biometric Security:** One-tap **Hide ₹ / Show ₹** amount masking across all screens, plus a Biometric/PIN lock overlay with a 5-minute multitasking grace period that preserves your active screen.
- **Offline-First + Real-Time Delta Sync:** Room SQLite handles instant offline calculations while Cloud Firestore syncs only the changed document (1–2 writes per edit), backed by visible sync-error alerts and safe zero-write logout verification.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| Language | Kotlin |
| UI | Jetpack Compose, Material 3 (AMOLED Dark Theme) |
| Local Database | Android Room (SQLite) + Coroutines / StateFlow |
| Cloud Backend | Firebase Authentication & Cloud Firestore |
| Security | AndroidX BiometricPrompt |
| Exports | Android Native `PdfDocument` API |

---

## Build From Source

Exter uses Android Product Flavors (`personal` and `public`) so private and public Firebase backends stay completely separated without duplicating code.

1. **Clone the repository:**
   ```bash
   git clone [https://github.com/nirman-deb/Exter_v0.3.git](https://github.com/nirman-deb/Exter_v0.3.git)
   ```
2. **Create a Firebase project:**
   - Open [Firebase Console](https://console.firebase.google.com/) and create a project on the free **Spark plan**.
   - Enable **Authentication → Email/Password**.
   - Create a **Cloud Firestore** database (**Standard edition**, keep the default Database ID as `(default)`, and start in **Production mode**).
   - Register an Android app with package name `com.tokdoi.exter` and download `google-services.json`.
3. **Add your Firebase config:**
   - Place your downloaded `google-services.json` inside `app/src/public/google-services.json` (and/or `app/src/personal/google-services.json`).
   - Select the matching build variant (`publicDebug` or `personalDebug`) in Android Studio's **Build Variants** panel.
4. **Publish Firestore Security Rules:**
   ```javascript
   rules_version = '2';
   service cloud.firestore {
     match /databases/{database}/documents {
       match /users/{userId}/{document=**} {
         allow read, write: if request.auth != null && request.auth.uid == userId;
       }
     }
   }
   ```
5. Sync Gradle and click **Run** in Android Studio.

---

## Permissions Used

- `RECEIVE_SMS` / `READ_SMS` — Parses transaction SMS alerts locally to populate the Suggested SMS queue on the Dashboard.
- `POST_NOTIFICATIONS` — Delivers scheduled EMI due reminders.

---

## Changelog

### v0.3
- Replaced full-database auto-backups with single-document Firestore delta sync to stay well under Spark free-tier limits.
- Added in-flight write tracking for instant, zero-extra-write safe logout with an offline safeguard dialog.
- Added visible cloud sync error banners with one-tap retry.
- Upgraded biometric lock to a non-destructive overlay with a 5-minute grace period.
- Added `personal` and `public` Gradle Product Flavors for isolated Firebase environments.