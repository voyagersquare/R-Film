package com.voyagersquare.rfilm.gl

/**
 * Unified GLSL shaders for the Kodak Tri-X 400 emulation pipeline:
 * 1. Live viewfinder (GL_OES_EGL_image_external -> real-time 60fps Tri-X 400)
 * 2. Linear 16-bit Bayer RAW demosaic pass (GL_R16UI -> GL_RGBA16F linear sRGB)
 * 3. Still image Tri-X 400 pass (accepts either GL_RGBA16F linear RAW or sRGB fallback,
 *    running the exact same Kodak Tri-X 400 sensitometric & silver-halide grain math).
 */
object TriXShaderSources {

    /**
     * Shared GLSL core (compatible with both GLSL ES 1.00 and 3.00 via helper naming).
     * Implements:
     * - Kodak Tri-X 400 panchromatic spectral response (Datasheet F-4017)
     * - H&D characteristic curve (toe, punchy midtone S-curve, smooth highlight shoulder)
     * - 35mm resolution-independent two-octave organic silver-halide grain (RMS 17)
     * - Subtle 35mm optical vignette & silver paper tint
     */
    private const val SHARED_TRIX_CORE_GLSL = """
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
        uniform float uAcutance;
        uniform float uBloomStrength;
        uniform float uBloomThreshold;
        uniform float uVignetteStrength;
        uniform vec3 uPaperTint;
        uniform float uGrainSeed;
        uniform vec2 uOutputAspect;

        float hash12(vec2 p) {
            vec3 p3 = fract(vec3(p.xyx) * 0.1031);
            p3 += dot(p3, p3.yzx + 33.33);
            return fract((p3.x + p3.y) * p3.z);
        }

        // Smooth value noise for organic clumped silver-halide clusters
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

        // Approximate zero-mean Gaussian silver grain with cubic crystal clumping
        float triXGrain(vec2 uv, float tone) {
            // Normalize coordinates to 35mm short edge so grain size is identical across preview & 12MP still
            vec2 filmCoord = uv * uOutputAspect * uGrainDensityCells;
            vec2 seedShift = vec2(uGrainSeed * 19.37, uGrainSeed * 43.11);

            // Fine silver halide crystals (Irwin-Hall sum of 3 uniform hashes -> smooth bell distribution)
            float f1 = hash12(floor(filmCoord) + seedShift);
            float f2 = hash12(floor(filmCoord) + seedShift + vec2(127.1, 311.7));
            float f3 = hash12(floor(filmCoord) + seedShift + vec2(269.5, 183.3));
            float fineCrystal = (f1 + f2 + f3) / 1.5 - 1.0;

            // Medium clumped grain aggregates (organic Tri-X 400 grit, non-uniform)
            float clumpA = valueNoise(filmCoord * 0.44 + seedShift * 0.37) * 2.0 - 1.0;
            float clumpB = valueNoise(filmCoord * 0.23 + seedShift * 0.71 + vec2(41.3, 19.7)) * 2.0 - 1.0;
            float clumped = clumpA * 0.65 + clumpB * 0.35;

            float rawGrain = mix(fineCrystal, clumped, uGrainClumpMix);

            // Luminance bell envelope: strongest in midtones & lifted shadows, gentle fade in D-min & speculars
            float t = clamp(tone, 0.0, 1.0);
            float bell = pow(max(4.0 * t * (1.0 - t), 0.0), 0.70);
            float shadowTaper = smoothstep(0.02, 0.22, t);
            float envelope = bell * (0.28 + 0.72 * shadowTaper);

            return rawGrain * uGrainStrength * envelope;
        }

        float applyTriXToneCurve(float linearLum) {
            float exposed = max(linearLum * uExposureScale, 0.0);
            // Smooth photographic highlight shoulder (preserves bright sky/window separation)
            float shouldered = (exposed / (1.0 + exposed * uShoulderRollOff)) * (1.0 + uShoulderRollOff);
            float safeVal = clamp(shouldered, 0.0, 1.0);

            // Perceptual space + decisive Tri-X shadow toe
            float perceptual = pow(safeVal, 1.0 / 2.2);
            float toeShaped = pow(perceptual, 1.0 + uToeStrength * (1.0 - perceptual));

            // S-curve midtone contrast around Zone V pivot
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

        float applyVignette(vec2 frameUv) {
            vec2 d = (frameUv - 0.5) * 2.0;
            float r2 = dot(d, d);
            return clamp(1.0 - uVignetteStrength * r2 * 0.5, 0.72, 1.0);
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
        uniform vec2 uTexelStep;
        varying vec2 vTexCoord;
        varying vec2 vFrameUv;
    """ + SHARED_TRIX_CORE_GLSL + """
        float sampleLinearLum(vec2 coord) {
            vec3 srgb = clamp(texture2D(uTexture, coord).rgb, 0.0, 1.0);
            vec3 lin = pow(srgb, vec3(2.2));
            return dot(lin, uSpectralWeights);
        }

        void main() {
            float center = sampleLinearLum(vTexCoord);

            // Subtle 4-tap edge acutance (keeps masonry, foliage, and hair crisp)
            vec2 acStep = uTexelStep * 1.15;
            float nAvg = 0.25 * (
                sampleLinearLum(vTexCoord + vec2(acStep.x, 0.0)) +
                sampleLinearLum(vTexCoord - vec2(acStep.x, 0.0)) +
                sampleLinearLum(vTexCoord + vec2(0.0, acStep.y)) +
                sampleLinearLum(vTexCoord - vec2(0.0, acStep.y))
            );
            float detail = (center - nAvg) * smoothstep(0.015, 0.14, center);

            // Monochrome highlight halation / luminous bloom around intense light sources
            vec2 bStep1 = uTexelStep * 4.5;
            vec2 bStep2 = uTexelStep * 9.0;
            float bAccum = 0.0;
            float s1 = sampleLinearLum(vTexCoord + vec2(bStep1.x, bStep1.y));
            float s2 = sampleLinearLum(vTexCoord + vec2(-bStep1.x, bStep1.y));
            float s3 = sampleLinearLum(vTexCoord + vec2(bStep1.x, -bStep1.y));
            float s4 = sampleLinearLum(vTexCoord + vec2(-bStep1.x, -bStep1.y));
            float s5 = sampleLinearLum(vTexCoord + vec2(bStep2.x, 0.0));
            float s6 = sampleLinearLum(vTexCoord - vec2(bStep2.x, 0.0));
            float s7 = sampleLinearLum(vTexCoord + vec2(0.0, bStep2.y));
            float s8 = sampleLinearLum(vTexCoord - vec2(0.0, bStep2.y));

            bAccum += max(s1 - uBloomThreshold, 0.0) * 0.15;
            bAccum += max(s2 - uBloomThreshold, 0.0) * 0.15;
            bAccum += max(s3 - uBloomThreshold, 0.0) * 0.15;
            bAccum += max(s4 - uBloomThreshold, 0.0) * 0.15;
            bAccum += max(s5 - uBloomThreshold, 0.0) * 0.10;
            bAccum += max(s6 - uBloomThreshold, 0.0) * 0.10;
            bAccum += max(s7 - uBloomThreshold, 0.0) * 0.10;
            bAccum += max(s8 - uBloomThreshold, 0.0) * 0.10;

            float lum = max(center + detail * uAcutance + bAccum * uBloomStrength, 0.0);
            lum *= applyVignette(vFrameUv);

            float tone = applyTriXToneCurve(lum);
            tone = clamp(tone + triXGrain(vFrameUv, tone), 0.0, 1.0);

            gl_FragColor = vec4(vec3(tone) * uPaperTint, 1.0);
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

    /**
     * Exact 16-bit integer Bayer CFA demosaic to linear scene-referred sRGB.
     * Supports all 4 Camera2 CFA patterns:
     *   0 = RGGB, 1 = GRBG, 2 = GBRG, 3 = BGGR
     */
    const val RAW_DEMOSAIC_FRAGMENT_SHADER = """#version 300 es
        precision highp float;
        precision highp usampler2D;

