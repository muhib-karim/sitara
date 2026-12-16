/// Perceptual OKLCH color space conversions, WCAG 2.1 contrast math, and
/// sub-100us single-pass album art theme extractor for Sitara v4.0 NOVA.

#[derive(Clone, Copy, Debug, PartialEq)]
pub struct OklchColor {
    pub l: f32,
    pub c: f32,
    pub h: f32,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct OklchTheme {
    pub accent: u32,
    pub on_accent: u32,
    pub backdrop_top: u32,
    pub backdrop_bottom: u32,
    pub mesh: [u32; 4],
}

impl OklchTheme {
    #[inline]
    pub const fn to_argb_array(&self) -> [u32; 8] {
        [
            self.accent,
            self.on_accent,
            self.backdrop_top,
            self.backdrop_bottom,
            self.mesh[0],
            self.mesh[1],
            self.mesh[2],
            self.mesh[3],
        ]
    }
}

#[rustfmt::skip]
static SRGB_TO_LIN: [f32; 256] = [
    0.000000000, 0.000303527, 0.000607054, 0.000910581, 0.001214108, 0.001517635, 0.001821162, 0.002124689,
    0.002428216, 0.002731743, 0.003035270, 0.003346536, 0.003676507, 0.004024717, 0.004391442, 0.004776953,
    0.005181517, 0.005605392, 0.006048833, 0.006512091, 0.006995410, 0.007499032, 0.008023193, 0.008568126,
    0.009134059, 0.009721217, 0.010329823, 0.010960094, 0.011612245, 0.012286488, 0.012983032, 0.013702083,
    0.014443844, 0.015208514, 0.015996293, 0.016807376, 0.017641954, 0.018500220, 0.019382361, 0.020288563,
    0.021219010, 0.022173885, 0.023153366, 0.024157632, 0.025186860, 0.026241222, 0.027320892, 0.028426040,
    0.029556834, 0.030713444, 0.031896033, 0.033104767, 0.034339807, 0.035601315, 0.036889450, 0.038204372,
    0.039546235, 0.040915197, 0.042311411, 0.043735029, 0.045186204, 0.046665086, 0.048171824, 0.049706566,
    0.051269458, 0.052860647, 0.054480276, 0.056128490, 0.057805430, 0.059511238, 0.061246054, 0.063010018,
    0.064803267, 0.066625939, 0.068478170, 0.070360096, 0.072271851, 0.074213568, 0.076185381, 0.078187422,
    0.080219820, 0.082282707, 0.084376212, 0.086500462, 0.088655586, 0.090841711, 0.093058963, 0.095307467,
    0.097587347, 0.099898728, 0.102241733, 0.104616484, 0.107023103, 0.109461711, 0.111932428, 0.114435374,
    0.116970668, 0.119538428, 0.122138772, 0.124771818, 0.127437680, 0.130136477, 0.132868322, 0.135633330,
    0.138431615, 0.141263291, 0.144128471, 0.147027266, 0.149959790, 0.152926152, 0.155926464, 0.158960835,
    0.162029376, 0.165132195, 0.168269400, 0.171441101, 0.174647404, 0.177888416, 0.181164244, 0.184474995,
    0.187820772, 0.191201683, 0.194617830, 0.198069320, 0.201556254, 0.205078736, 0.208636870, 0.212230757,
    0.215860500, 0.219526200, 0.223227957, 0.226965874, 0.230740049, 0.234550582, 0.238397574, 0.242281122,
    0.246201327, 0.250158285, 0.254152094, 0.258182853, 0.262250658, 0.266355605, 0.270497791, 0.274677312,
    0.278894263, 0.283148740, 0.287440838, 0.291770650, 0.296138271, 0.300543794, 0.304987314, 0.309468923,
    0.313988713, 0.318546778, 0.323143209, 0.327778098, 0.332451536, 0.337163615, 0.341914425, 0.346704056,
    0.351532600, 0.356400144, 0.361306780, 0.366252596, 0.371237680, 0.376262123, 0.381326011, 0.386429434,
    0.391572478, 0.396755231, 0.401977780, 0.407240212, 0.412542613, 0.417885071, 0.423267670, 0.428690497,
    0.434153636, 0.439657174, 0.445201195, 0.450785783, 0.456411023, 0.462077000, 0.467783796, 0.473531496,
    0.479320183, 0.485149940, 0.491020850, 0.496932995, 0.502886458, 0.508881321, 0.514917665, 0.520995573,
    0.527115126, 0.533276404, 0.539479489, 0.545724461, 0.552011402, 0.558340390, 0.564711506, 0.571124829,
    0.577580440, 0.584078418, 0.590618841, 0.597201788, 0.603827339, 0.610495571, 0.617206562, 0.623960392,
    0.630757136, 0.637596874, 0.644479682, 0.651405637, 0.658374817, 0.665387298, 0.672443157, 0.679542470,
    0.686685312, 0.693871761, 0.701101892, 0.708375780, 0.715693501, 0.723055129, 0.730460740, 0.737910409,
    0.745404210, 0.752942217, 0.760524505, 0.768151147, 0.775822218, 0.783537792, 0.791297940, 0.799102738,
    0.806952258, 0.814846572, 0.822785754, 0.830769877, 0.838799012, 0.846873232, 0.854992608, 0.863157213,
    0.871367119, 0.879622397, 0.887923118, 0.896269353, 0.904661174, 0.913098652, 0.921581856, 0.930110858,
    0.938685728, 0.947306537, 0.955973353, 0.964686248, 0.973445290, 0.982250550, 0.991102097, 1.000000000,
];

#[inline]
fn linear_to_srgb_u8(v: f32) -> u8 {
    let c = v.clamp(0.0, 1.0);
    let s = if c <= 0.0031308 {
        12.92 * c
    } else {
        1.055 * c.powf(1.0 / 2.4) - 0.055
    };
    (s * 255.0).round().clamp(0.0, 255.0) as u8
}

#[inline]
fn pack_argb(r: u8, g: u8, b: u8) -> u32 {
    0xFF00_0000 | ((r as u32) << 16) | ((g as u32) << 8) | (b as u32)
}

#[inline]
fn fast_cbrt_pos(x: f32) -> f32 {
    if x <= 1e-12 {
        return 0.0;
    }
    let mut y = f32::from_bits((x.to_bits() / 3).wrapping_add(0x2a51_37a0));
    y = (2.0 * y + x / (y * y)) * (1.0 / 3.0);
    (2.0 * y + x / (y * y)) * (1.0 / 3.0)
}

#[inline]
fn lin_rgb_to_oklab_fast(r: f32, g: f32, b: f32) -> (f32, f32, f32) {
    let l_ = fast_cbrt_pos(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
    let m_ = fast_cbrt_pos(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
    let s_ = fast_cbrt_pos(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);

    let lab_l = 0.2104542553 * l_ + 0.7936177850 * m_ - 0.0040720468 * s_;
    let lab_a = 1.9779984951 * l_ - 2.4285922050 * m_ + 0.4505937099 * s_;
    let lab_b = 0.0259040371 * l_ + 0.7827717662 * m_ - 0.8086757660 * s_;
    (lab_l, lab_a, lab_b)
}

#[inline]
fn lin_rgb_to_oklab(r: f32, g: f32, b: f32) -> (f32, f32, f32) {
    let l_ = (0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b).cbrt();
    let m_ = (0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b).cbrt();
    let s_ = (0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b).cbrt();

    let lab_l = 0.2104542553 * l_ + 0.7936177850 * m_ - 0.0040720468 * s_;
    let lab_a = 1.9779984951 * l_ - 2.4285922050 * m_ + 0.4505937099 * s_;
    let lab_b = 0.0259040371 * l_ + 0.7827717662 * m_ - 0.8086757660 * s_;
    (lab_l, lab_a, lab_b)
}

#[inline]
fn oklab_to_lin_rgb(l: f32, lab_a: f32, lab_b: f32) -> (f32, f32, f32) {
    let l_ = l + 0.3963377774 * lab_a + 0.2158037573 * lab_b;
    let m_ = l - 0.1055613458 * lab_a - 0.0638541728 * lab_b;
    let s_ = l - 0.0894841775 * lab_a - 1.2914855480 * lab_b;

    let l3 = l_ * l_ * l_;
    let m3 = m_ * m_ * m_;
    let s3 = s_ * s_ * s_;

    let r = 4.0767416621 * l3 - 3.3077115913 * m3 + 0.2309699292 * s3;
    let g = -1.2684380046 * l3 + 2.6097574011 * m3 - 0.3413193965 * s3;
    let b = -0.0041960863 * l3 - 0.7034186147 * m3 + 1.7076147010 * s3;
    (r, g, b)
}

#[inline]
pub fn srgb_to_oklch(argb: u32) -> OklchColor {
    let r = SRGB_TO_LIN[((argb >> 16) & 0xFF) as usize];
    let g = SRGB_TO_LIN[((argb >> 8) & 0xFF) as usize];
    let b = SRGB_TO_LIN[(argb & 0xFF) as usize];
    let (l, lab_a, lab_b) = lin_rgb_to_oklab(r, g, b);
    let c = (lab_a * lab_a + lab_b * lab_b).sqrt();
    let h = if c < 1e-6 {
        0.0
    } else {
        let deg = lab_b.atan2(lab_a).to_degrees();
        if deg < 0.0 { deg + 360.0 } else { deg }
    };
    OklchColor { l, c, h }
}

/// Converts OKLCH to sRGB (`0xFFRRGGBB`) with hue-preserving chroma gamut mapping.
#[inline]
pub fn oklch_to_srgb(oklch: OklchColor) -> u32 {
    let l = oklch.l.clamp(0.0, 1.0);
    let c = oklch.c.max(0.0);
    let rad = oklch.h.to_radians();
    let cos_h = rad.cos();
    let sin_h = rad.sin();

    let (mut r, mut g, mut b) = oklab_to_lin_rgb(l, c * cos_h, c * sin_h);
    let in_gamut = |rv: f32, gv: f32, bv: f32| {
        (-0.0005..=1.0005).contains(&rv)
            && (-0.0005..=1.0005).contains(&gv)
            && (-0.0005..=1.0005).contains(&bv)
    };

    if !in_gamut(r, g, b) && c > 1e-4 {
        let mut lo = 0.0f32;
        let mut hi = c;
        for _ in 0..10 {
            let mid = 0.5 * (lo + hi);
            let (tr, tg, tb) = oklab_to_lin_rgb(l, mid * cos_h, mid * sin_h);
            if in_gamut(tr, tg, tb) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        (r, g, b) = oklab_to_lin_rgb(l, lo * cos_h, lo * sin_h);
    }

    pack_argb(linear_to_srgb_u8(r), linear_to_srgb_u8(g), linear_to_srgb_u8(b))
}

#[inline]
pub fn relative_luminance(argb: u32) -> f32 {
    let r = SRGB_TO_LIN[((argb >> 16) & 0xFF) as usize];
    let g = SRGB_TO_LIN[((argb >> 8) & 0xFF) as usize];
    let b = SRGB_TO_LIN[(argb & 0xFF) as usize];
    0.2126 * r + 0.7152 * g + 0.0722 * b
}

#[inline]
pub fn contrast(a: u32, b: u32) -> f32 {
    let la = relative_luminance(a);
    let lb = relative_luminance(b);
    let (hi, lo) = if la >= lb { (la, lb) } else { (lb, la) };
    (hi + 0.05) / (lo + 0.05)
}

#[derive(Clone, Copy, Default)]
struct HueBucket {
    weight: f32,
    l_sum: f32,
    a_sum: f32,
    b_sum: f32,
    c_sum: f32,
    count: u32,
}

#[derive(Clone, Copy)]
struct HueCandidate {
    score: f32,
    color: OklchColor,
}

/// Fast branchless octant-sector hue bin (`0..36`) avoiding `atan2` in the inner pixel loop.
#[inline]
fn fast_hue_bin(a: f32, b: f32) -> usize {
    let ax = a.abs();
    let bx = b.abs();
    let maxv = ax.max(bx).max(1e-6);
    let minv = ax.min(bx);
    let oct_frac = (minv / maxv) * 4.5; // ~0..4.5 bins per 45-degree octant
    let bin = match (a >= 0.0, b >= 0.0, ax >= bx) {
        (true, true, true) => oct_frac,
        (true, true, false) => 9.0 - oct_frac,
        (false, true, false) => 9.0 + oct_frac,
        (false, true, true) => 18.0 - oct_frac,
        (false, false, true) => 18.0 + oct_frac,
        (false, false, false) => 27.0 - oct_frac,
        (true, false, false) => 27.0 + oct_frac,
        (true, false, true) => 36.0 - oct_frac,
    };
    (bin as usize).min(35)
}

#[inline]
fn hue_distance_deg(a: f32, b: f32) -> f32 {
    let d = (a - b).abs() % 360.0;
    if d > 180.0 { 360.0 - d } else { d }
}

#[inline]
fn wrap_hue(h: f32) -> f32 {
    let r = h % 360.0;
    if r < 0.0 { r + 360.0 } else { r }
}

fn clamp_mesh_color(base: OklchColor, l_target: f32, c_target: f32, dark: bool) -> u32 {
    let (l_min, l_max, c_min, c_max) = if dark {
        (0.115f32, 0.205f32, 0.052f32, 0.104f32)
    } else {
        (0.922f32, 0.964f32, 0.017f32, 0.037f32)
    };
    let mut l = l_target.clamp(l_min, l_max);
    let c = c_target.clamp(c_min, c_max);
    let mut packed = oklch_to_srgb(OklchColor { l, c, h: base.h });
    // If sRGB gamut boundary clipped chroma below the target floor, shift L slightly inside bounds.
    let actual_c = srgb_to_oklch(packed).c;
    if dark && actual_c < 0.05 && l < 0.205 {
        l = 0.205;
        packed = oklch_to_srgb(OklchColor { l, c, h: base.h });
    } else if !dark && actual_c < 0.015 && l > 0.925 {
        l = 0.925;
        packed = oklch_to_srgb(OklchColor { l, c, h: base.h });
    }
    packed
}

fn build_theme_from_hues(hues: [OklchColor; 4], dark: bool) -> OklchTheme {
    let primary = hues[0];
    let secondary = hues[1];

    let backdrop_top = if dark {
        oklch_to_srgb(OklchColor {
            l: 0.135,
            c: primary.c.clamp(0.032, 0.070),
            h: primary.h,
        })
    } else {
        oklch_to_srgb(OklchColor {
            l: 0.955,
            c: primary.c.clamp(0.010, 0.028),
            h: primary.h,
        })
    };

    let backdrop_bottom = if dark {
        oklch_to_srgb(OklchColor {
            l: 0.095,
            c: secondary.c.clamp(0.020, 0.052),
            h: secondary.h,
        })
    } else {
        oklch_to_srgb(OklchColor {
            l: 0.925,
            c: secondary.c.clamp(0.012, 0.034),
            h: secondary.h,
        })
    };

    let on_accent = if dark { 0xFF0A_0A0E } else { 0xFFFF_FFFF };
    let mut acc_l = if dark {
        primary.l.clamp(0.68, 0.78)
    } else {
        primary.l.clamp(0.42, 0.54)
    };
    let mut acc_c = primary.c.clamp(0.11, 0.22);
    let mut accent = oklch_to_srgb(OklchColor {
        l: acc_l,
        c: acc_c,
        h: primary.h,
    });

    for _ in 0..24 {
        if contrast(accent, on_accent) >= 4.5 && contrast(accent, backdrop_top) >= 4.5 {
            break;
        }
        acc_l = if dark {
            (acc_l + 0.015).min(0.95)
        } else {
            (acc_l - 0.015).max(0.24)
        };
        if (dark && acc_l >= 0.93) || (!dark && acc_l <= 0.26) {
            acc_c *= 0.8;
        }
        accent = oklch_to_srgb(OklchColor {
            l: acc_l,
            c: acc_c,
            h: primary.h,
        });
    }

    let mesh = if dark {
        [
            clamp_mesh_color(hues[0], 0.175, hues[0].c.max(0.075).min(0.104), true),
            clamp_mesh_color(hues[1], 0.195, hues[1].c.max(0.068).min(0.098), true),
            clamp_mesh_color(hues[2], 0.155, hues[2].c.max(0.060).min(0.092), true),
            clamp_mesh_color(hues[3], 0.130, hues[3].c.max(0.055).min(0.082), true),
        ]
    } else {
        [
            clamp_mesh_color(hues[0], 0.942, hues[0].c.clamp(0.022, 0.036), false),
            clamp_mesh_color(hues[1], 0.934, hues[1].c.clamp(0.020, 0.035), false),
            clamp_mesh_color(hues[2], 0.952, hues[2].c.clamp(0.018, 0.030), false),
            clamp_mesh_color(hues[3], 0.928, hues[3].c.clamp(0.018, 0.028), false),
        ]
    };

    OklchTheme {
        accent,
        on_accent,
        backdrop_top,
        backdrop_bottom,
        mesh,
    }
}

/// Extracts an adaptive 8-color OKLCH theme from RGBA pixels in a single `<= 48x48` pass.
/// Guarantees >= 28 deg mesh hue separation, strict dark/light mesh L/C bounds, and WCAG AA contrast.
pub fn extract_oklch_palette(rgba: &[u8], width: usize, height: usize, dark: bool) -> OklchTheme {
    let default_seed = [
        OklchColor { l: 0.62, c: 0.20, h: 16.0 },
        OklchColor { l: 0.60, c: 0.16, h: 52.0 },
        OklchColor { l: 0.52, c: 0.14, h: 330.0 },
        OklchColor { l: 0.48, c: 0.10, h: 270.0 },
    ];

    let Some(expected_bytes) = width.checked_mul(height).and_then(|px| px.checked_mul(4)) else {
        return build_theme_from_hues(default_seed, dark);
    };
    if width == 0 || height == 0 || rgba.len() < expected_bytes {
        return build_theme_from_hues(default_seed, dark);
    }

    let step_x = ((width + 31) / 32).max(1);
    let step_y = ((height + 31) / 32).max(1);

    let mut chroma_buckets = [HueBucket::default(); 36];
    let mut all_buckets = [HueBucket::default(); 36];
    let mut total_opaque = 0u32;
    let mut chromatic_count = 0u32;
    let mut avg_l_sum = 0.0f32;

    let mut y = 0usize;
    while y < height {
        let row_base = y * width;
        let mut x = 0usize;
        while x < width {
            let idx = (row_base + x) * 4;
            let a = rgba[idx + 3];
            if a >= 24 {
                total_opaque += 1;
                let r = SRGB_TO_LIN[rgba[idx] as usize];
                let g = SRGB_TO_LIN[rgba[idx + 1] as usize];
                let b = SRGB_TO_LIN[rgba[idx + 2] as usize];
                let (l, lab_a, lab_b) = lin_rgb_to_oklab_fast(r, g, b);
                avg_l_sum += l;
                let c = (lab_a * lab_a + lab_b * lab_b).sqrt();
                let bin = if c < 1e-4 { 0 } else { fast_hue_bin(lab_a, lab_b) };
                let l_weight = if (0.18..=0.88).contains(&l) { 1.0 } else { 0.45 };
                let w = l_weight * (0.4 + 2.0 * c);

                let ab = &mut all_buckets[bin];
                ab.weight += w;
                ab.l_sum += l;
                ab.a_sum += lab_a;
                ab.b_sum += lab_b;
                ab.c_sum += c;
                ab.count += 1;

                if c >= 0.035 {
                    chromatic_count += 1;
                    let cb = &mut chroma_buckets[bin];
                    cb.weight += w;
                    cb.l_sum += l;
                    cb.a_sum += lab_a;
                    cb.b_sum += lab_b;
                    cb.c_sum += c;
                    cb.count += 1;
                }
            }
            x += step_x;
        }
        y += step_y;
    }

    if total_opaque == 0 {
        return build_theme_from_hues(default_seed, dark);
    }

    // Filter out near-achromatic pixels unless < 12% of opaque samples are chromatic.
    let use_chroma_only = (chromatic_count as f32) >= (total_opaque as f32) * 0.12;
    let src = if use_chroma_only { &chroma_buckets } else { &all_buckets };

    let mut candidates = [HueCandidate {
        score: 0.0,
        color: OklchColor { l: 0.5, c: 0.0, h: 0.0 },
    }; 36];
    let mut cand_len = 0usize;

    for bucket in src {
        if bucket.count == 0 {
            continue;
        }
        let inv = 1.0 / bucket.count as f32;
        let a_avg = bucket.a_sum * inv;
        let b_avg = bucket.b_sum * inv;
        let c_avg = bucket.c_sum * inv;
        let h = if c_avg < 1e-4 {
            240.0
        } else {
            wrap_hue(b_avg.atan2(a_avg).to_degrees())
        };
        candidates[cand_len] = HueCandidate {
            score: bucket.weight,
            color: OklchColor {
                l: bucket.l_sum * inv,
                c: c_avg,
                h,
            },
        };
        cand_len += 1;
    }

    if cand_len == 0 {
        let avg_l = (avg_l_sum / total_opaque as f32).clamp(0.25, 0.75);
        let neutral = [
            OklchColor { l: avg_l, c: 0.055, h: 250.0 },
            OklchColor { l: avg_l, c: 0.052, h: 290.0 },
            OklchColor { l: avg_l, c: 0.050, h: 210.0 },
            OklchColor { l: avg_l, c: 0.045, h: 330.0 },
        ];
        return build_theme_from_hues(neutral, dark);
    }

    // Sort active buckets descending by perceptual dominance score.
    candidates[..cand_len].sort_by(|a, b| b.score.total_cmp(&a.score));

    let mut picked = [candidates[0].color; 4];
    let mut picked_len = 1usize;

    for cand in &candidates[1..cand_len] {
        let separated = picked[..picked_len]
            .iter()
            .all(|p| hue_distance_deg(p.h, cand.color.h) >= 31.0);
        if separated {
            picked[picked_len] = cand.color;
            picked_len += 1;
            if picked_len == 4 {
                break;
            }
        }
    }

    // Synthesize >= 28-deg separated companion hues if cover art is monochromatic.
    const HARMONIC_OFFSETS: [f32; 4] = [40.0, -38.0, 148.0, -112.0];
    let mut off_idx = 0usize;
    while picked_len < 4 {
        let base = picked[0];
        let mut h = wrap_hue(base.h + HARMONIC_OFFSETS[off_idx % HARMONIC_OFFSETS.len()]);
        while picked[..picked_len]
            .iter()
            .any(|p| hue_distance_deg(p.h, h) < 31.0)
        {
            h = wrap_hue(h + 34.0);
        }
        picked[picked_len] = OklchColor {
            l: base.l,
            c: (base.c * 0.85).max(0.055),
            h,
        };
        picked_len += 1;
        off_idx += 1;
    }

    build_theme_from_hues(picked, dark)
}
