package com.voyagersquare.rfilm.gl

/**
 * Unified GLSL shaders for R-Film's analog emulation engine (both B&W and C-41 Color Negative):
 * 1. Live viewfinder (GL_OES_EGL_image_external -> real-time 60fps preview)
 * 2. Linear 16-bit Bayer RAW demosaic pass (GL_R16UI -> GL_RGBA16F linear sRGB)
 * 3. Full-resolution still development pass (accepts either GL_RGBA16F linear RAW or sRGB fallback,
 *    running the exact same sensitometric, halation, dye-matrix, and 35mm grain pipeline).
 */
object TriXShaderSources {

    /**
     * Shared GLSL core compatible with both GLSL ES 1.00 (live OES preview) and GLSL ES 3.00 (still FBO).
     */
    private const val SHARED_FILM_CORE_GLSL = """
        uniform float uIsColor;
        uniform vec3 uSpectralWeights;
        uniform float uExposureScale;
        uniform float uToeStrength;
        uniform float uContrast;
        uniform float uPivot;
        uniform float uShoulderRollOff;
        uniform float uBlackFloor;
        uniform float uWhitePoint;
        uniform float uGrainStrength;
        uniform float uGrainClumpMix;
        uniform float uGrainDensityCells;
        uniform float uColorGrainChroma;
        uniform float uAcutance;
        uniform float uBloomStrength;
        uniform float uBloomThreshold;
        uniform vec3 uHalationTint;
        uniform float uVignetteStrength;
        uniform mat3 uColorMatrix;
        uniform vec3 uChannelGamma;
        uniform float uSaturation;
        uniform float uRedOrangePreserve;
        uniform float uWarmYellowShift;
        uniform float uCyanSkyBias;
        uniform vec3 uShadowTint;
        uniform vec3 uMidtoneTint;
        uniform vec3 uPaperTint;
        uniform float uGrainSeed;
        uniform vec2 uOutputAspect;

        float hash12(vec2 p) {
            vec3 p3 = fract(vec3(p.xyx) * 0.1031);
            p3 += dot(p3, p3.yzx + 33.33);
            return fract((p3.x + p3.y) * p3.z);
        }

        // Smooth value noise for organic clumped silver-halide / dye-cloud clusters
        float valueNoise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            vec2 u = f * f * (3.0 - 2.0 * f);
            float a = hash12(i + vec2(0.0, 0.0));
            float b = hash12(i + vec2(1.0, 0.0));
            float c = hash12(i + vec2(0.0, 1.0));
            float d = hash12(i + vec2(1.0, 1.0));
            return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
        }

        vec2 rot2d(vec2 p, float ca, float sa) {
            return vec2(p.x * ca - p.y * sa, p.x * sa + p.y * ca);
        }

        // Domain-warped 3-octave rotated isotropic silver-halide crystal grain (zero grid/square artifacts)
        float sampleRawGrain(vec2 uv, float seedOffset) {
            vec2 filmCoord = uv * uOutputAspect * uGrainDensityCells;
            vec2 seedShift = vec2((uGrainSeed + seedOffset) * 19.37, (uGrainSeed + seedOffset) * 43.11);

            // Subtle organic domain warp breaks any axis-aligned digital lattice completely
            vec2 warp = vec2(
                valueNoise(filmCoord * 0.65 + seedShift * 0.41 + vec2(13.1, 7.7)) - 0.5,
                valueNoise(filmCoord * 0.65 + seedShift * 0.59 + vec2(59.3, 29.1)) - 0.5
            ) * 0.75;

            // 3 irrational-angle rotated crystal octaves (12 deg, 37 deg, 113 deg)
            vec2 p1 = rot2d(filmCoord + warp, 0.978, 0.208);
            vec2 p2 = rot2d(filmCoord * 0.56 + vec2(-warp.y, warp.x) * 0.6, 0.796, 0.605);
            vec2 p3 = rot2d(filmCoord * 1.65, -0.391, 0.920);

            // Fine silver-halide crystals (Irwin-Hall crystal pair for natural bell distribution)
            float fineCrystal = (
                valueNoise(p1 + seedShift) +
                valueNoise(p1 + seedShift + vec2(31.7, 17.3))
            ) - 1.0;

            // Medium cubic silver clumps (organic Tri-X 400 clumping)
            float clump = valueNoise(p2 + seedShift * 0.73 + vec2(113.1, 71.9)) * 2.0 - 1.0;

            // Ultra-fine micro-silver dust (keeps 100% zoom looking like a 4000 DPI film scan)
            float microDust = valueNoise(p3 + seedShift * 1.17 + vec2(211.7, 149.3)) * 2.0 - 1.0;

            float fineWeight = clamp(0.86 - uGrainClumpMix, 0.35, 0.70);
            float clumpWeight = clamp(uGrainClumpMix, 0.16, 0.50);
            float dustWeight = 1.0 - fineWeight - clumpWeight;

            float raw = fineCrystal * fineWeight + clump * clumpWeight + microDust * dustWeight;
            // Subtle crystal edge sharpening gives authentic cubic silver-halide bite
            return sign(raw) * pow(abs(raw), 0.88);
        }

        // Real negative-film grain envelope: alive in dark shadows (~50%), crisp peak across midtones
        // & bright sky/fog (0.28..0.86), tapering gracefully only in blown specular whites
        float grainEnvelope(float tone) {
            float t = clamp(tone, 0.0, 1.0);
            float shadowRamp = 0.42 + 0.58 * smoothstep(0.01, 0.28, t);
            float highlightRamp = 0.35 + 0.65 * (1.0 - smoothstep(0.84, 0.995, t));
            return shadowRamp * highlightRamp;
        }

        float triXGrain(vec2 uv, float tone) {
            return sampleRawGrain(uv, 0.0) * uGrainStrength * grainEnvelope(tone);
        }

        vec3 colorFilmGrain(vec2 uv, vec3 rgb) {
            float luma = dot(rgb, vec3(0.299, 0.587, 0.114));
            float env = grainEnvelope(luma) * uGrainStrength;
            float gLuma = sampleRawGrain(uv, 0.0);
            float gR = sampleRawGrain(uv, 11.3);
            float gG = sampleRawGrain(uv, 23.7);
            float gB = sampleRawGrain(uv, 37.9);
            vec3 chromaGrain = vec3(gR, gG, gB);
            return mix(vec3(gLuma), chromaGrain, uColorGrainChroma) * env;
        }

        float applyFilmToneCurve(float linearVal) {
            float exposed = max(linearVal * uExposureScale, 0.0);
            float shouldered = (exposed / (1.0 + exposed * uShoulderRollOff)) * (1.0 + uShoulderRollOff);
            float safeVal = clamp(shouldered, 0.0, 1.0);

            float perceptual = pow(safeVal, 1.0 / 2.2);
            float toeShaped = pow(perceptual, 1.0 + uToeStrength * (1.0 - perceptual));

            float centered = toeShaped - uPivot;
            float sCurve;
            if (centered >= 0.0) {
                float upperRange = max(1.0 - uPivot, 0.001);
                float norm = clamp(centered / upperRange, 0.0, 1.0);
                sCurve = uPivot + upperRange * (1.0 - pow(1.0 - norm, uContrast));
            } else {
                float lowerRange = max(uPivot, 0.001);
                float norm = clamp(-centered / lowerRange, 0.0, 1.0);
                sCurve = uPivot - lowerRange * (1.0 - pow(1.0 - norm, uContrast));
            }

            return clamp(uBlackFloor + (uWhitePoint - uBlackFloor) * clamp(sCurve, 0.0, 1.0), 0.0, 1.0);
        }

        float plasticLensRadiusNorm(vec2 frameUv) {
            vec2 centered = (frameUv - 0.5) * 2.0;
            vec2 circ = centered * uOutputAspect;
            float maxCirc = max(length(uOutputAspect), 0.001);
            return clamp(length(circ) / maxCirc, 0.0, 1.0);
        }

        float applyVignette(vec2 frameUv) {
            vec2 d = (frameUv - 0.5) * 2.0;
            float r2 = dot(d, d);
            float filmVig = clamp(1.0 - uVignetteStrength * r2 * 0.5, 0.68, 1.0);
            float rNorm = plasticLensRadiusNorm(frameUv);
            // Authentic plastic point-and-shoot optical cos^4 corner falloff
            float plasticVig = clamp(1.0 - 0.24 * pow(max(rNorm, 0.0001), 2.3), 0.72, 1.0);
            return clamp(filmVig * plasticVig, 0.54, 1.0);
        }

        // Complete C-41 color negative development stage (Harman Phoenix 200, LomoChrome Metropolis, etc.)
        vec3 developColorNegative(vec3 linearRgb, vec2 frameUv) {
            // 1. Dye matrix + per-channel spectral gamma
            vec3 dyeRgb = max(uColorMatrix * linearRgb, vec3(0.0));
            dyeRgb = vec3(
                pow(dyeRgb.r, uChannelGamma.r),
                pow(dyeRgb.g, uChannelGamma.g),
                pow(dyeRgb.b, uChannelGamma.b)
            );

            // 2. Per-channel steep characteristic H&D tone curves
            vec3 col = vec3(
                applyFilmToneCurve(dyeRgb.r),
                applyFilmToneCurve(dyeRgb.g),
                applyFilmToneCurve(dyeRgb.b)
            );

            // 3. Hue-selective analog signature (golden-amber yellows & cool teal-cyan bright skies)
            float yellowMask = clamp((min(col.r, col.g) - col.b) * 1.8, 0.0, 1.0);
            col.r += yellowMask * uWarmYellowShift * 0.14;
            col.g -= yellowMask * uWarmYellowShift * 0.07;

            float luma0 = dot(col, vec3(0.299, 0.587, 0.114));
            float skyBlueMask = clamp((col.b - col.r) * 1.7, 0.0, 1.0) * smoothstep(0.28, 0.72, luma0);
            col.g += skyBlueMask * uCyanSkyBias * 0.15;
            col.r -= skyBlueMask * uCyanSkyBias * 0.06;

            // 4. Analog saturation with optional selective red/orange & skin preservation (LomoChrome Metropolis)
            float luma1 = dot(col, vec3(0.299, 0.587, 0.114));
            float hiProtect = 1.0 - 0.35 * smoothstep(0.75, 0.98, luma1);
            float baseSat = (uSaturation > 1.0) ? mix(1.0, uSaturation, hiProtect)
                                                : uSaturation * (1.0 - 0.14 * smoothstep(0.68, 0.98, luma1));

            float effSat = baseSat;
            if (uRedOrangePreserve > 0.01) {
                // Strong red/orange accent preservation (red coats, brick, taillights, signs)
                float redPop = clamp((col.r - max(col.g * 0.86, col.b)) * 2.5, 0.0, 1.0);
                // Natural warm skin retention (keeps portraits balanced rather than dead grey)
                float skinWarm = clamp((col.r - col.b) * 1.5, 0.0, 1.0) *
                    smoothstep(0.15, 0.65, col.g) * smoothstep(0.30, 0.82, luma1);
                float keepFactor = clamp(max(redPop, skinWarm * 0.52) * uRedOrangePreserve, 0.0, 1.0);
                effSat = mix(baseSat, max(baseSat, 0.94), keepFactor);
            }
            col = mix(vec3(luma1), col, effSat);

            // 5. Shadow base cast, subtle midtone cinema veil & highlight paper tint
            float shadowWeight = pow(1.0 - clamp(luma1, 0.0, 1.0), 2.5);
            float midWeight = clamp(4.0 * luma1 * (1.0 - luma1), 0.0, 1.0);
            col = col * uPaperTint + uShadowTint * shadowWeight + uMidtoneTint * midWeight;

            // 6. 35mm C-41 chromatic dye-cloud grain
            col += colorFilmGrain(frameUv, col);
            return clamp(col, 0.0, 1.0);
        }
    """