        uniform usampler2D uRawTex;
        uniform ivec2 uRawSize;
        uniform int uCfaPattern;
        uniform vec4 uBlackLevel;      // [topLeft, topRight, bottomLeft, bottomRight] in 2x2 Bayer cell
        uniform float uWhiteLevel;
        uniform vec3 uWbGains;         // Neutral white balance gains (R, G, B)
        uniform float uPostRawBoost;   // Camera2 CONTROL_POST_RAW_SENSITIVITY_BOOST / 100.0
        uniform mat3 uCamToSrgb;       // Row-normalized Camera RAW -> Linear sRGB matrix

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

        // Returns Bayer color channel at pixel p: 0 = R, 1 = Gr/Gb (same row as R), 2 = Gb/Gr (same row as B), 3 = B
        int cfaChannel(ivec2 p) {
            int sub = (p.y & 1) * 2 + (p.x & 1);
            if (uCfaPattern == 0) { // RGGB
                return (sub == 0) ? 0 : (sub == 1) ? 1 : (sub == 2) ? 2 : 3;
            } else if (uCfaPattern == 1) { // GRBG
                return (sub == 0) ? 1 : (sub == 1) ? 0 : (sub == 2) ? 3 : 2;
            } else if (uCfaPattern == 2) { // GBRG
                return (sub == 0) ? 2 : (sub == 1) ? 3 : (sub == 2) ? 0 : 1;
            } else { // BGGR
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
                // On Red site
                camRgb = vec3(c, 0.25 * (l + r + t + b), 0.25 * (tl + tr + bl + br));
            } else if (ch == 3) {
                // On Blue site
                camRgb = vec3(0.25 * (tl + tr + bl + br), 0.25 * (l + r + t + b), c);
            } else if (ch == 1) {
                // On Green site in Red row (left/right are Red, top/bottom are Blue)
                camRgb = vec3(0.5 * (l + r), c, 0.5 * (t + b));
            } else {
                // On Green site in Blue row (left/right are Blue, top/bottom are Red)
                camRgb = vec3(0.5 * (t + b), c, 0.5 * (l + r));
            }

            // Apply white balance, Camera2 post-RAW sensitivity boost, and color-space matrix
            vec3 balanced = camRgb * uWbGains * uPostRawBoost;
            vec3 linearSrgb = max(uCamToSrgb * balanced, vec3(0.0));

            fragColor = vec4(linearSrgb, 1.0);
        }
    """

    // -------------------------------------------------------------------------
    // 3. PASS 2: FULL-RES STILL TRI-X 400 RENDER (Linear RAW or sRGB -> RGBA8)
    // -------------------------------------------------------------------------

    const val STILL_VERTEX_SHADER = """#version 300 es
        layout(location = 0) in vec2 aPosition;
        layout(location = 1) in vec2 aTexCoord;
        out vec2 vFrameUv;

