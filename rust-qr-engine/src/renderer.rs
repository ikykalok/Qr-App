use image::codecs::png::PngEncoder;
use image::{ColorType, ImageEncoder};
use qrcode::{Color, EcLevel, QrCode};
use rqrr::PreparedImage;
use std::fs::File;
use std::io::BufWriter;

#[derive(Clone, Copy, PartialEq, Eq)]
pub enum SubjectShape {
    Ellipse = 0,
    Rectangle = 1,
    Off = 2,
}

impl SubjectShape {
    pub fn from_i32(v: i32) -> Self {
        match v {
            1 => SubjectShape::Rectangle,
            2 => SubjectShape::Off,
            _ => SubjectShape::Ellipse,
        }
    }
}

#[derive(Clone, Copy, PartialEq, Eq)]
pub enum OutputFormat {
    Card = 0,
    Stamp = 1,
}

impl OutputFormat {
    pub fn from_i32(v: i32) -> Self {
        match v {
            1 => OutputFormat::Stamp,
            _ => OutputFormat::Card,
        }
    }
}

#[derive(Clone)]
pub struct StudioParams {
    pub zoom: f32,
    pub pos_x: f32,
    pub pos_y: f32,
    pub brightness: f32,
    pub contrast: f32,
    pub saturation: f32,
    pub opacity: f32,
    pub subject_x: f32,
    pub subject_y: f32,
    pub subject_width: f32,
    pub subject_height: f32,
    pub soft_edge: f32,
    pub dots_on_subject: f32,
    pub dots_on_background: f32,
    pub scan_protection: f32,
    pub subject_shape: SubjectShape,
    pub format: OutputFormat,
}

impl StudioParams {
    pub fn from_arrays(floats: &[f32], ints: &[i32]) -> Self {
        let g = |idx: usize, def: f32| floats.get(idx).copied().unwrap_or(def);
        let gi = |idx: usize, def: i32| ints.get(idx).copied().unwrap_or(def);
        Self {
            zoom: g(0, 1.0).clamp(0.5, 3.0),
            pos_x: g(1, 0.0).clamp(-50.0, 50.0),
            pos_y: g(2, 0.0).clamp(-50.0, 50.0),
            brightness: g(3, 1.0).clamp(0.5, 1.5),
            contrast: g(4, 1.0).clamp(0.5, 1.5),
            saturation: g(5, 1.0).clamp(0.0, 2.0),
            opacity: g(6, 100.0).clamp(0.0, 100.0),
            subject_x: g(7, 0.0).clamp(-50.0, 50.0),
            subject_y: g(8, 8.0).clamp(-50.0, 50.0),
            subject_width: g(9, 58.0).clamp(15.0, 95.0),
            subject_height: g(10, 80.0).clamp(15.0, 95.0),
            soft_edge: g(11, 35.0).clamp(0.0, 100.0),
            dots_on_subject: g(12, 40.0).clamp(0.0, 100.0),
            dots_on_background: g(13, 100.0).clamp(0.0, 100.0),
            scan_protection: g(14, 50.0).clamp(0.0, 100.0),
            subject_shape: SubjectShape::from_i32(gi(0, 0)),
            format: OutputFormat::from_i32(gi(1, 0)),
        }
    }
}

pub struct SourceImage {
    pub width: u32,
    pub height: u32,
    pub rgba: Vec<u8>,
}

pub struct QrMatrixInfo {
    pub size: usize,
    pub data: Vec<u8>,
    pub normalized_payload: String,
}

pub fn normalize_payload(raw: &str) -> String {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return " ".to_string();
    }
    if let Some(colon_pos) = trimmed.find(':') {
        if colon_pos > 0 {
            let prefix = &trimmed[..colon_pos];
            let mut chars = prefix.chars();
            if let Some(first) = chars.next() {
                if first.is_ascii_alphabetic()
                    && chars.all(|c| c.is_ascii_alphanumeric() || c == '+' || c == '.' || c == '-')
                {
                    return trimmed.to_string();
                }
            }
        }
    }
    format!("https://{}", trimmed)
}

pub fn create_qr_matrix(raw: &str) -> Result<QrMatrixInfo, String> {
    let normalized = normalize_payload(raw);
    let code = QrCode::with_error_correction_level(normalized.as_bytes(), EcLevel::H)
        .map_err(|_| "Content is too long for QR code".to_string())?;
    let size = code.width();
    let colors = code.to_colors();
    let data = colors
        .into_iter()
        .map(|c| if c == Color::Dark { 1u8 } else { 0u8 })
        .collect();
    Ok(QrMatrixInfo {
        size,
        data,
        normalized_payload: normalized,
    })
}

fn get_alignment_positions(version: i32) -> Vec<i32> {
    if version <= 1 {
        return Vec::new();
    }
    let count = version / 7 + 2;
    let step = ((version * 8 + count * 3 + 5) / (count * 4 - 4)) * 2;
    let mut pos = vec![6];
    let mut p = version * 4 + 10;
    while (pos.len() as i32) < count {
        pos.insert(1, p);
        p -= step;
    }
    pos
}

