# Kiyp Keyboard (Android)

**Kiyp** is a high-performance, feature-packed Android IME (Input Method Editor) keyboard built with Kotlin and Jetpack Compose. Designed for seamless typing, rich media expression, and extensive visual customization.

---

## 🚀 Key Features

- **Continuous Gesture / Swipe Typing**:
  - Gboard-grade spatial Dynamic Time Warping (DTW) with continuous interpolation.
  - Multi-touch collision avoidance and real-time canvas swipe trail overlay.
- **Smart NLP & Suggestions**:
  - Hinglish & English dictionary support with frequency-ranked predictions.
  - Next-word context predictions and dynamic word learning.
  - Contextual emoji predictions matching typed words.
- **Gesture Controls**:
  - **Spacebar Trackpad**: Horizontal sliding moves the cursor letter-by-letter with haptic micro-ticks.
  - **Backspace Swipe Delete**: Left swipe selects multiple words backwards with immediate deletion on lift.
- **Quick Sticker (Enter Long-Press & Swipe-Up)**:
  - Transforms typed text into rich media stickers on the fly.
  - Generates transparent 512x512 WebP stickers for WhatsApp & Telegram.
  - Generates 640x640 high-contrast stickers for Instagram Stories/DMs.
- **On-Device Translation**:
  - Offline / on-device translation powered by Google ML Kit.
  - Instant translation toolbar supporting English, Hindi, Spanish, Vietnamese, and more.
- **Emoji & Emoji Kitchen**:
  - Offline searchable emoji database.
  - Built-in Emoji Kitchen fusion support for combining stickers.
- **Deep Theme Customization**:
  - Individual key colors, border radius, elevation, and typography.
  - Per-row width sliders and adaptive superkey scaling (Shift & Backspace auto-balance).
  - Background wallpapers with blur and brightness adjustments.
- **Production Optimized**:
  - Configured with R8/ProGuard code shrinking and resource optimization.
  - ABI-filtered (armeabi-v7a + arm64-v8a) reducing APK size by over 75%.

---

## 🛠️ Tech Stack & Architecture

- **Language**: Kotlin 1.9+
- **UI Framework**: Android Jetpack Compose + Custom Canvas Drawing Overlays
- **Architecture**: Layered MVVM / Clean Architecture (UI -> Logic/NLP -> Repositories)
- **NLP & Gesture**: Custom Trie Dictionary + Dynamic Time Warping (DTW) Algorithm
- **Machine Learning**: Google ML Kit Digital Ink & Translate
- **Storage / Sync**: Room / SQLite + Google Drive REST API integration
- **Media**: Image decoding/encoding (WebP, PNG) via Android Graphics Canvas & FileProvider

---

## 📦 Building the Project

### Prerequisites
- JDK 17+
- Android SDK (API 34)

### Build Commands
```bash
# Run unit tests
./gradlew testDebugUnitTest

# Assemble Debug APK
./gradlew assembleDebug

# Assemble Production Release APK
./gradlew assembleRelease
```
Release APK output path: `app/build/outputs/apk/release/app-release.apk`
