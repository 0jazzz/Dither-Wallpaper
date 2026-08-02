# Reactive Dither Wallpaper for Android 📱✨

A high-performance, battery-efficient, and visually captivating **Reactive Live Wallpaper engine for Android** (phones, tablets, foldables). Ported from the native Linux Wayland engine and powered by **OpenGL ES 2.0 / GLSL fragment shaders**.

![Dither Wallpaper Banner](app/src/main/res/drawable/ic_launcher.xml)

---

## Features

- **Hardware Pixel-Locked Dithering**: Maps an **8x8 Bayer Matrix** directly to physical device pixel coordinates (`gl_FragCoord.xy`) for a crisp retro/cyberpunk dither aesthetic.
- **Spline Touch Trails & Tap Ripples**: Dynamic fluid density physics creating smooth gaussian trails behind touch movement and expanding radial wave ripples on tap.
- **Universal Resolution & Aspect Ratio Support**: Automatically calculates aspect-ratio compensation (`uResolution.x / uResolution.y`), guaranteeing perfect circular ripples on phones (16:9, 19.5:9, 20:9), tablets (4:3, 16:10), and foldables in portrait and landscape orientations.
- **Multiple Color Palettes**:
  - ⬛ **Classic Monochrome**: High-contrast classic dither.
  - 💖 **Cyberpunk Neon**: Pink & Cyan synthwave hues.
  - 🌿 **Emerald Matrix**: Retro green terminal glow.
  - 🟧 **OLED Amber Gold**: Deep black battery-saving gold.
- **OS-Wide Touch Tracker (Optional Accessibility Service)**: Allows touch trails and tap ripples to respond to your finger gestures even when interacting inside other Android applications.
- **Battery & Memory Optimized**: Pauses rendering loop on screen sleep (`onVisibilityChanged`), zero unnecessary heap allocations in render loop, ~18MB RAM footprint.

---

## Repository Structure

```
Dither-Wallpaper-Android/
├── app/
│   ├── src/main/assets/shaders/
│   │   ├── dither.vert         # Vertex shader
│   │   └── dither.frag         # 8x8 Bayer GLSL ES 2.0 Fragment shader
│   ├── src/main/java/com/dither/wallpaper/
│   │   ├── DitherWallpaperService.kt    # Android Live Wallpaper Service
│   │   ├── GLWallpaperEngine.kt         # Custom EGL rendering engine
│   │   ├── DitherGLRenderer.kt          # OpenGL ES 2.0 Shader pipeline
│   │   ├── TouchPhysicsEngine.kt        # Spline trails & ripple physics
│   │   ├── AccessibilityTouchTracker.kt # Opt-in OS touch tracking
│   │   └── MainActivity.kt              # Configuration & Live Preview UI
│   └── src/main/AndroidManifest.xml
├── build.gradle.kts
└── settings.gradle.kts
```

---

## How to Build & Install

### Requirements
- Android Studio Jellyfish / Ladybug or Gradle 8.4+
- Android SDK 24+ (Android 7.0 Nougat to Android 15+)

### Building APK
```bash
# Clone the repository
git clone https://github.com/your-username/Dither-Wallpaper-Android.git
cd Dither-Wallpaper-Android

# Build Debug APK
./gradlew assembleDebug

# Build Release APK
./gradlew assembleRelease
```
The compiled APK will be located at `app/build/outputs/apk/debug/app-debug.apk`.

---

## License
MIT License - Free to modify, release, and distribute!