    // -------------------------------------------------------------------------
    // 1. LIVE CAMERA PREVIEW SHADERS (GLSL ES 1.00 + OES_EGL_image_external)
    // -------------------------------------------------------------------------

    const val PREVIEW_VERTEX_SHADER = """
        attribute vec2 aPosition;
        attribute vec2 aTexCoord;
        uniform mat4 uTexMatrix;
        uniform vec2 uCropScale;
        varying vec2 vTexCoord;
        varying vec2 vFrameUv;

        void main() {
            gl_Position = vec4(aPosition, 0.0, 1.0);
            vFrameUv = aTexCoord;
            vec2 centered = (aTexCoord - 0.5) * uCropScale + 0.5;
            vec4 transformed = uTexMatrix * vec4(centered, 0.0, 1.0);
            vTexCoord = transformed.xy;
        }
    """

    const val PREVIEW_FRAGMENT_SHADER = """
        #extension GL_OES_EGL_image_external : require
        precision highp float;

        uniform samplerExternalOES uTexture;
        uniform mat4 uTexMatrix;
        uniform vec2 uCropScale;
        uniform vec2 uTexelStep;
        varying vec2 vTexCoord;
        varying vec2 vFrameUv;
    """ + SHARED_FILM_CORE_GLSL + """
        vec3 sampleFrameLinearRgb(vec2 frameUv) {
            vec2 centered = (clamp(frameUv, vec2(0.0), vec2(1.0)) - 0.5) * uCropScale + 0.5;
            vec2 oesUv = (uTexMatrix * vec4(centered, 0.0, 1.0)).xy;
            vec3 srgb = clamp(texture2D(uTexture, clamp(oesUv, vec2(0.0), vec2(1.0))).rgb, 0.0, 1.0);
            return pow(srgb, vec3(2.2));
        }

        // Physical plastic point-and-shoot lens optics (Fujifilm S / 32mm acrylic meniscus):
        // - Subtle center spherical-aberration softness (never clinical smartphone sharpness)
        // - Progressive anisotropic radial coma/astigmatism + field curvature toward edges & corners
        // - Faint lateral chromatic aberration at outer edges (color films)
        // Applied BEFORE film emulsion so 35mm grain stays authentically crisp even in soft corners.
        vec3 samplePlasticLensRgb(vec2 frameUv, out float edgeCurve) {
            vec2 invAspect = 1.0 / max(uOutputAspect, vec2(0.001));
            vec2 centered = (frameUv - 0.5) * 2.0;
            vec2 circ = centered * uOutputAspect;
            float rNorm = plasticLensRadiusNorm(frameUv);
            float edgeRamp = smoothstep(0.22, 1.0, rNorm);
            edgeCurve = (edgeRamp > 0.0001) ? pow(edgeRamp, 1.65) : 0.0;

            vec2 dir = (length(circ) > 0.0005) ? normalize(circ) : vec2(1.0, 0.0);
            vec2 tang = vec2(-dir.y, dir.x);

            float baseBlur = 0.00105;
            vec2 radStep = dir * (baseBlur + 0.00419 * edgeCurve) * invAspect;
            vec2 tanStep = tang * (baseBlur + 0.00209 * edgeCurve) * invAspect;

            vec3 c0 = sampleFrameLinearRgb(frameUv);
            vec3 r1 = sampleFrameLinearRgb(frameUv + radStep * 0.52);
            vec3 r2 = sampleFrameLinearRgb(frameUv - radStep * 0.52);
            vec3 r3 = sampleFrameLinearRgb(frameUv + radStep);
            vec3 r4 = sampleFrameLinearRgb(frameUv - radStep);
            vec3 t1 = sampleFrameLinearRgb(frameUv + tanStep * 0.82);
            vec3 t2 = sampleFrameLinearRgb(frameUv - tanStep * 0.82);
            vec3 d1 = sampleFrameLinearRgb(frameUv + (radStep * 0.65 + tanStep * 0.65));
            vec3 d2 = sampleFrameLinearRgb(frameUv - (radStep * 0.65 + tanStep * 0.65));

            float centerW = mix(0.38, 0.25, edgeCurve);
            float lobeSum = 1.0 - centerW;
            vec3 optical = c0 * centerW +
                (r1 + r2) * (lobeSum * 0.175) +
                (r3 + r4) * (lobeSum * 0.115) +
                (t1 + t2) * (lobeSum * 0.125) +
                (d1 + d2) * (lobeSum * 0.085);

            if (uIsColor > 0.5 && edgeCurve > 0.04) {
                vec2 caStep = dir * (0.00126 * edgeCurve) * invAspect;
                float rShift = sampleFrameLinearRgb(frameUv + caStep).r;
                float bShift = sampleFrameLinearRgb(frameUv - caStep).b;
                float caMix = 0.55 * edgeCurve;
                optical.r = mix(optical.r, rShift, caMix);
                optical.b = mix(optical.b, bShift, caMix);
            }

            return optical;
        }

        float rgbHighlightExcess(vec3 rgb, float threshold) {
            float peak = max(rgb.r, max(rgb.g, rgb.b));
            float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
            return max(mix(luma, peak, 0.45) - threshold, 0.0);
        }

        void main() {
            float edgeCurve = 0.0;
            vec3 centerRgb = samplePlasticLensRgb(vFrameUv, edgeCurve);
            float vig = applyVignette(vFrameUv);
            vec2 invAspect = 1.0 / max(uOutputAspect, vec2(0.001));
            float effAcutance = uAcutance * 0.42 * (1.0 - 0.60 * edgeCurve);
            float effBloomStrength = uBloomStrength + 0.06;
            float effBloomThreshold = min(uBloomThreshold, 0.78);

            if (uIsColor > 0.5) {
                // Color negative path through plastic P&S optics
                float cLum = dot(centerRgb, vec3(0.2126, 0.7152, 0.0722));
                vec2 acStep = vec2(0.0011) * invAspect;
                float nLum = 0.25 * (
                    dot(sampleFrameLinearRgb(vFrameUv + vec2(acStep.x, 0.0)), vec3(0.2126, 0.7152, 0.0722)) +
                    dot(sampleFrameLinearRgb(vFrameUv - vec2(acStep.x, 0.0)), vec3(0.2126, 0.7152, 0.0722)) +
                    dot(sampleFrameLinearRgb(vFrameUv + vec2(0.0, acStep.y)), vec3(0.2126, 0.7152, 0.0722)) +
                    dot(sampleFrameLinearRgb(vFrameUv - vec2(0.0, acStep.y)), vec3(0.2126, 0.7152, 0.0722))
                );
                float detailScale = 1.0 + ((cLum - nLum) * smoothstep(0.02, 0.16, cLum) * effAcutance) / max(cLum, 0.06);
                vec3 sharpRgb = max(centerRgb * clamp(detailScale, 0.80, 1.25), vec3(0.0));

                // Resolution-independent two-ring optical bloom & halation scatter
                vec2 bStep1 = vec2(0.0048) * invAspect;
                vec2 bStep2 = vec2(0.0115) * invAspect;
                float hAccum = 0.0;
                hAccum += rgbHighlightExcess(sampleFrameLinearRgb(vFrameUv + vec2( bStep1.x,  bStep1.y)), effBloomThreshold) * 0.15;
                hAccum += rgbHighlightExcess(sampleFrameLinearRgb(vFrameUv + vec2(-bStep1.x,  bStep1.y)), effBloomThreshold) * 0.15;
                hAccum += rgbHighlightExcess(sampleFrameLinearRgb(vFrameUv + vec2( bStep1.x, -bStep1.y)), effBloomThreshold) * 0.15;
                hAccum += rgbHighlightExcess(sampleFrameLinearRgb(vFrameUv + vec2(-bStep1.x, -bStep1.y)), effBloomThreshold) * 0.15;
                hAccum += rgbHighlightExcess(sampleFrameLinearRgb(vFrameUv + vec2( bStep2.x,  0.0)), effBloomThreshold) * 0.10;
                hAccum += rgbHighlightExcess(sampleFrameLinearRgb(vFrameUv - vec2( bStep2.x,  0.0)), effBloomThreshold) * 0.10;
                hAccum += rgbHighlightExcess(sampleFrameLinearRgb(vFrameUv + vec2( 0.0,  bStep2.y)), effBloomThreshold) * 0.10;
                hAccum += rgbHighlightExcess(sampleFrameLinearRgb(vFrameUv - vec2( 0.0,  bStep2.y)), effBloomThreshold) * 0.10;

                vec3 litRgb = (sharpRgb + uHalationTint * (hAccum * effBloomStrength)) * vig;
                gl_FragColor = vec4(developColorNegative(litRgb, vFrameUv), 1.0);
            } else {
                // Monochrome panchromatic path through plastic P&S optics
                float center = dot(centerRgb, uSpectralWeights);
                vec2 acStep = vec2(0.0011) * invAspect;
                float nAvg = 0.25 * (
                    dot(sampleFrameLinearRgb(vFrameUv + vec2(acStep.x, 0.0)), uSpectralWeights) +
                    dot(sampleFrameLinearRgb(vFrameUv - vec2(acStep.x, 0.0)), uSpectralWeights) +
                    dot(sampleFrameLinearRgb(vFrameUv + vec2(0.0, acStep.y)), uSpectralWeights) +
                    dot(sampleFrameLinearRgb(vFrameUv - vec2(0.0, acStep.y)), uSpectralWeights)
                );
                float detail = (center - nAvg) * smoothstep(0.015, 0.14, center);

                vec2 bStep1 = vec2(0.0038) * invAspect;
                vec2 bStep2 = vec2(0.0085) * invAspect;
                float bAccum = 0.0;
                bAccum += max(dot(sampleFrameLinearRgb(vFrameUv + vec2( bStep1.x,  bStep1.y)), uSpectralWeights) - effBloomThreshold, 0.0) * 0.15;
                bAccum += max(dot(sampleFrameLinearRgb(vFrameUv + vec2(-bStep1.x,  bStep1.y)), uSpectralWeights) - effBloomThreshold, 0.0) * 0.15;
                bAccum += max(dot(sampleFrameLinearRgb(vFrameUv + vec2( bStep1.x, -bStep1.y)), uSpectralWeights) - effBloomThreshold, 0.0) * 0.15;
                bAccum += max(dot(sampleFrameLinearRgb(vFrameUv + vec2(-bStep1.x, -bStep1.y)), uSpectralWeights) - effBloomThreshold, 0.0) * 0.15;
                bAccum += max(dot(sampleFrameLinearRgb(vFrameUv + vec2( bStep2.x,  0.0)), uSpectralWeights) - effBloomThreshold, 0.0) * 0.10;
                bAccum += max(dot(sampleFrameLinearRgb(vFrameUv - vec2( bStep2.x,  0.0)), uSpectralWeights) - effBloomThreshold, 0.0) * 0.10;
                bAccum += max(dot(sampleFrameLinearRgb(vFrameUv + vec2( 0.0,  bStep2.y)), uSpectralWeights) - effBloomThreshold, 0.0) * 0.10;
                bAccum += max(dot(sampleFrameLinearRgb(vFrameUv - vec2( 0.0,  bStep2.y)), uSpectralWeights) - effBloomThreshold, 0.0) * 0.10;

                float lum = max(center + detail * effAcutance + bAccum * effBloomStrength, 0.0) * vig;
                float tone = applyFilmToneCurve(lum);
                tone = clamp(tone + triXGrain(vFrameUv, tone), 0.0, 1.0);
                gl_FragColor = vec4(vec3(tone) * uPaperTint, 1.0);
            }
        }
    """