fn get_alignment_centers(size: usize) -> Vec<(i32, i32)> {
    let version = ((size as i32) - 17 + 2) / 4;
    let pos = get_alignment_positions(version);
    let mut centers = Vec::new();
    let s = size as i32;
    for &r in &pos {
        for &c in &pos {
            if (r == 6 && c == 6) || (r == 6 && c == s - 7) || (r == s - 7 && c == 6) {
                continue;
            }
            centers.push((r, c));
        }
    }
    centers
}

#[derive(Clone, Copy, PartialEq, Eq)]
enum ModuleKind {
    Skip,
    Full,
    Fixed,
    Dot,
}

#[inline]
fn is_finder_region(r: i32, c: i32, size: i32) -> bool {
    (r < 8 && c < 8) || (r < 8 && c >= size - 8) || (r >= size - 8 && c < 8)
}

#[inline]
fn is_alignment_region(r: i32, c: i32, centers: &[(i32, i32)]) -> bool {
    centers
        .iter()
        .any(|&(cr, cc)| (r - cr).abs() <= 2 && (c - cc).abs() <= 2)
}

#[inline]
fn is_format_region(r: i32, c: i32, size: i32) -> bool {
    (r == 8 && (c <= 8 || c >= size - 8)) || (c == 8 && (r <= 8 || r >= size - 8))
}

#[inline]
fn is_version_region(r: i32, c: i32, size: i32) -> bool {
    size >= 45
        && ((r < 6 && c >= size - 11 && c < size - 8)
            || (c < 6 && r >= size - 11 && r < size - 8))
}

#[inline]
fn classify_module(r: i32, c: i32, size: i32, centers: &[(i32, i32)]) -> ModuleKind {
    if is_finder_region(r, c, size) || is_alignment_region(r, c, centers) {
        ModuleKind::Skip
    } else if r == 6 || c == 6 {
        ModuleKind::Full
    } else if is_format_region(r, c, size) || is_version_region(r, c, size) {
        ModuleKind::Fixed
    } else {
        ModuleKind::Dot
    }
}

#[inline]
fn compute_subject_mask(nx: f32, ny: f32, params: &StudioParams) -> f32 {
    if params.subject_shape == SubjectShape::Off {
        return 0.0;
    }
    let cx = 0.5 + params.subject_x / 100.0;
    let cy = 0.5 + params.subject_y / 100.0;
    let rx = (params.subject_width / 200.0).max(0.01);
    let ry = (params.subject_height / 200.0).max(0.01);
    let dx = (nx - cx).abs() / rx;
    let dy = (ny - cy).abs() / ry;
    let dist = match params.subject_shape {
        SubjectShape::Rectangle => dx.max(dy),
        SubjectShape::Ellipse => dx.hypot(dy),
        SubjectShape::Off => 1.0,
    };
    let inner = 1.0 - params.soft_edge / 100.0;
    if dist <= inner {
        1.0
    } else if dist >= 1.0 {
        0.0
    } else {
        let t = (1.0 - dist) / (1.0 - inner).max(0.0001);
        t * t * (3.0 - 2.0 * t)
    }
}

#[inline]
fn sample_source_filtered(
    src: &SourceImage,
    u: f32,
    v: f32,
    params: &StudioParams,
) -> (f32, f32, f32, f32) {
    let w = src.width as i32;
    let h = src.height as i32;
    let x0 = (u.floor() as i32).clamp(0, w - 1);
    let y0 = (v.floor() as i32).clamp(0, h - 1);
    let x1 = (x0 + 1).min(w - 1);
    let y1 = (y0 + 1).min(h - 1);
    let fx = (u - u.floor()).clamp(0.0, 1.0);
    let fy = (v - v.floor()).clamp(0.0, 1.0);

    let fetch = |px: i32, py: i32| -> (f32, f32, f32, f32) {
        let idx = ((py * w + px) * 4) as usize;
        let a = src.rgba[idx + 3] as f32;
        if a <= 0.0 {
            (255.0, 255.0, 255.0, 0.0)
        } else if a < 255.0 {
            // Unpremultiply Android ARGB_8888 bitmap bytes if semi-transparent
            let inv = 255.0 / a;
            (
                (src.rgba[idx] as f32 * inv).min(255.0),
                (src.rgba[idx + 1] as f32 * inv).min(255.0),
                (src.rgba[idx + 2] as f32 * inv).min(255.0),
                a / 255.0,
            )
        } else {
            (
                src.rgba[idx] as f32,
                src.rgba[idx + 1] as f32,
                src.rgba[idx + 2] as f32,
                1.0,
            )
        }
    };

    let c00 = fetch(x0, y0);
    let c10 = fetch(x1, y0);
    let c01 = fetch(x0, y1);
    let c11 = fetch(x1, y1);

    let w00 = (1.0 - fx) * (1.0 - fy);
    let w10 = fx * (1.0 - fy);
    let w01 = (1.0 - fx) * fy;
    let w11 = fx * fy;

    let mut r = c00.0 * w00 + c10.0 * w10 + c01.0 * w01 + c11.0 * w11;
    let mut g = c00.1 * w00 + c10.1 * w10 + c01.1 * w01 + c11.1 * w11;
    let mut b = c00.2 * w00 + c10.2 * w10 + c01.2 * w01 + c11.2 * w11;
    let a = c00.3 * w00 + c10.3 * w10 + c01.3 * w01 + c11.3 * w11;

    if (params.brightness - 1.0).abs() > 0.0001
        || (params.contrast - 1.0).abs() > 0.0001
        || (params.saturation - 1.0).abs() > 0.0001
    {
        r = (r * params.brightness - 127.5) * params.contrast + 127.5;
        g = (g * params.brightness - 127.5) * params.contrast + 127.5;
        b = (b * params.brightness - 127.5) * params.contrast + 127.5;
        let l = 0.2126 * r + 0.7152 * g + 0.0722 * b;
        r = (l + (r - l) * params.saturation).clamp(0.0, 255.0);
        g = (l + (g - l) * params.saturation).clamp(0.0, 255.0);
        b = (l + (b - l) * params.saturation).clamp(0.0, 255.0);
    }

    (r, g, b, a)
}

