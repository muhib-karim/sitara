#include <metal_stdlib>
using namespace metal;

static inline float sitaraSmootherStep(float e0, float e1, float x) {
    float t = clamp((x - e0) / (e1 - e0), 0.0f, 1.0f);
    return t * t * t * (t * (t * 6.0f - 15.0f) + 10.0f);
}

static inline float sitaraRadialPool(float2 p, float2 c, float r) {
    return 1.0f - sitaraSmootherStep(0.0f, 1.0f, length(p - c) / max(r, 0.001f));
}

[[ stitchable ]] half4 sitaraAtmosphere(
    float2 position,
    half4 currentColor,
    float2 size,
    float time,
    float energy,
    float isDark,
    half4 baseCol,
    half4 c1,
    half4 c2,
    half4 c3,
    half4 c4
) {
    (void)currentColor;
    float2 res = max(size, float2(1.0f, 1.0f));
    float2 uv = position / res;
    float aspect = res.x / res.y;
    float2 p = float2((uv.x - 0.5f) * aspect + 0.5f, uv.y);

    float t = time;
    float e = clamp(energy, 0.0f, 1.0f);
    float pulse = 1.0f + e * 0.14f;
    float amp = 1.0f + e * 0.25f;

    float2 n1 = float2((0.18f + 0.048f * cos(t * 0.67f) - 0.5f) * aspect + 0.5f, 0.20f + 0.040f * sin(t * 0.59f));
    float2 n2 = float2((0.82f + 0.045f * sin(t * 0.53f) - 0.5f) * aspect + 0.5f, 0.26f + 0.048f * cos(t * 0.47f));
    float2 n3 = float2((0.46f + 0.052f * cos(t * 0.41f + 1.3f) - 0.5f) * aspect + 0.5f, 0.88f + 0.036f * sin(t * 0.51f + 1.1f));
    float2 n4 = float2((0.84f + 0.040f * cos(t * 0.37f + 2.5f) - 0.5f) * aspect + 0.5f, 0.77f + 0.042f * sin(t * 0.43f + 2.2f));

    float s = mix(0.16f, 0.40f, isDark) * amp;
    float3 col = float3(baseCol.rgb);
    float3 rgb1 = float3(c1.rgb);
    float3 rgb2 = float3(c2.rgb);
    float3 rgb3 = float3(c3.rgb);
    float3 rgb4 = float3(c4.rgb);

    col = mix(col, rgb1, clamp(sitaraRadialPool(p, n1, 0.84f * pulse) * s, 0.0f, 0.68f));
    col = mix(col, rgb2, clamp(sitaraRadialPool(p, n2, 0.78f * pulse) * s * 0.90f, 0.0f, 0.64f));
    col = mix(col, rgb3, clamp(sitaraRadialPool(p, n3, 0.72f * pulse) * s * 0.80f, 0.0f, 0.58f));
    col = mix(col, rgb4, clamp(sitaraRadialPool(p, n4, 0.74f * pulse) * s * 0.84f, 0.0f, 0.60f));

    float rd = uv.y - (0.52f + 0.11f * sin(uv.x * 3.1f + t * 0.52f) + 0.05f * cos(uv.x * 5.3f - t * 0.38f));
    float ribbon = (exp(-(rd * rd) / (0.020f * pulse)) * 0.11f + exp(-(rd * rd) / (0.085f * pulse)) * 0.045f) * amp * mix(0.28f, 0.82f, isDark);
    col += mix(rgb2, rgb3, clamp(uv.x, 0.0f, 1.0f)) * ribbon;

    col = mix(col, col * (1.0f - mix(0.06f, 0.22f, sitaraSmootherStep(0.0f, 1.0f, uv.y))), isDark);

    float cinBoost = clamp((amp - 1.15f) * 0.9f, 0.0f, 1.0f);
    float luma = dot(col, float3(0.2126f, 0.7152f, 0.0722f));
    float knee = mix(0.95f, mix(0.145f, 0.235f, cinBoost), isDark);
    float ceilL = mix(1.0f, mix(0.205f, 0.34f, cinBoost), isDark);
    if (luma > knee) {
        float ex = luma - knee;
        float span = max(ceilL - knee, 0.01f);
        col *= (knee + span * (ex / (ex + span * 1.35f))) / max(luma, 0.0001f);
    }

    float grain = (fract(sin(dot(position + fract(t) * 19.0f, float2(12.9898f, 78.233f))) * 43758.5453f) - 0.5f) / 192.0f;
    return half4(half3(clamp(col + grain, 0.0f, 1.0f)), 1.0h);
}