        void main() {
            gl_Position = vec4(aPosition, 0.0, 1.0);
            // Map ndc (-1,-1)=top-left of readPixels output -> frameUv (0,0)
            vFrameUv = aTexCoord;
        }
    """

    const val STILL_TRIX_FRAGMENT_SHADER = """#version 300 es
        precision highp float;

        uniform sampler2D uSourceTex;
        uniform int uRotationDegrees;   // 0, 90, 180, 270 clockwise
        uniform vec2 uCropScale;        // Center-crop scale in rotated frame space
        uniform vec2 uTexelStep;        // Normalized 1 / sourceSize
        uniform float uInputIsLinear;   // 1.0 for 16-bit linear RAW FBO, 0.0 for sRGB JPEG fallback

        in vec2 vFrameUv;
        out vec4 fragColor;
    """ + SHARED_TRIX_CORE_GLSL + """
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

        float sampleLinearLum(vec2 srcUv) {
            vec3 rgb = max(texture(uSourceTex, clamp(srcUv, vec2(0.0), vec2(1.0))).rgb, vec3(0.0));
            vec3 lin = (uInputIsLinear > 0.5) ? rgb : pow(clamp(rgb, 0.0, 1.0), vec3(2.2));
            return dot(lin, uSpectralWeights);
        }

        void main() {
            vec2 srcUv = mapFrameToSourceUv(vFrameUv);
            float center = sampleLinearLum(srcUv);

            // Resolution-normalized acutance radius (~0.00075 of frame)
            vec2 acStep = max(uTexelStep * 1.4, vec2(0.00055));
            float nAvg = 0.25 * (
                sampleLinearLum(srcUv + vec2(acStep.x, 0.0)) +
                sampleLinearLum(srcUv - vec2(acStep.x, 0.0)) +
                sampleLinearLum(srcUv + vec2(0.0, acStep.y)) +
                sampleLinearLum(srcUv - vec2(0.0, acStep.y))
            );
            float detail = (center - nAvg) * smoothstep(0.015, 0.14, center);

            // Resolution-normalized monochrome highlight bloom (~0.4% and ~0.9% of image width)
            vec2 bStep1 = vec2(0.0038) * (uTexelStep / min(uTexelStep.x, uTexelStep.y));
            vec2 bStep2 = vec2(0.0085) * (uTexelStep / min(uTexelStep.x, uTexelStep.y));

            float bAccum = 0.0;
            bAccum += max(sampleLinearLum(srcUv + vec2( bStep1.x,  bStep1.y)) - uBloomThreshold, 0.0) * 0.15;
            bAccum += max(sampleLinearLum(srcUv + vec2(-bStep1.x,  bStep1.y)) - uBloomThreshold, 0.0) * 0.15;
            bAccum += max(sampleLinearLum(srcUv + vec2( bStep1.x, -bStep1.y)) - uBloomThreshold, 0.0) * 0.15;
            bAccum += max(sampleLinearLum(srcUv + vec2(-bStep1.x, -bStep1.y)) - uBloomThreshold, 0.0) * 0.15;
            bAccum += max(sampleLinearLum(srcUv + vec2( bStep2.x,  0.0)) - uBloomThreshold, 0.0) * 0.10;
            bAccum += max(sampleLinearLum(srcUv - vec2( bStep2.x,  0.0)) - uBloomThreshold, 0.0) * 0.10;
            bAccum += max(sampleLinearLum(srcUv + vec2( 0.0,  bStep2.y)) - uBloomThreshold, 0.0) * 0.10;
            bAccum += max(sampleLinearLum(srcUv - vec2( 0.0,  bStep2.y)) - uBloomThreshold, 0.0) * 0.10;

            float lum = max(center + detail * uAcutance + bAccum * uBloomStrength, 0.0);
            lum *= applyVignette(vFrameUv);

            float tone = applyTriXToneCurve(lum);
            tone = clamp(tone + triXGrain(vFrameUv, tone), 0.0, 1.0);

            fragColor = vec4(vec3(tone) * uPaperTint, 1.0);
        }
    """
}