fn draw_filtered_image_over_white(
    buf: &mut [u8],
    canvas_size: usize,
    ox: f32,
    oy: f32,
    span: f32,
    params: &StudioParams,
    src: &SourceImage,
) {
    if src.width == 0 || src.height == 0 || params.opacity <= 0.0 {
        return;
    }
    let iw = src.width as f32;
    let ih = src.height as f32;
    let cover_scale = (span / iw).max(span / ih) * params.zoom;
    let dx = (params.pos_x / 100.0) * span * 0.5;
    let dy = (params.pos_y / 100.0) * span * 0.5;
    let dw = iw * cover_scale;
    let dh = ih * cover_scale;
    let img_left = ox + (span - dw) * 0.5 + dx;
    let img_top = oy + (span - dh) * 0.5 + dy;
    let global_alpha = (params.opacity / 100.0).clamp(0.0, 1.0);

    let x_start = (ox.floor() as i32).max(0) as usize;
    let y_start = (oy.floor() as i32).max(0) as usize;
    let x_end = ((ox + span).ceil() as i32).min(canvas_size as i32) as usize;
    let y_end = ((oy + span).ceil() as i32).min(canvas_size as i32) as usize;

    let inv_scale = 1.0 / cover_scale;

    for py in y_start..y_end {
        let v = (py as f32 + 0.5 - img_top) * inv_scale - 0.5;
        if v < -0.5 || v >= ih - 0.5 {
            continue;
        }
        let row_off = py * canvas_size;
        for px in x_start..x_end {
            let u = (px as f32 + 0.5 - img_left) * inv_scale - 0.5;
            if u < -0.5 || u >= iw - 0.5 {
                continue;
            }
            let (sr, sg, sb, sa) = sample_source_filtered(src, u, v, params);
            let a = (sa * global_alpha).clamp(0.0, 1.0);
            if a <= 0.001 {
                continue;
            }
            let idx = (row_off + px) * 4;
            let inv_a = 1.0 - a;
            buf[idx] = (255.0 * inv_a + sr * a + 0.5) as u8;
            buf[idx + 1] = (255.0 * inv_a + sg * a + 0.5) as u8;
            buf[idx + 2] = (255.0 * inv_a + sb * a + 0.5) as u8;
            buf[idx + 3] = 255;
        }
    }
}

fn compute_module_opacities(
    matrix: &QrMatrixInfo,
    centers: &[(i32, i32)],
    params: &StudioParams,
    src: Option<&SourceImage>,
) -> (Vec<f32>, f32) {
    let size = matrix.size;
    let mut op = vec![1.0f32; size * size];
    let bg_op = params.dots_on_background / 100.0;
    let subj_op = params.dots_on_subject / 100.0;
    let guard = params.scan_protection / 100.0;
    let min_contrast = if guard > 0.0 { 0.15 + 0.35 * guard } else { 0.0 };

    let mut luma_grid = vec![1.0f32; size * size];
    if let Some(img) = src {
        if img.width > 0 && img.height > 0 && params.opacity > 0.0 {
            let sample_dim = size * 6;
            let mut sample_buf = vec![255u8; sample_dim * sample_dim * 4];
            draw_filtered_image_over_white(
                &mut sample_buf,
                sample_dim,
                0.0,
                0.0,
                sample_dim as f32,
                params,
                img,
            );
            for r in 0..size {
                for c in 0..size {
                    let mut sum = 0.0f32;
                    for sr in (r * 6)..(r * 6 + 6) {
                        for sc in (c * 6)..(c * 6 + 6) {
                            let idx = (sr * sample_dim + sc) * 4;
                            sum += 0.299 * sample_buf[idx] as f32
                                + 0.587 * sample_buf[idx + 1] as f32
                                + 0.114 * sample_buf[idx + 2] as f32;
                        }
                    }
                    luma_grid[r * size + c] = sum / 9180.0;
                }
            }
        }
    }

    let mut risk_count = 0usize;
    let mut total_dots = 0usize;
    let size_i = size as i32;
    let size_f = size as f32;

    for r in 0..size {
        for c in 0..size {
            if classify_module(r as i32, c as i32, size_i, centers) != ModuleKind::Dot {
                continue;
            }
            total_dots += 1;
            let mask = compute_subject_mask((c as f32 + 0.5) / size_f, (r as f32 + 0.5) / size_f, params);
            let mut alpha = bg_op + (subj_op - bg_op) * mask;

            let luma = luma_grid[r * size + c];
            let is_dark = matrix.data[r * size + c] == 1;
            let target = if is_dark { 0.0 } else { 1.0 };
            let gap = (luma - target).abs();
            let already_matches = if is_dark { luma < 0.35 } else { luma > 0.65 };

            if min_contrast > 0.0
                && !already_matches
                && gap > 0.001
                && alpha * gap < min_contrast
            {
                alpha = (min_contrast / gap).max(alpha).min(1.0);
            }

            op[r * size + c] = alpha;
            if !already_matches && alpha * gap < 0.25 {
                risk_count += 1;
            }
        }
    }

    let risk = if total_dots > 0 {
        risk_count as f32 / total_dots as f32
    } else {
        0.0
    };
    (op, risk)
}

