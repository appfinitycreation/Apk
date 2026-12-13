# Smart Whiteboard — Aptoide Connect Subscription Integration Guide

## 1. App Configuration Summary
- **Application Package ID (`applicationId`)**: `com.aistudio.smartwhiteboard.kxmrpq`
- **Billing SDK**: `com.aptoide:android-aptoide-billing:1.5.0`
- **Gradle Repositories**: `google()`, `mavenCentral()`, `https://jitpack.io` (`settings.gradle.kts`)
- **Manifest Package Visibility**: `<queries>` configured in `app/src/main/AndroidManifest.xml` for:
  - `cm.aptoide.pt` (Aptoide Store)
  - `com.appcoins.wallet` (AppCoins Wallet)
  - `com.aptoide.partners`
  - Bind actions `com.aptoide.billing.BillingService.BIND` & `com.appcoins.wallet.iab.action.BIND`
- **R8 / ProGuard**: Keep rules added in `app/proguard-rules.pro` for `com.aptoide.sdk.billing.**`, `com.appcoins.sdk.billing.**`, and `com.aptoide.support.**`.
- **RSA Public Key Secret**: Configured via `BuildConfig.APTOIDE_PUBLIC_KEY` (declared in `.env.example`, stored safely in AI Studio **Secrets** panel).

---

## 2. Subscription SKUs to Create in Aptoide Connect

Open **Aptoide Connect (catappult.io)** -> Your App -> **Billing / In-App Products -> In-App Subscriptions** tab and create the following **4 exact SKU IDs**:

| SKU ID (Exact) | Category | Billing Cycle (`isoPeriod`) | INR Reference Price | Features Unlocked |
| :--- | :--- | :--- | :--- | :--- |
| `whiteboard_pro_monthly` | Whiteboard Pro | `P1M` (Monthly) | **₹49 / month** | Unlimited boards, AI Math Solver, OCR Scanner, Smart Draw, HD PDF export |
| `whiteboard_pro_yearly` | Whiteboard Pro | `P1Y` (Yearly) | **₹499 / year** | All Whiteboard Pro features for 12 months (Save ~15%) |
| `live_class_host_monthly` | Live Class Host | `P1M` (Monthly) | **₹499 / month** | Host Live Classes + Round Webcam & Mic Q&A + Includes Whiteboard Pro |
| `live_class_host_yearly` | Live Class Host | `P1Y` (Yearly) | **₹4999 / year** | Annual Live Class Host License + Includes Whiteboard Pro (Save ~17%) |

> Note: Students joining an existing Live Class via Room Code remain **100% Free**.

---

## 3. Step-by-Step Aptoide Integration Workflow

1. **Create App on Aptoide Connect**:
   - Sign in at `https://connect.aptoide.com` (Catappult Console).
   - Register your app with package name **`com.aistudio.smartwhiteboard.kxmrpq`**.
2. **Configure Subscriptions**:
   - Navigate to **Monetization / Billing -> In-App Subscriptions**.
   - Add all 4 SKU IDs from the table above (`whiteboard_pro_monthly`, `whiteboard_pro_yearly`, `live_class_host_monthly`, `live_class_host_yearly`) with `P1M` / `P1Y` periods and prices (`₹49`, `₹499`, `₹499`, `₹4999`).
   - Add your AppCoins payout wallet / merchant details in Aptoide Connect.
3. **Add Your RSA Public Key in Secrets**:
   - In Aptoide Connect -> App Submission -> **Billing Integration**, copy your **Base64 RSA Public Key**.
   - Open the **Secrets** panel in AI Studio (never hardcode keys in source code or `local.properties`) and set:
     - Name: `APTOIDE_PUBLIC_KEY`
     - Value: `<Your Base64 RSA Public Key>`
4. **Build Signed Release APK / AAB & Upload**:
   - Export / build a signed **Release APK or AAB** using your upload keystore (`release` signing config).
   - Upload the signed APK to Aptoide Connect and submit for review.
5. **Testing in AppCoins Sandbox**:
   - Install Aptoide App Store (`cm.aptoide.pt`) or AppCoins Wallet (`com.appcoins.wallet`) on your Android test device.
   - Enable Sandbox test wallet in Aptoide Connect developer tools and open **Plans ₹49+ / Settings -> Subscriptions (Aptoide)** inside the app to test purchases and **Restore Purchases**.
