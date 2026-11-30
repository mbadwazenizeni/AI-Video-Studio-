# Distribution & release readiness

Practical checklist for taking AI Video Studio from the rolling debug APK to a store
release. Everything here is documentation; the code already builds a release APK
(`assembleRelease`, R8 + resource shrink checked in CI). Items that need an account,
a keystore, or a physical device are called out explicitly.

> **License first.** The default build uses the **GPL** FFmpegKit flavor. Publish under
> **GPL-3.0** and make this repository (the complete corresponding source) available.
> For a closed-source listing, build the `lgpl` flavor (`ffmpegFlavor=lgpl`) and review
> the codec notes in `docs/ARCHITECTURE.md` before shipping.

---

## 1. Release signing (needs a keystore you control)

Debug builds are signed with the shared Android debug key — fine for sideloading, not
for Play. To ship:

1. **Generate an upload keystore** (keep it secret; back it up offline):
   ```bash
   keytool -genkeypair -v -keystore upload-keystore.jks -alias upload \
     -keyalg RSA -keysize 2048 -validity 10000
   ```
2. **Wire a signing config** in `app/build.gradle.kts` (read credentials from
   `~/.gradle/gradle.properties` or env vars — never commit them):
   ```kotlin
   signingConfigs {
       create("release") {
           storeFile = file(System.getenv("UPLOAD_KEYSTORE") ?: "upload-keystore.jks")
           storePassword = System.getenv("UPLOAD_STORE_PASSWORD")
           keyAlias = "upload"
           keyPassword = System.getenv("UPLOAD_KEY_PASSWORD")
       }
   }
   buildTypes { getByName("release") { signingConfig = signingConfigs.getByName("release") } }
   ```
3. **Enroll in Play App Signing** — upload the upload key; Google manages the app
   signing key. This lets you rotate the upload key without losing the listing.
4. CI already runs `assembleRelease` as an advisory R8 check. To publish signed builds
   from CI, add the keystore + passwords as encrypted secrets and decode them in the
   workflow. Do **not** commit the keystore.

## 2. Store listing copy (draft — edit to taste)

- **Title (≤30 chars):** `AI Video Studio`
- **Short description (≤80 chars):** `Offline video editor + AI studio. Trim, caption, overlay, export up to 4K.`
- **Full description (draft):**
  > AI Video Studio is a full video & audio editor that works **offline**. Trim, split,
  > join with transitions, add music, voiceover, titles, stickers and picture overlays,
  > keyframe motion and volume, apply looks and LUTs, speed-ramp, and export up to 4K
  > for TikTok, Reels, Shorts and more — all on your phone, powered by FFmpeg.
  >
  > Optional AI studio (account required): auto-captions, background removal, generative
  > video/image/music, lyric & template tools. Cloud backup of your timelines is opt-in.
  >
  > No ads. No tracking. Your media stays on your device unless you choose an AI service.
- **Graphics:** feature graphic 1024×500, icon 512×512, ≥2 phone screenshots per form
  factor. Capture from the device-verification pass (see `docs/ROADMAP.md`).

## 3. Privacy policy (template — review with counsel, then host at a public URL)

Play requires a privacy policy URL. This template matches what the app actually does
(no ads, no analytics, no crash-reporting SDKs). **It is a starting point, not legal
advice; adapt it to your jurisdiction and hosting.**

> **AI Video Studio — Privacy Policy**
>
> **Offline editing.** All core editing (trim, join, captions, effects, export) runs
> on your device. Media you import is copied into the app's private storage; finished
> exports are saved to your device gallery. None of this leaves your device.
>
> **Optional account.** If you create an account, we store your email address and an
> authentication credential via our Supabase backend to sign you in.
>
> **Optional cloud backup (off by default).** If you enable "Cloud project backup," we
> store your timeline project specifications (arrangement, text, settings — **not** your
> media files) in our Supabase database, isolated to your account. You can delete these
> backups in the app.
>
> **Optional AI services.** If you use an online AI tool, the media and prompts you
> submit are sent to our Supabase backend and forwarded to the relevant third-party
> provider (e.g. Groq, Luma, Suno, Replicate, OpenAI, Google Gemini) to generate the
> result. Those providers process the data under their own privacy policies. Do not
> submit content you do not have the right to process.
>
> **Microphone.** Voiceover recording uses the microphone only while you record; audio
> is stored locally in the app workspace.
>
> **No ads, no tracking.** The app contains no advertising, analytics, or crash-reporting
> SDKs and does not build a profile of you.
>
> **Data deletion.** Delete projects and cloud backups in the app. To delete your
> account and associated data, contact [support email]. See §6.
>
> **Contact:** [support email / address].

## 4. Play Data safety form (declare accurately)

Based on the current build:

| Data type | Collected? | Shared? | Notes |
|---|---|---|---|
| Email address | Yes (if account created) | No | Auth only; Supabase |
| Photos/videos | Only if you submit to an AI tool | Yes (with AI provider) | Processed to fulfill the request; not used for ads |
| Audio (voiceover) | On-device only | Only if submitted to AI | Mic used solely for recording |
| App activity / diagnostics | **No** | No | No analytics/crash SDKs |
| Device or other IDs | **No** | No | No tracking |

- Mark data as **processed ephemerally** where the provider does not retain it; confirm
  per-provider retention before declaring.
- Declare **encryption in transit** (HTTPS/TLS to Supabase and providers).
- Provide a **data-deletion** mechanism (account deletion, §6).

## 5. Content rating & target audience

- Complete the IARC content-rating questionnaire. The app is a general-purpose creative
  tool; user-generated content is possible, so answer accordingly.
- **Not directed at children.** Set the target audience to adults / general; do not
  enroll in Designed for Families unless you add the required safeguards.
- If you enable generative AI, disclose that outputs are AI-generated and add any
  required AI-content disclosures for your region.

## 6. Account deletion (required for Play if account creation exists)

Play requires an in-app or web path to delete the account **and** its data. Current
state: projects/backups are deletable in-app, but a full **account-deletion** flow is
not yet implemented. Before production, add one of:

- An in-app "Delete account" action that calls a Supabase Edge Function to remove the
  user's rows (`projects`, `ai_jobs`, `usage_events`, storage objects) and then the
  `auth.users` record (service-role, server-side only), or
- A web deletion request form backed by the same function.

All user rows already cascade on `auth.users` delete (`on delete cascade`), so removing
the auth user cleans up the relational data; also purge the user's storage bucket prefix.

## 7. Pre-launch device matrix (from docs/ROADMAP.md)

Nothing runtime has been verified on a phone yet. Before a public listing, run:
arm64 Android 8 / 12 / 15; a 4K source; a 10-clip timeline with music + titles + overlays;
low-storage export; background/kill during export; voiceover with mic permission;
landscape on a tablet; a signed-in cloud-backup round-trip; and one real online-AI
generation with provider keys funded.