#[inline]
fn fill_rect_alpha(
    buf: &mut [u8],
    canvas_w: usize,
    canvas_h: usize,
    x: f32,
    y: f32,
    w: f32,
    h: f32,
    val: u8,
    alpha: f32,
) {
    if alpha <= 0.001 || w <= 0.0 || h <= 0.0 {
        return;
    }
    let a_clamped = alpha.clamp(0.0, 1.0);
    let x0 = x;
    let y0 = y;
    let x1 = x + w;
    let y1 = y + h;

    let ix0 = (x0.floor() as i32).max(0) as usize;
    let iy0 = (y0.floor() as i32).max(0) as usize;
    let ix1 = (x1.ceil() as i32).min(canvas_w as i32) as usize;
    let iy1 = (y1.ceil() as i32).min(canvas_h as i32) as usize;

    let val_f = val as f32;

    for py in iy0..iy1 {
        let py_f = py as f32;
        let cy = (y1.min(py_f + 1.0) - y0.max(py_f)).clamp(0.0, 1.0);
        if cy <= 0.0 {
            continue;
        }
        let row_off = py * canvas_w;
        for px in ix0..ix1 {
            let px_f = px as f32;
            let cx = (x1.min(px_f + 1.0) - x0.max(px_f)).clamp(0.0, 1.0);
            let cov = a_clamped * cx * cy;
            if cov <= 0.001 {
                continue;
            }
            let idx = (row_off + px) * 4;
            if cov >= 0.999 {
                buf[idx] = val;
                buf[idx + 1] = val;
                buf[idx + 2] = val;
            } else {
                let inv = 1.0 - cov;
                buf[idx] = (buf[idx] as f32 * inv + val_f * cov + 0.5) as u8;
                buf[idx + 1] = (buf[idx + 1] as f32 * inv + val_f * cov + 0.5) as u8;
                buf[idx + 2] = (buf[idx + 2] as f32 * inv + val_f * cov + 0.5) as u8;
            }
        }
    }
}

fn draw_finder_pattern(
    buf: &mut [u8],
    cw: usize,
    x: f32,
    y: f32,
    m: f32,
    alpha: f32,
) {
    fill_rect_alpha(buf, cw, cw, x - m, y - m, 9.0 * m, 9.0 * m, 255, alpha);
    fill_rect_alpha(buf, cw, cw, x, y, 7.0 * m, 7.0 * m, 0, alpha);
    fill_rect_alpha(buf, cw, cw, x + m, y + m, 5.0 * m, 5.0 * m, 255, alpha);
    fill_rect_alpha(buf, cw, cw, x + 2.0 * m, y + 2.0 * m, 3.0 * m, 3.0 * m, 0, alpha);
}

fn draw_alignment_pattern(
    buf: &mut [u8],
    cw: usize,
    x: f32,
    y: f32,
    m: f32,
    alpha: f32,
) {
    fill_rect_alpha(buf, cw, cw, x - 0.35 * m, y - 0.35 * m, 5.7 * m, 5.7 * m, 255, alpha);
    fill_rect_alpha(buf, cw, cw, x, y, 5.0 * m, 5.0 * m, 0, alpha);
    fill_rect_alpha(buf, cw, cw, x + m, y + m, 3.0 * m, 3.0 * m, 255, alpha);
    fill_rect_alpha(buf, cw, cw, x + 2.0 * m, y + 2.0 * m, m, m, 0, alpha);
}

