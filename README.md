# FolioPulse — Android E-Reader, Kindle Cloud & Curated RSS News App

FolioPulse is a Kotlin + Jetpack Compose (Material 3) Android app combining a native offline e-reader, legitimate Amazon Kindle access, and a curated RSS/Atom newsstand covering **Tech, Auto, Gaming, and Space** news.

## Features

### 1. Native E-Reader (`Library` tab)
- **Supported formats**: DRM-free `EPUB`, `PDF`, `Markdown (.md)`, `HTML`, and `Plain Text (.txt)` imported via Android's Storage Access Framework.
- **Bundled starter shelf**: Auto-seeds a real multi-chapter EPUB welcome guide (*Welcome to FolioPulse*) and a spaceflight sample book (*Orbital Horizons*) on first launch.
- **Typography Studio**: Switch between **Paper**, **Sepia**, **Slate Dark**, and **AMOLED** reading themes; **Serif**, **Sans-Serif**, and **Monospace** fonts; adjustable font size (14–28sp), line spacing (1.2x–2.1x), and horizontal margins.
- **Navigation & Progress**: Persistent reading progress saved in Room, chapter Table of Contents, Bookmarks drawer, and a native zoomable Android `PdfRenderer` for PDFs.

### 2. Amazon Kindle Access (`Kindle` tab)
> Amazon Kindle books are DRM-protected and Amazon does not expose a third-party API to download or decrypt Kindle files. FolioPulse provides legitimate, DRM-compliant access in two ways:
- **Embedded Kindle Cloud Reader**: Sign in directly to your official Amazon account (`read.amazon.com`, `read.amazon.ca`, `read.amazon.co.uk`, `read.amazon.de`, `read.amazon.com.au`, `read.amazon.co.jp`) with persistent session cookies, a Desktop/Tablet User-Agent toggle, and optional **Warm Sepia** or **Night Dim** reading overlay filters.
- **One-Tap Kindle App Launcher**: Detects if the official Amazon Kindle app (`com.amazon.kindle`) is installed and launches it directly (or opens its Google Play listing).

### 3. Curated Tech, Auto, Gaming & Space News (`News` & `Feeds` tabs)
- **Preloaded curated feeds**:
  - **Tech**: Ars Technica, The Verge, Hacker News, TechCrunch
  - **Auto**: Motor1, Car and Driver, Jalopnik, Electrek
  - **Gaming**: IGN, PC Gamer, Eurogamer, Kotaku
  - **Space**: NASA Breaking News, Space.com, NASASpaceFlight, Ars Technica Space
- **Custom RSS & Atom 1.0**: Subscribe to any RSS 2.0 or Atom feed URL with auto-title detection, enable/disable individual sources, and import/export **OPML 2.0**.
- **Distraction-free Article Reader**: Shares your e-reader theme & typography settings, caches articles offline in Room, supports **Save for Later**, and includes a **Full Reader View** HTML extractor for feeds that only publish short teasers.

## Building & Installing

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build signed release APK (requires keystore.properties or KEYSTORE_* env vars)
./gradlew assembleRelease

# Install to a connected Android device/emulator
adb install app/build/outputs/apk/release/app-release.apk
```

### Release Signing Configuration

Create a local `keystore.properties` file in the project root (gitignored) or set `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` environment variables:

```properties
storeFile=/path/to/your-release-key.jks
storePassword=your-store-password
keyAlias=foliopulse
keyPassword=your-key-password
```

### Automated GitHub Releases (GitHub Actions)

Pushing a version tag (e.g. `git tag v1.0.1 && git push origin v1.0.1`) or running the **Build & Publish Signed Release APK** workflow manually in GitHub Actions automatically runs unit tests, builds & verifies the signed release APK, and attaches `FolioPulse-<tag>-release.apk` (plus its `.sha256` checksum) to the GitHub Release.

To keep the same signing certificate across all future updates (recommended so Android lets you upgrade in place without uninstalling), add these four repository secrets under **Settings → Secrets and variables → Actions**:
- `KEYSTORE_BASE64`: Base64-encoded contents of your `.jks` keystore (`base64 -w 0 your-key.jks`)
- `KEYSTORE_PASSWORD`: Keystore password
- `KEY_ALIAS`: Key alias (e.g. `foliopulse`)
- `KEY_PASSWORD`: Key password

Or open the `FolioPulse` folder directly in Android Studio (Ladybug or newer, JDK 17+, Android SDK 35).
