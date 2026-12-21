# Release Notes

## v1.0.1

### Highlights
- **Effortless, Ultra-Smooth Mobile Scrolling:** Re-engineered touch tracking and inertial fling physics for one-handed phone use with silky, frame-rate-independent momentum across 60Hz, 90Hz, and 120Hz displays.
- **Portrait-Optimized 3D Gallery:** Re-calibrated all 5 3D formations (**Spiral**, **Orbit**, **Helix**, **Tunnel**, and **Wave**) specifically for tall mobile portrait viewports (`9:19`–`9:21`) with edge-to-edge safe-area centering.

### Scrolling & Touch Improvements
- **Responsive `dp`-Normalized Tracking:** Drag sensitivity now scales cleanly by screen density for light, 1:1 finger tracking from the very first pixel without heaviness.
- **High-Momentum Inertial Fling:** Integrated `VelocityTracker` swipe release velocity into the `withFrameNanos` physics loop with super-linear fast-flick boost, velocity stacking for rapid repeated flicks, and immediate momentum arrest on touch-down.
- **Mode-Specific Navigation:** Added full 360° vertical + horizontal sphere spinning in **Orbit** (cleanly separated from two-finger pinch-to-zoom), effortless vertical ring travel + barrel spin in **Tunnel**, and sweeping ribbon traversal in **Wave**.
- **Directional Thumbnail Warmup:** Proactively prioritizes loading visible and upcoming `thumbs/` bitmaps during fast flings to keep scrolling fluid.

### Mobile 3D Layout Refinements
- **Spiral & Helix:** Tuned portrait radii, vertical pitch, and cards-per-ring (`9` in portrait) so 4–5 lush vertical tiers fit cleanly inside narrow phone widths without edge clipping.
- **Orbit:** Scaled the 222-point Fibonacci sphere radius and default zoom (`-0.18`) specifically for portrait width and balanced near-to-far depth.
- **Tunnel:** Introduced aspect-aware elliptical portal framing so concentric rings fill tall portrait screens top-to-bottom as well as side-to-side.
- **Wave:** Expanded to 6 multi-tier vertical rows with portrait-tuned horizontal amplitude and sinusoidal depth.
- **Safe-Area Centering:** Balanced 3D formations and `"Turn your QR code into art."` around top and bottom `WindowInsets` and navigation chrome.

### Technical Details
- **Version:** `1.0.1` (`versionCode = 2`)
- **Package Name (`applicationId`):** `com.ikylalok.Qr` (signed with the same permanent release certificate as `v1.0.0` for seamless in-place updates)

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