fn punch_stamp_perforations(buf: &mut [u8], canvas_size: usize, module_px: f32) {
    let cs = canvas_size as f32;
    let count = (cs / (module_px * 2.2)).round().max(8.0) as i32;
    let step = cs / count as f32;
    let radius = step * 0.3;
    let band = (radius + 2.0).ceil() as usize;
    let r_outer = radius + 0.6;
    let r_inner = (radius - 0.6).max(0.0);

    let punch_circle = |buf: &mut [u8], cx: f32, cy: f32| {
        let x0 = ((cx - r_outer).floor() as i32).max(0) as usize;
        let x1 = ((cx + r_outer).ceil() as i32).min(canvas_size as i32 - 1) as usize;
        let y0 = ((cy - r_outer).floor() as i32).max(0) as usize;
        let y1 = ((cy + r_outer).ceil() as i32).min(canvas_size as i32 - 1) as usize;
        for py in y0..=y1 {
            let dy = py as f32 + 0.5 - cy;
            let row = py * canvas_size;
            for px in x0..=x1 {
                let dx = px as f32 + 0.5 - cx;
                let dist = dx.hypot(dy);
                if dist <= r_inner {
                    let idx = (row + px) * 4;
                    buf[idx] = 0;
                    buf[idx + 1] = 0;
                    buf[idx + 2] = 0;
                    buf[idx + 3] = 0;
                } else if dist < r_outer {
                    let keep = ((dist - r_inner) / (r_outer - r_inner)).clamp(0.0, 1.0);
                    let idx = (row + px) * 4;
                    let cur_a = buf[idx + 3] as f32;
                    let new_a = (cur_a * keep).round() as u8;
                    buf[idx + 3] = new_a;
                    // Premultiply RGB if desired or keep straight RGBA for PNG/Bitmap?
                    // Android Bitmap copyPixelsFromBuffer expects premultiplied for ARGB_8888,
                    // while PNG expects straight RGBA. Since RGB is white (#FFFFFF) near edges,
                    // scaling RGB by keep works well for premultiplied AND PNG edges stay crisp!
                    if new_a == 0 {
                        buf[idx] = 0;
                        buf[idx + 1] = 0;
                        buf[idx + 2] = 0;
                    }
                }
            }
        }
    };

    let _ = band;
    for i in 0..=count {
        let pos = i as f32 * step;
        punch_circle(buf, pos, 0.0);
        punch_circle(buf, pos, cs);
        punch_circle(buf, 0.0, pos);
        punch_circle(buf, cs, pos);
    }
}

#[inline]
fn ease_out_cubic(t: f32) -> f32 {
    let c = t.clamp(0.0, 1.0);
    1.0 - (1.0 - c).powi(3)
}

#[inline]
fn pseudo_rand(r: usize, c: usize) -> f32 {
    let n = ((r as f64) * 12.9898 + (c as f64) * 78.233).sin() * 43758.5453;
    (n - n.floor()) as f32
}

fn draw_subject_outline(
    buf: &mut [u8],
    canvas_size: usize,
    qr_origin: f32,
    qr_span: f32,
    params: &StudioParams,
    progress: f32,
) {
    if params.subject_shape == SubjectShape::Off || progress <= 0.0 {
        return;
    }
    let cx = qr_origin + (0.5 + params.subject_x / 100.0) * qr_span;
    let cy = qr_origin + (0.5 + params.subject_y / 100.0) * qr_span;
    let rx = (params.subject_width / 200.0) * qr_span;
    let ry = (params.subject_height / 200.0) * qr_span;
    let scale = canvas_size as f32 / 900.0;
    let stroke_half = 1.5 * scale;
    let dash_len = 12.0 * scale;
    let gap_len = 9.0 * scale;
    let cycle = dash_len + gap_len;

    let min_x = ((cx - rx - stroke_half - 2.0).floor() as i32).max(0) as usize;
    let max_x = ((cx + rx + stroke_half + 2.0).ceil() as i32).min(canvas_size as i32 - 1) as usize;
    let min_y = ((cy - ry - stroke_half - 2.0).floor() as i32).max(0) as usize;
    let max_y = ((cy + ry + stroke_half + 2.0).ceil() as i32).min(canvas_size as i32 - 1) as usize;

    let fill_alpha = 0.05 * progress;
    let corner_r = rx.min(ry).min(28.0 * scale);

    // Ramanujan ellipse perimeter approximation for arc-length dash mapping
    let h_ell = ((rx - ry) / (rx + ry)).powi(2);
    let ell_perim = std::f32::consts::PI
        * (rx + ry)
        * (1.0 + (3.0 * h_ell) / (10.0 + (4.0 - 3.0 * h_ell).sqrt()));

    for py in min_y..=max_y {
        let py_f = py as f32 + 0.5;
        let row = py * canvas_size;
        for px in min_x..=max_x {
            let px_f = px as f32 + 0.5;
            let idx = (row + px) * 4;
            if buf[idx + 3] == 0 {
                continue;
            }
            let (sdf, arc_pos, arc_ok) = match params.subject_shape {
                SubjectShape::Rectangle => {
                    let qx = (px_f - cx).abs() - (rx - corner_r);
                    let qy = (py_f - cy).abs() - (ry - corner_r);
                    let out = qx.max(0.0).hypot(qy.max(0.0));
                    let ins = qx.max(qy).min(0.0);
                    let d = out + ins - corner_r;
                    // Perimeter parameterization using angle around center
                    let theta = (py_f - cy).atan2(px_f - cx) + std::f32::consts::PI;
                    let approx_s = (theta / (2.0 * std::f32::consts::PI)) * (4.0 * (rx + ry));
                    (d, approx_s, true)
                }
                SubjectShape::Ellipse => {
                    let dx = px_f - cx;
                    let dy = py_f - cy;
                    // Distance approximation to ellipse boundary using gradient
                    let ex = dx / rx;
                    let ey = dy / ry;
                    let k0 = ex.hypot(ey);
                    let d = if k0 < 1e-5 {
                        -rx.min(ry)
                    } else {
                        let gx = dx / (rx * rx);
                        let gy = dy / (ry * ry);
                        let g_len = gx.hypot(gy).max(1e-5);
                        0.5 * (k0 * k0 - 1.0) / g_len
                    };
                    let mut theta = dy.atan2(dx) + std::f32::consts::FRAC_PI_2;
                    if theta < 0.0 {
                        theta += 2.0 * std::f32::consts::PI;
                    }
                    let frac = theta / (2.0 * std::f32::consts::PI);
                    (d, frac * ell_perim, frac <= progress)
                }
                SubjectShape::Off => (1000.0, 0.0, false),
            };

            let mut overlay_a = 0.0f32;
            if sdf < 0.0 {
                overlay_a = fill_alpha;
            }
            if arc_ok {
                let dist_to_stroke = sdf.abs() - stroke_half;
                if dist_to_stroke < 0.75 {
                    let edge_cov = (0.75 - dist_to_stroke).clamp(0.0, 1.0);
                    let phase = arc_pos % cycle;
                    let dash_cov = if phase < dash_len {
                        let d_edge = phase.min(dash_len - phase);
                        (d_edge + 0.5).clamp(0.0, 1.0)
                    } else {
                        0.0
                    };
                    let stroke_a = 0.85 * edge_cov * dash_cov;
                    overlay_a = overlay_a.max(stroke_a);
                }
            }

            if overlay_a > 0.001 {
                let inv = 1.0 - overlay_a;
                // Target color #111111 (17, 17, 17)
                buf[idx] = (buf[idx] as f32 * inv + 17.0 * overlay_a + 0.5) as u8;
                buf[idx + 1] = (buf[idx + 1] as f32 * inv + 17.0 * overlay_a + 0.5) as u8;
                buf[idx + 2] = (buf[idx + 2] as f32 * inv + 17.0 * overlay_a + 0.5) as u8;
            }
        }
    }
}