    // -------------------------------------------------------------------------
    // 2. PASS 1: 16-BIT LINEAR BAYER RAW DEMOSAIC (OpenGL ES 3.0 -> RGBA16F)
    // -------------------------------------------------------------------------

    const val RAW_DEMOSAIC_VERTEX_SHADER = """#version 300 es
        layout(location = 0) in vec2 aPosition;
        layout(location = 1) in vec2 aTexCoord;
        out vec2 vTexCoord;

        void main() {
            gl_Position = vec4(aPosition, 0.0, 1.0);
            vTexCoord = aTexCoord;
        }
    """

    const val RAW_DEMOSAIC_FRAGMENT_SHADER = """#version 300 es
        precision highp float;
        precision highp usampler2D;

        uniform usampler2D uRawTex;
        uniform ivec2 uRawSize;
        uniform int uCfaPattern;
        uniform vec4 uBlackLevel;
        uniform float uWhiteLevel;
        uniform vec3 uWbGains;
        uniform float uPostRawBoost;
        uniform mat3 uCamToSrgb;

        in vec2 vTexCoord;
        out vec4 fragColor;

        float fetchNorm(ivec2 p) {
            ivec2 cp = clamp(p, ivec2(0), uRawSize - ivec2(1));
            float rawVal = float(texelFetch(uRawTex, cp, 0).r);
            int subIdx = (cp.y & 1) * 2 + (cp.x & 1);
            float black = (subIdx == 0) ? uBlackLevel.x :
                          (subIdx == 1) ? uBlackLevel.y :
                          (subIdx == 2) ? uBlackLevel.z : uBlackLevel.w;
            float denom = max(uWhiteLevel - black, 1.0);
            return max((rawVal - black) / denom, 0.0);
        }

        int cfaChannel(ivec2 p) {
            int sub = (p.y & 1) * 2 + (p.x & 1);
            if (uCfaPattern == 0) {
                return (sub == 0) ? 0 : (sub == 1) ? 1 : (sub == 2) ? 2 : 3;
            } else if (uCfaPattern == 1) {
                return (sub == 0) ? 1 : (sub == 1) ? 0 : (sub == 2) ? 3 : 2;
            } else if (uCfaPattern == 2) {
                return (sub == 0) ? 2 : (sub == 1) ? 3 : (sub == 2) ? 0 : 1;
            } else {
                return (sub == 0) ? 3 : (sub == 1) ? 2 : (sub == 2) ? 1 : 0;
            }
        }

        void main() {
            ivec2 p = clamp(ivec2(floor(vTexCoord * vec2(uRawSize))), ivec2(0), uRawSize - ivec2(1));
            int ch = cfaChannel(p);

            float c  = fetchNorm(p);
            float l  = fetchNorm(p + ivec2(-1,  0));
            float r  = fetchNorm(p + ivec2( 1,  0));
            float t  = fetchNorm(p + ivec2( 0, -1));
            float b  = fetchNorm(p + ivec2( 0,  1));
            float tl = fetchNorm(p + ivec2(-1, -1));
            float tr = fetchNorm(p + ivec2( 1, -1));
            float bl = fetchNorm(p + ivec2(-1,  1));
            float br = fetchNorm(p + ivec2( 1,  1));

            vec3 camRgb;
            if (ch == 0) {
                camRgb = vec3(c, 0.25 * (l + r + t + b), 0.25 * (tl + tr + bl + br));
            } else if (ch == 3) {
                camRgb = vec3(0.25 * (tl + tr + bl + br), 0.25 * (l + r + t + b), c);
            } else if (ch == 1) {
                camRgb = vec3(0.5 * (l + r), c, 0.5 * (t + b));
            } else {
                camRgb = vec3(0.5 * (t + b), c, 0.5 * (l + r));
            }

            vec3 balanced = camRgb * uWbGains * uPostRawBoost;
            vec3 linearSrgb = max(uCamToSrgb * balanced, vec3(0.0));

            fragColor = vec4(linearSrgb, 1.0);
        }
    """

