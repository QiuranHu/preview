package com.apple.preview.liquidglass

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Physically-calibrated AGSL fragment shader reproducing Apple macOS 27 & iPadOS 26 Liquid Glass:
 * - Rounded-rectangle / capsule Signed Distance Field (SDF)
 * - Crystal-clear low-opacity glass core (lets refracted backdrop pass through instead of flat white!)
 * - Curved bevel lens refraction + prismatic edge chromatic dispersion
 * - Internal convex-lens caustic brightening in lower bowl (matching sampled macOS 27 luminance profile)
 * - Crisp top pure-white specular lip + subtle darkened refractive bottom bevel (3D glass thickness)
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal object LiquidGlassShaders {

    const val LIQUID_GLASS_AGSL = """
        uniform shader content;
        uniform float2 size;
        uniform float cornerRadius;
        uniform float bezelWidth;
        uniform float refractionStrength;
        uniform float chromaticAberration;
        uniform float4 tintColor;
        uniform float specularIntensity;
        uniform float vibrancyBoost;
        uniform float pressLens;
        uniform float isDark;

        float sdRoundedBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
        }

        float2 sdfNormal(float2 p, float2 b, float r) {
            float eps = 1.25;
            float dx = sdRoundedBox(p + float2(eps, 0.0), b, r) - sdRoundedBox(p - float2(eps, 0.0), b, r);
            float dy = sdRoundedBox(p + float2(0.0, eps), b, r) - sdRoundedBox(p - float2(0.0, eps), b, r);
            float len = max(length(float2(dx, dy)), 0.0001);
            return float2(dx, dy) / len;
        }

        half4 main(float2 fragCoord) {
            float2 halfSize = size * 0.5;
            float2 p = fragCoord - halfSize;
            float r = min(cornerRadius, min(halfSize.x, halfSize.y));
            float dist = sdRoundedBox(p, halfSize, r);

            if (dist > 0.5) {
                return half4(0.0);
            }

            // Normalized vertical coordinate inside pill (0 = top, 1 = bottom)
            float ny = clamp(fragCoord.y / max(size.y, 1.0), 0.0, 1.0);

            // Distance inward from outer glass edge: 0 at rim, 1 inside flat core
            float edgeDepth = clamp(-dist / max(bezelWidth, 1.0), 0.0, 1.0);
            // Convex optical lens curvature near the capsule rim
            float rimCurve = pow(1.0 - edgeDepth, 2.0);
            float2 normal = sdfNormal(p, halfSize, r);

            // Strong curved-edge optical refraction (bends underlying content along glass bevel)
            float lensPull = refractionStrength * rimCurve * (1.0 + pressLens * 0.45);
            float2 centerZoom = p * (-0.03 * pressLens);
            float2 baseOffset = -normal * lensPull + centerZoom;

            // Subtle prismatic chromatic dispersion at high-curvature rim
            float ca = chromaticAberration * rimCurve;
            float2 uvR = clamp(fragCoord + baseOffset + normal * ca, float2(0.0), size - float2(1.0));
            float2 uvG = clamp(fragCoord + baseOffset, float2(0.0), size - float2(1.0));
            float2 uvB = clamp(fragCoord + baseOffset - normal * ca, float2(0.0), size - float2(1.0));

            half4 sR = content.eval(uvR);
            half4 sG = content.eval(uvG);
            half4 sB = content.eval(uvB);
            half rCh = sR.a > half(0.01) ? clamp(sR.r / sR.a, half(0.0), half(1.0)) : half(tintColor.r);
            half gCh = sG.a > half(0.01) ? clamp(sG.g / sG.a, half(0.0), half(1.0)) : half(tintColor.g);
            half bCh = sB.a > half(0.01) ? clamp(sB.b / sB.a, half(0.0), half(1.0)) : half(tintColor.b);
            half3 refracted = half3(rCh, gCh, bCh);

            // Apple vibrancy lift (gentle saturation clarity through glass)
            half luma = dot(refracted, half3(0.299, 0.587, 0.114));
            refracted = mix(half3(luma), refracted, half(1.0 + vibrancyBoost));

            // Composite translucent glass body tint (low opacity so backdrop shines clearly!)
            half3 glassRgb = mix(refracted, half3(tintColor.rgb), half(tintColor.a));

            if (isDark < 0.5) {
                // === LIGHT LIQUID GLASS (calibrated directly to macOS 27 Preview pixel profile!) ===
                // 1. Subtle glass body depth: crystal-cool dip in upper-middle, gentle caustic bounce in lower bowl
                float upperDepth = exp(-pow((ny - 0.30) / 0.24, 2.0));
                float lowerCaustic = smoothstep(0.42, 0.90, ny) * smoothstep(1.0, 0.88, ny);
                glassRgb -= half3(0.018 * upperDepth, 0.016 * upperDepth, 0.012 * upperDepth);
                glassRgb += half3(0.032 * lowerCaustic);

                // 2. Curved bevel inner refraction band (subtle dark refractive rim near edge -> bright inner glint)
                float outerRefractEdge = smoothstep(2.6, 0.0, -dist);
                float innerSpecBand = smoothstep(5.5, 1.8, -dist) * smoothstep(0.4, 2.0, -dist);

                // Directional lighting: bright top-left specular lip, cool darkened bottom refractive edge (#DDDDDA)
                float topHit = clamp(dot(normal, normalize(float2(-0.22, -0.97))), 0.0, 1.0);
                float sideHit = abs(normal.x);
                float bottomHit = clamp(dot(normal, normalize(float2(0.15, 0.98))), 0.0, 1.0);

                // Pure white top specular highlight lip
                glassRgb += half3(topHit * outerRefractEdge * 0.48 * specularIntensity);
                // Luminous inner glass rim arc (gives unmistakable crystal liquid glass feel!)
                glassRgb += half3((0.45 + 0.55 * (topHit + bottomHit * 0.65)) * innerSpecBand * 0.30 * specularIntensity);
                // Whisper-delicate bottom & side total-internal-reflection edge (matches macOS 27 #EAEAEA/#E7E7E7 lum!)
                float rimShade = (bottomHit * 0.028 + sideHit * 0.014) * outerRefractEdge;
                glassRgb -= half3(rimShade, rimShade, rimShade * 0.94);
            } else {
                // === DARK LIQUID GLASS ===
                float rimMask = smoothstep(0.36, 0.0, edgeDepth);
                float topLight = clamp(dot(normal, normalize(float2(-0.30, -0.95))), 0.0, 1.0);
                float bottomBounce = clamp(dot(normal, normalize(float2(0.30, 0.95))), 0.0, 1.0) * 0.50;
                float fresnel = (0.30 + 0.70 * (topLight + bottomBounce)) * rimMask * specularIntensity;
                float innerLip = smoothstep(2.4, 0.0, abs(dist + 1.0)) * specularIntensity * 0.85;
                glassRgb += half3(fresnel * 0.34 + innerLip * 0.36);
            }

            float alpha = smoothstep(0.5, -0.75, dist);
            return half4(clamp(glassRgb, half3(0.0), half3(1.0)) * half(alpha), half(alpha));
        }
    """

    fun createShader(): RuntimeShader = RuntimeShader(LIQUID_GLASS_AGSL)
}