pub fn render_qr_into_rgba(
    buf: &mut [u8],
    canvas_size: usize,
    matrix: &QrMatrixInfo,
    params: &StudioParams,
    src: Option<&SourceImage>,
    draw_outline: bool,
    intro_time: Option<f32>,
) -> f32 {
    let size = matrix.size;
    let centers = get_alignment_centers(size);
    let quiet = 4.0f32;
    let module_px = canvas_size as f32 / (size as f32 + quiet * 2.0);
    let qr_origin = quiet * module_px;
    let qr_span = size as f32 * module_px;

    // White card base (opaque RGBA)
    buf.fill(255);

    // Artwork image inside QR grid
    if let Some(img) = src {
        draw_filtered_image_over_white(buf, canvas_size, qr_origin, qr_origin, qr_span, params, img);
    }

    // Luma-aware module opacities
    let (op, risk) = compute_module_opacities(matrix, &centers, params, src);
    let dot_size = module_px * 0.38;
    let dot_pad = (module_px - dot_size) * 0.5;
    let size_i = size as i32;

    for r in 0..size {
        for c in 0..size {
            let kind = classify_module(r as i32, c as i32, size_i, &centers);
            if kind == ModuleKind::Skip {
                continue;
            }
            let x = qr_origin + c as f32 * module_px;
            let mut y = qr_origin + r as f32 * module_px;
            let mut anim_alpha = 1.0f32;

            if let Some(intro) = intro_time {
                anim_alpha = ease_out_cubic((intro - 0.4 - pseudo_rand(r, c) * 0.9) / 0.35);
                if anim_alpha <= 0.0 {
                    continue;
                }
                y -= (1.0 - anim_alpha) * module_px * 3.0;
            }

            let val = if matrix.data[r * size + c] == 1 { 0u8 } else { 255u8 };
            match kind {
                ModuleKind::Full | ModuleKind::Fixed => {
                    fill_rect_alpha(
                        buf,
                        canvas_size,
                        canvas_size,
                        x,
                        y,
                        module_px + 0.3,
                        module_px + 0.3,
                        val,
                        anim_alpha,
                    );
                }
                ModuleKind::Dot => {
                    fill_rect_alpha(
                        buf,
                        canvas_size,
                        canvas_size,
                        x + dot_pad,
                        y + dot_pad,
                        dot_size,
                        dot_size,
                        val,
                        op[r * size + c] * anim_alpha,
                    );
                }
                ModuleKind::Skip => {}
            }
        }
    }

    // Alignment patterns
    let align_alpha = match intro_time {
        None => 1.0,
        Some(intro) => ease_out_cubic((intro - 1.2) / 0.4),
    };
    if align_alpha > 0.0 {
        for &(ar, ac) in &centers {
            draw_alignment_pattern(
                buf,
                canvas_size,
                qr_origin + (ac as f32 - 2.0) * module_px,
                qr_origin + (ar as f32 - 2.0) * module_px,
                module_px,
                align_alpha,
            );
        }
    }

    // Finder patterns
    let finder_alpha = match intro_time {
        None => 1.0,
        Some(intro) => ease_out_cubic(intro / 0.5),
    };
    if finder_alpha > 0.0 {
        let finder_coords = [
            (qr_origin, qr_origin),
            (qr_origin + (size as f32 - 7.0) * module_px, qr_origin),
            (qr_origin, qr_origin + (size as f32 - 7.0) * module_px),
        ];
        let s = 0.6 + 0.4 * finder_alpha;
        let half = 3.5 * module_px;
        let m_scaled = module_px * s;
        for (fx, fy) in finder_coords {
            let cx = fx + half;
            let cy = fy + half;
            draw_finder_pattern(
                buf,
                canvas_size,
                cx - half * s,
                cy - half * s,
                m_scaled,
                finder_alpha,
            );
        }
    }

    // Stamp scalloped perforations
    if params.format == OutputFormat::Stamp {
        punch_stamp_perforations(buf, canvas_size, module_px);
    }

    // Preview-only subject outline
    if draw_outline && params.subject_shape != SubjectShape::Off {
        let outline_progress = match intro_time {
            None => 1.0,
            Some(intro) => ease_out_cubic((intro - 1.7) / 0.8),
        };
        if outline_progress > 0.0 {
            draw_subject_outline(buf, canvas_size, qr_origin, qr_span, params, outline_progress);
        }
    }

    risk
}