    // -------------------------------------------------------------------------
    // 3. PASS 2: FULL-RES STILL FILM RENDER (Linear RAW or sRGB -> RGBA8)
    // -------------------------------------------------------------------------

    const val STILL_VERTEX_SHADER = """#version 300 es
        layout(location = 0) in vec2 aPosition;
        layout(location = 1) in vec2 aTexCoord;
        out vec2 vFrameUv;

        void main() {
            gl_Position = vec4(aPosition, 0.0, 1.0);
            vFrameUv = aTexCoord;
        }
    """

    const val STILL_TRIX_FRAGMENT_SHADER = """#version 300 es
        precision highp float;

        uniform sampler2D uSourceTex;
        uniform int uRotationDegrees;
        uniform vec2 uCropScale;
        uniform vec2 uTexelStep;
        uniform float uInputIsLinear;
        uniform float uMipLodScale;

        in vec2 vFrameUv;
        out vec4 fragColor;
    """ + SHARED_FILM_CORE_GLSL + """
        vec2 mapFrameToSourceUv(vec2 frameUv) {
            vec2 cropped = (frameUv - 0.5) * uCropScale + 0.5;
            if (uRotationDegrees == 90) {
                return vec2(cropped.y, 1.0 - cropped.x);
            } else if (uRotationDegrees == 180) {
                return vec2(1.0 - cropped.x, 1.0 - cropped.y);
            } else if (uRotationDegrees == 270) {
                return vec2(1.0 - cropped.y, cropped.x);
            } else {
                return cropped;
            }
        }

        vec3 sampleLinearRgbLod(vec2 srcUv, float lod) {
            vec2 clampedUv = clamp(srcUv, vec2(0.0), vec2(1.0));
            vec3 rgb = max(textureLod(uSourceTex, clampedUv, lod * uMipLodScale).rgb, vec3(0.0));
            return (uInputIsLinear > 0.5) ? rgb : pow(clamp(rgb, 0.0, 1.0), vec3(2.2));
        }

        vec3 sampleFrameLinearRgbLod(vec2 frameUv, float lod) {
            return sampleLinearRgbLod(mapFrameToSourceUv(clamp(frameUv, vec2(0.0), vec2(1.0))), lod);
        }

        // Physical plastic point-and-shoot lens optics (1:1 parity with Live Preview + mip-assisted
        // smooth PSF so high-contrast branches/edges stay silky with zero tap ghosting at 12MP/50MP):
        // - Subtle center spherical-aberration softness (never clinical smartphone sharpness)
        // - Progressive anisotropic radial coma/astigmatism + field curvature toward edges & corners
        // - Faint lateral chromatic aberration at outer edges (color films)
        // Applied BEFORE film emulsion so 35mm grain stays authentically crisp even in soft corners.
        vec3 samplePlasticLensRgb(vec2 frameUv, out float edgeCurve, out float effectiveMinPx) {
            vec2 invAspect = 1.0 / max(uOutputAspect, vec2(0.001));
            vec2 centered = (frameUv - 0.5) * 2.0;
            vec2 circ = centered * uOutputAspect;
            float rNorm = plasticLensRadiusNorm(frameUv);
            float edgeRamp = smoothstep(0.22, 1.0, rNorm);
            edgeCurve = (edgeRamp > 0.0001) ? pow(edgeRamp, 1.65) : 0.0;

            vec2 dir = (length(circ) > 0.0005) ? normalize(circ) : vec2(1.0, 0.0);
            vec2 tang = vec2(-dir.y, dir.x);

            float baseBlur = 0.00105;
            float radMag = baseBlur + 0.00419 * edgeCurve;
            float tanMag = baseBlur + 0.00209 * edgeCurve;
            vec2 radStep = dir * radMag * invAspect;
            vec2 tanStep = tang * tanMag * invAspect;

            float minSrcDim = 1.0 / max(max(uTexelStep.x, uTexelStep.y), 0.00001);
            effectiveMinPx = minSrcDim * min(uCropScale.x, uCropScale.y);
            float tapLod = clamp(log2(max(radMag * effectiveMinPx * 0.48, 1.0)), 0.0, 3.0);

            vec3 c0 = sampleFrameLinearRgbLod(frameUv, tapLod * 0.65);
            vec3 r1 = sampleFrameLinearRgbLod(frameUv + radStep * 0.52, tapLod * 0.85);
            vec3 r2 = sampleFrameLinearRgbLod(frameUv - radStep * 0.52, tapLod * 0.85);
            vec3 r3 = sampleFrameLinearRgbLod(frameUv + radStep, tapLod);
            vec3 r4 = sampleFrameLinearRgbLod(frameUv - radStep, tapLod);
            vec3 t1 = sampleFrameLinearRgbLod(frameUv + tanStep * 0.82, tapLod * 0.85);
            vec3 t2 = sampleFrameLinearRgbLod(frameUv - tanStep * 0.82, tapLod * 0.85);
            vec3 d1 = sampleFrameLinearRgbLod(frameUv + (radStep * 0.65 + tanStep * 0.65), tapLod);
            vec3 d2 = sampleFrameLinearRgbLod(frameUv - (radStep * 0.65 + tanStep * 0.65), tapLod);

            float centerW = mix(0.38, 0.25, edgeCurve);
            float lobeSum = 1.0 - centerW;
            vec3 optical = c0 * centerW +
                (r1 + r2) * (lobeSum * 0.175) +
                (r3 + r4) * (lobeSum * 0.115) +
                (t1 + t2) * (lobeSum * 0.125) +
                (d1 + d2) * (lobeSum * 0.085);

            if (uIsColor > 0.5 && edgeCurve > 0.04) {
                vec2 caStep = dir * (0.00126 * edgeCurve) * invAspect;
                float rShift = sampleFrameLinearRgbLod(frameUv + caStep, tapLod * 0.85).r;
                float bShift = sampleFrameLinearRgbLod(frameUv - caStep, tapLod * 0.85).b;
                float caMix = 0.55 * edgeCurve;
                optical.r = mix(optical.r, rShift, caMix);
                optical.b = mix(optical.b, bShift, caMix);
            }

            return optical;
        }

        float rgbHighlightExcess(vec3 rgb, float threshold) {
            float peak = max(rgb.r, max(rgb.g, rgb.b));
            float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
            return max(mix(luma, peak, 0.45) - threshold, 0.0);
        }

        void main() {
            float edgeCurve = 0.0;
            float effectiveMinPx = 1080.0;
            vec3 centerRgb = samplePlasticLensRgb(vFrameUv, edgeCurve, effectiveMinPx);
            float vig = applyVignette(vFrameUv);
            vec2 invAspect = 1.0 / max(uOutputAspect, vec2(0.001));
            float effAcutance = uAcutance * 0.42 * (1.0 - 0.60 * edgeCurve);
            float effBloomStrength = uBloomStrength + 0.06;
            float effBloomThreshold = min(uBloomThreshold, 0.78);
            float acLod = clamp(log2(max(effectiveMinPx * 0.0011, 1.0)), 0.0, 2.0);
            float bloomLod = clamp(log2(max(effectiveMinPx * 0.0045, 1.0)), 0.0, 3.0);

            if (uIsColor > 0.5) {
                // Color negative still path through plastic P&S optics
                float cLum = dot(centerRgb, vec3(0.2126, 0.7152, 0.0722));
                vec2 acStep = vec2(0.0011) * invAspect;
                float nLum = 0.25 * (
                    dot(sampleFrameLinearRgbLod(vFrameUv + vec2(acStep.x, 0.0), acLod), vec3(0.2126, 0.7152, 0.0722)) +
                    dot(sampleFrameLinearRgbLod(vFrameUv - vec2(acStep.x, 0.0), acLod), vec3(0.2126, 0.7152, 0.0722)) +
                    dot(sampleFrameLinearRgbLod(vFrameUv + vec2(0.0, acStep.y), acLod), vec3(0.2126, 0.7152, 0.0722)) +
                    dot(sampleFrameLinearRgbLod(vFrameUv - vec2(0.0, acStep.y), acLod), vec3(0.2126, 0.7152, 0.0722))
                );
                float detailScale = 1.0 + ((cLum - nLum) * smoothstep(0.02, 0.16, cLum) * effAcutance) / max(cLum, 0.06);
                vec3 sharpRgb = max(centerRgb * clamp(detailScale, 0.80, 1.25), vec3(0.0));

                // Resolution-normalized two-ring optical bloom & halation scatter
                vec2 bStep1 = vec2(0.0048) * invAspect;
                vec2 bStep2 = vec2(0.0115) * invAspect;
                float hAccum = 0.0;
                hAccum += rgbHighlightExcess(sampleFrameLinearRgbLod(vFrameUv + vec2( bStep1.x,  bStep1.y), bloomLod), effBloomThreshold) * 0.15;
                hAccum += rgbHighlightExcess(sampleFrameLinearRgbLod(vFrameUv + vec2(-bStep1.x,  bStep1.y), bloomLod), effBloomThreshold) * 0.15;
                hAccum += rgbHighlightExcess(sampleFrameLinearRgbLod(vFrameUv + vec2( bStep1.x, -bStep1.y), bloomLod), effBloomThreshold) * 0.15;
                hAccum += rgbHighlightExcess(sampleFrameLinearRgbLod(vFrameUv + vec2(-bStep1.x, -bStep1.y), bloomLod), effBloomThreshold) * 0.15;
                hAccum += rgbHighlightExcess(sampleFrameLinearRgbLod(vFrameUv + vec2( bStep2.x,  0.0), bloomLod), effBloomThreshold) * 0.10;
                hAccum += rgbHighlightExcess(sampleFrameLinearRgbLod(vFrameUv - vec2( bStep2.x,  0.0), bloomLod), effBloomThreshold) * 0.10;
                hAccum += rgbHighlightExcess(sampleFrameLinearRgbLod(vFrameUv + vec2( 0.0,  bStep2.y), bloomLod), effBloomThreshold) * 0.10;
                hAccum += rgbHighlightExcess(sampleFrameLinearRgbLod(vFrameUv - vec2( 0.0,  bStep2.y), bloomLod), effBloomThreshold) * 0.10;

                vec3 litRgb = (sharpRgb + uHalationTint * (hAccum * effBloomStrength)) * vig;
                fragColor = vec4(developColorNegative(litRgb, vFrameUv), 1.0);
            } else {
                // Monochrome panchromatic still path through plastic P&S optics
                float center = dot(centerRgb, uSpectralWeights);
                vec2 acStep = vec2(0.0011) * invAspect;
                float nAvg = 0.25 * (
                    dot(sampleFrameLinearRgbLod(vFrameUv + vec2(acStep.x, 0.0), acLod), uSpectralWeights) +
                    dot(sampleFrameLinearRgbLod(vFrameUv - vec2(acStep.x, 0.0), acLod), uSpectralWeights) +
                    dot(sampleFrameLinearRgbLod(vFrameUv + vec2(0.0, acStep.y), acLod), uSpectralWeights) +
                    dot(sampleFrameLinearRgbLod(vFrameUv - vec2(0.0, acStep.y), acLod), uSpectralWeights)
                );
                float detail = (center - nAvg) * smoothstep(0.015, 0.14, center);

                vec2 bStep1 = vec2(0.0038) * invAspect;
                vec2 bStep2 = vec2(0.0085) * invAspect;
                float bAccum = 0.0;
                bAccum += max(dot(sampleFrameLinearRgbLod(vFrameUv + vec2( bStep1.x,  bStep1.y), bloomLod), uSpectralWeights) - effBloomThreshold, 0.0) * 0.15;
                bAccum += max(dot(sampleFrameLinearRgbLod(vFrameUv + vec2(-bStep1.x,  bStep1.y), bloomLod), uSpectralWeights) - effBloomThreshold, 0.0) * 0.15;
                bAccum += max(dot(sampleFrameLinearRgbLod(vFrameUv + vec2( bStep1.x, -bStep1.y), bloomLod), uSpectralWeights) - effBloomThreshold, 0.0) * 0.15;
                bAccum += max(dot(sampleFrameLinearRgbLod(vFrameUv + vec2(-bStep1.x, -bStep1.y), bloomLod), uSpectralWeights) - effBloomThreshold, 0.0) * 0.15;
                bAccum += max(dot(sampleFrameLinearRgbLod(vFrameUv + vec2( bStep2.x,  0.0), bloomLod), uSpectralWeights) - effBloomThreshold, 0.0) * 0.10;
                bAccum += max(dot(sampleFrameLinearRgbLod(vFrameUv - vec2( bStep2.x,  0.0), bloomLod), uSpectralWeights) - effBloomThreshold, 0.0) * 0.10;
                bAccum += max(dot(sampleFrameLinearRgbLod(vFrameUv + vec2( 0.0,  bStep2.y), bloomLod), uSpectralWeights) - effBloomThreshold, 0.0) * 0.10;
                bAccum += max(dot(sampleFrameLinearRgbLod(vFrameUv - vec2( 0.0,  bStep2.y), bloomLod), uSpectralWeights) - effBloomThreshold, 0.0) * 0.10;

                float lum = max(center + detail * effAcutance + bAccum * effBloomStrength, 0.0) * vig;
                float tone = applyFilmToneCurve(lum);
                tone = clamp(tone + triXGrain(vFrameUv, tone), 0.0, 1.0);
                fragColor = vec4(vec3(tone) * uPaperTint, 1.0);
            }
        }
    """
}
