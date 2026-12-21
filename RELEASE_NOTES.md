# Release Notes

## v1.0.0

### Highlights
- Initial native Android release of **Qr** built 100% natively in **Kotlin (Jetpack Compose + Material 3)** and **Rust (JNI / `cargo-ndk`)** with zero WebView anywhere in the app.
- Full offline-first migration of all **222 curated QR artworks**, `General Sans` typography, atmospheric lilac backdrop, and interactive QR Studio tools.

### Features
- **3D Kinetic QR Gallery (`HomeScreen`):**
  - All 222 persistent artworks rendered simultaneously across 5 morphable 3D formations: **Spiral**, **Orbit**, **Helix**, **Tunnel**, and **Wave**.
  - 3-layer depth architecture with back-layer fog, centered hero heading (`Turn your QR code into art.`), and foreground parallax cards.
  - Native touch drag, inertial fling scrolling, pinch-to-zoom, subtle device tilt parallax, and hardware keyboard navigation (`1`–`5`, arrow keys, `Enter`, `Escape`).
- **Lightbox & Quick Browse (`ALL 222` & `ABOUT`):**
  - Full-screen Lightbox with razor-sharp `640×640` scannable cards, horizontal swipe + `← PREV` / `NEXT →` wrap-around navigation, neighbor preloading, and one-tap **Edit this** into QR Studio.
  - Searchable **ALL 222** grid browser and **About** sheet.
- **Native QR Studio (`StudioScreen`):**
  - Live interactive preview with direct touch dragging for `03 SUBJECT` mask repositioning (`Ellipse`, `Rectangle`, or `Off`).
  - Full image transform & per-pixel filters (`Zoom`, `Position X/Y`, `Brightness`, `Contrast`, `Saturation`, `Opacity`), soft-edge subject masking, dot density controls, and `6×6` subpixel luma-aware **Scan protection**.
  - Live native Rust `rqrr` multi-scale readability validation (`360px`, `240px`, `170px`) with instant contrast warnings.
  - **CARD** and perforated scalloped **STAMP** output modes across `1×` (`703px`) through `8×` (`5,772px`) PNG export directly to `Pictures/Qr` via `MediaStore` plus Android Share Sheet support.
  - Complete 8-item FAQ accordion processed 100% on device.

### Performance & Architecture
- **Rust Native Engine (`rust-qr-engine`):** EC Level H QR matrix generation (`qrcode`), zero-copy `ByteBuffer` RGBA preview rendering, `5,772px` streaming PNG export, and native `rqrr` scannability verification compiled for `arm64-v8a` and `armeabi-v7a`.
- **60–120fps Compose Loop:** `withFrameNanos` animation loop with zero-allocation primitive buffers, frustum/alpha culling, pre-rounded LRU thumbnail caching, and automatic lifecycle pausing.

### Technical Details
- **Package Name (`applicationId`):** `com.ikylalok.Qr`
- **Minimum / Target SDK:** Android 8.0 (API 26) / Android 15 (API 35)
- **ABIs:** `arm64-v8a`, `armeabi-v7a`