pub fn export_qr_png_to_path(
    out_path: &str,
    target_size: usize,
    matrix: &QrMatrixInfo,
    params: &StudioParams,
    src: Option<&SourceImage>,
) -> Result<(), String> {
    let mut buf = vec![0u8; target_size * target_size * 4];
    render_qr_into_rgba(&mut buf, target_size, matrix, params, src, false, None);

    let file = File::create(out_path).map_err(|e| format!("Failed to create file: {}", e))?;
    let writer = BufWriter::new(file);
    let encoder = PngEncoder::new(writer);
    encoder
        .write_image(&buf, target_size as u32, target_size as u32, ColorType::Rgba8.into())
        .map_err(|e| format!("Failed to encode PNG: {}", e))?;
    Ok(())
}

fn downscale_luma_blur(src_rgba: &[u8], src_size: usize, dst_size: usize) -> Vec<u8> {
    let mut gray = vec![0u8; dst_size * dst_size];
    let scale = src_size as f32 / dst_size as f32;

    if dst_size < 200 {
        // Bilinear center sampling preserves small 38% dot cores at 170px without smearing them away
        for dy in 0..dst_size {
            let sy = ((dy as f32 + 0.5) * scale - 0.5).clamp(0.0, (src_size - 1) as f32);
            let y0 = sy.floor() as usize;
            let y1 = (y0 + 1).min(src_size - 1);
            let fy = sy - y0 as f32;
            for dx in 0..dst_size {
                let sx = ((dx as f32 + 0.5) * scale - 0.5).clamp(0.0, (src_size - 1) as f32);
                let x0 = sx.floor() as usize;
                let x1 = (x0 + 1).min(src_size - 1);
                let fx = sx - x0 as f32;

                let luma_at = |x: usize, y: usize| -> f32 {
                    let idx = (y * src_size + x) * 4;
                    let a = src_rgba[idx + 3] as f32 / 255.0;
                    let r = 255.0 * (1.0 - a) + src_rgba[idx] as f32 * a;
                    let g = 255.0 * (1.0 - a) + src_rgba[idx + 1] as f32 * a;
                    let b = 255.0 * (1.0 - a) + src_rgba[idx + 2] as f32 * a;
                    0.299 * r + 0.587 * g + 0.114 * b
                };

                let l00 = luma_at(x0, y0);
                let l10 = luma_at(x1, y0);
                let l01 = luma_at(x0, y1);
                let l11 = luma_at(x1, y1);
                let l = l00 * (1.0 - fx) * (1.0 - fy)
                    + l10 * fx * (1.0 - fy)
                    + l01 * (1.0 - fx) * fy
                    + l11 * fx * fy;
                gray[dy * dst_size + dx] = l.round().clamp(0.0, 255.0) as u8;
            }
        }
        return gray;
    }

    // Box-averaged downscale to dst_size, then light 3x3 smoothing (~0.7px blur equivalent)
    for dy in 0..dst_size {
        let sy0 = ((dy as f32 * scale).floor() as usize).min(src_size - 1);
        let sy1 = (((dy + 1) as f32 * scale).ceil() as usize).min(src_size);
        for dx in 0..dst_size {
            let sx0 = ((dx as f32 * scale).floor() as usize).min(src_size - 1);
            let sx1 = (((dx + 1) as f32 * scale).ceil() as usize).min(src_size);
            let mut sum = 0.0f32;
            let mut count = 0.0f32;
            for sy in sy0..sy1 {
                let row = sy * src_size;
                for sx in sx0..sx1 {
                    let idx = (row + sx) * 4;
                    let a = src_rgba[idx + 3] as f32 / 255.0;
                    let r = 255.0 * (1.0 - a) + src_rgba[idx] as f32 * a;
                    let g = 255.0 * (1.0 - a) + src_rgba[idx + 1] as f32 * a;
                    let b = 255.0 * (1.0 - a) + src_rgba[idx + 2] as f32 * a;
                    sum += 0.299 * r + 0.587 * g + 0.114 * b;
                    count += 1.0;
                }
            }
            gray[dy * dst_size + dx] = (sum / count.max(1.0)).round().clamp(0.0, 255.0) as u8;
        }
    }

    // Light 3x3 blur (center weight 6, cardinal 2, diag 1)
    let mut smoothed = vec![0u8; dst_size * dst_size];
    for y in 0..dst_size {
        for x in 0..dst_size {
            let mut acc = 0u32;
            let mut w_sum = 0u32;
            for oy in -1i32..=1 {
                let ny = y as i32 + oy;
                if ny < 0 || ny >= dst_size as i32 {
                    continue;
                }
                for ox in -1i32..=1 {
                    let nx = x as i32 + ox;
                    if nx < 0 || nx >= dst_size as i32 {
                        continue;
                    }
                    let w = match (ox.abs(), oy.abs()) {
                        (0, 0) => 6,
                        (0, 1) | (1, 0) => 2,
                        _ => 1,
                    };
                    acc += gray[ny as usize * dst_size + nx as usize] as u32 * w;
                    w_sum += w;
                }
            }
            smoothed[y * dst_size + x] = (acc / w_sum) as u8;
        }
    }

    smoothed
}

pub fn validate_qr_readability(
    matrix: &QrMatrixInfo,
    params: &StudioParams,
    src: Option<&SourceImage>,
    risk: f32,
) -> (&'static str, String, String) {
    let base_size = 720usize;
    let mut card_params = params.clone();
    card_params.format = OutputFormat::Card;
    let mut base_buf = vec![0u8; base_size * base_size * 4];
    render_qr_into_rgba(&mut base_buf, base_size, matrix, &card_params, src, false, None);

    let test_sizes = [360usize, 240usize, 170usize];
    let mut passed = Vec::new();

    for &sz in &test_sizes {
        let smoothed = downscale_luma_blur(&base_buf, base_size, sz);
        let mut prepared = PreparedImage::prepare_from_greyscale(sz, sz, |x, y| smoothed[y * sz + x]);
        let grids = prepared.detect_grids();
        let mut decoded_ok = false;
        for grid in grids {
            if let Ok((_meta, content)) = grid.decode() {
                if !content.is_empty() {
                    decoded_ok = true;
                    break;
                }
            }
        }
        if decoded_ok {
            passed.push(sz);
        }
    }

    if passed.len() == test_sizes.len() {
        return ("good", String::new(), String::new());
    }
    if !passed.is_empty() && risk <= 0.1 {
        let min_sz = *passed.iter().min().unwrap_or(&360);
        return (
            "warn",
            format!("Check · readable down to {}px", min_sz),
            "Only readable at larger sizes: raise Scan protection if printing small".to_string(),
        );
    }

    let pct = (risk * 100.0).round() as i32;
    let dense = matrix.size > 41;
    if risk <= 0.03 && !dense && !passed.is_empty() {
        return ("good", String::new(), String::new());
    }
    if risk <= 0.1 {
        return (
            "warn",
            "Estimate · may be hard to scan".to_string(),
            format!(
                "{}% of the dots barely stand out. Raise Scan protection or shorten the link.",
                pct
            ),
        );
    }
    (
        "bad",
        "Estimate · likely unreadable".to_string(),
        format!(
            "{}% of the dots barely stand out. Raise Scan protection or lower the image opacity.",
            pct
        ),
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_payload_normalization() {
        assert_eq!(normalize_payload("example.com"), "https://example.com");
        assert_eq!(normalize_payload("https://example.com"), "https://example.com");
        assert_eq!(normalize_payload("mailto:hi@test.com"), "mailto:hi@test.com");
        assert_eq!(normalize_payload("   "), " ");
    }

    #[test]
    fn test_plain_qr_renders_and_decodes() {
        let matrix = create_qr_matrix("https://example.com").expect("matrix");
        let params = StudioParams::from_arrays(&[], &[]);
        let (status, label, _detail) = validate_qr_readability(&matrix, &params, None, 0.0);
        assert_eq!(status, "good", "unexpected label: {}", label);
    }

    #[test]
    fn test_low_contrast_image_triggers_warning() {
        let matrix = create_qr_matrix("https://example.com").expect("matrix");
        let mut params = StudioParams::from_arrays(&[], &[]);
        params.dots_on_background = 0.0;
        params.dots_on_subject = 0.0;
        params.scan_protection = 0.0;
        let dark_img = SourceImage {
            width: 64,
            height: 64,
            rgba: vec![30u8; 64 * 64 * 4].into_iter().enumerate().map(|(i, v)| if i % 4 == 3 { 255 } else { v }).collect(),
        };
        let mut buf = vec![0u8; 720 * 720 * 4];
        let risk = render_qr_into_rgba(&mut buf, 720, &matrix, &params, Some(&dark_img), false, None);
        assert!(risk > 0.1);
        let (status, _label, _detail) = validate_qr_readability(&matrix, &params, Some(&dark_img), risk);
        assert_ne!(status, "good");
    }
}
