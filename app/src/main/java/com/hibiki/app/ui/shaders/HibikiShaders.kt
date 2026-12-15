package com.hibiki.app.ui.shaders

import android.graphics.ColorSpace
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import com.hibiki.app.ui.game.Ripple
import com.hibiki.app.ui.game.RippleKind
import com.hibiki.app.ui.theme.HibikiPalette
import kotlin.math.abs
import kotlin.math.min

/**
 * Dirty-check holder for [HibikiShaders.updateRippleShader] so palette colors and scale
 * are uploaded only when `(palette, scale)` changes rather than allocating every 120Hz frame.
 */
class RippleShaderCache {
    internal var lastScale: Float = -1f
    internal var lastPalette: HibikiPalette? = null
    internal var lastActiveSlots: Int = HibikiShaders.MAX_RIPPLE_SLOTS
}

/**
 * Procedural AGSL RuntimeShader definitions for API 33+ (Android 13+),
 * returning `null` cleanly on older APIs or unexpected shader compilation failures.
 */
object HibikiShaders {

    const val MAX_RIPPLE_SLOTS = 8

    fun createPaperInkShader(): RuntimeShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return runCatching { Api33Shaders.create(PAPER_INK_AGSL) }.getOrNull()
    }

    fun createRippleShader(): RuntimeShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return runCatching { Api33Shaders.create(RIPPLE_AGSL) }.getOrNull()
    }

    fun updatePaperInkShader(
        shader: RuntimeShader,
        canvasSize: Size,
        playfieldTopLeft: Offset,
        playfieldSize: Size,
        playfieldCornerRadiusPx: Float,
        palette: HibikiPalette,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return runCatching {
            Api33Shaders.updatePaperInk(
                shader = shader,
                canvasSize = canvasSize,
                playfieldTopLeft = playfieldTopLeft,
                playfieldSize = playfieldSize,
                playfieldCornerRadiusPx = playfieldCornerRadiusPx,
                palette = palette,
            )
            true
        }.getOrDefault(false)
    }

    fun updateRippleShader(
        shader: RuntimeShader,
        cache: RippleShaderCache,
        scale: Float,
        offsetX: Float,
        offsetY: Float,
        ripples: List<Ripple>,
        palette: HibikiPalette,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return runCatching {
            Api33Shaders.updateRipples(
                shader = shader,
                cache = cache,
                scale = scale,
                offsetX = offsetX,
                offsetY = offsetY,
                ripples = ripples,
                palette = palette,
            )
            true
        }.getOrDefault(false)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private object Api33Shaders {
        fun create(source: String): RuntimeShader = RuntimeShader(source)

        fun updatePaperInk(
            shader: RuntimeShader,
            canvasSize: Size,
            playfieldTopLeft: Offset,
            playfieldSize: Size,
            playfieldCornerRadiusPx: Float,
            palette: HibikiPalette,
        ) {
            shader.setFloatUniform("uResolution", canvasSize.width, canvasSize.height)
            shader.setFloatUniform(
                "uPlayfieldBounds",
                playfieldTopLeft.x,
                playfieldTopLeft.y,
                playfieldTopLeft.x + playfieldSize.width,
                playfieldTopLeft.y + playfieldSize.height,
            )
            shader.setFloatUniform("uPlayfieldRadius", playfieldCornerRadiusPx)
            shader.setColorUniform("uBaseColor", palette.background.toFrameworkColor())
            shader.setColorUniform("uPlayfieldColor", palette.playfield.toFrameworkColor())
            shader.setFloatUniform("uIsDark", if (palette.isDark) 1f else 0f)
        }

        fun updateRipples(
            shader: RuntimeShader,
            cache: RippleShaderCache,
            scale: Float,
            offsetX: Float,
            offsetY: Float,
            ripples: List<Ripple>,
            palette: HibikiPalette,
        ) {
            if (cache.lastScale <= 0f || abs(scale - cache.lastScale) >= 1e-4f) {
                shader.setFloatUniform("uScale", scale)
                cache.lastScale = scale
            }
            if (palette != cache.lastPalette) {
                val inkColor = palette.ink.toFrameworkColor()
                val goldColor = palette.chimeLitGold.toFrameworkColor()
                val portalColor = palette.portalIndigo.toFrameworkColor()
                shader.setColorUniform("uWallColor", inkColor)
                shader.setColorUniform("uStoneColor", inkColor)
                shader.setColorUniform("uChimeColor", goldColor)
                shader.setColorUniform("uPortalColor", portalColor)
                shader.setColorUniform("uClearColor", goldColor)
                cache.lastPalette = palette
            }

            val activeCount = min(ripples.size, MAX_RIPPLE_SLOTS)
            for (slot in 0 until activeCount) {
                val r = ripples[slot]
                val cx = offsetX + r.pos.x * scale
                val cy = offsetY + r.pos.y * scale
                val progress = (r.ageSec / r.maxAgeSec.coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
                val kindFloat = when (r.kind) {
                    RippleKind.WALL -> 0f
                    RippleKind.STONE -> 1f
                    RippleKind.CHIME -> 2f
                    RippleKind.PORTAL -> 3f
                    RippleKind.CLEAR -> 4f
                }
                shader.setFloatUniform(RIPPLE_UNIFORM_NAMES[slot], cx, cy, progress, kindFloat)
            }
            for (slot in activeCount until cache.lastActiveSlots) {
                shader.setFloatUniform(RIPPLE_UNIFORM_NAMES[slot], 0f, 0f, -1f, 0f)
            }
            cache.lastActiveSlots = activeCount
        }

        private fun Color.toFrameworkColor(): android.graphics.Color {
            val isP3 = colorSpace == ColorSpaces.DisplayP3
            val source = if (isP3 || colorSpace == ColorSpaces.Srgb) {
                this
            } else {
                convert(ColorSpaces.Srgb)
            }
            val fwSpace = ColorSpace.get(
                if (isP3) ColorSpace.Named.DISPLAY_P3 else ColorSpace.Named.SRGB,
            )
            return android.graphics.Color.valueOf(
                source.red,
                source.green,
                source.blue,
                source.alpha,
                fwSpace,
            )
        }
    }

    private val RIPPLE_UNIFORM_NAMES = arrayOf(
        "uRipple0",
        "uRipple1",
        "uRipple2",
        "uRipple3",
        "uRipple4",
        "uRipple5",
        "uRipple6",
        "uRipple7",
    )

    private const val PAPER_INK_AGSL = """
        uniform float2 uResolution;
        uniform float4 uPlayfieldBounds;
        uniform float uPlayfieldRadius;
        layout(color) uniform half4 uBaseColor;
        layout(color) uniform half4 uPlayfieldColor;
        uniform float uIsDark;

        float hash21(float2 p) {
            p = fract(p * float2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float valueNoise(float2 p) {
            float2 i = floor(p);
            float2 f = fract(p);
            float2 u = f * f * (3.0 - 2.0 * f);
            float a = hash21(i);
            float b = hash21(i + float2(1.0, 0.0));
            float c = hash21(i + float2(0.0, 1.0));
            float d = hash21(i + float2(1.0, 1.0));
            return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
        }

        float roundedBoxSdf(float2 p, float2 halfSize, float radius) {
            float2 q = abs(p) - halfSize + float2(radius, radius);
            return length(max(q, float2(0.0, 0.0))) + min(max(q.x, q.y), 0.0) - radius;
        }

        half4 main(float2 fragCoord) {
            float2 res = max(uResolution, float2(1.0, 1.0));
            float2 uv = fragCoord / res;
            float minDim = max(min(res.x, res.y), 1.0);
            float2 p = fragCoord / minDim;

            float grain = valueNoise(p * 115.0) - 0.5;
            float fiberA = valueNoise(float2(p.x * 38.0 + p.y * 7.0, p.y * 135.0)) - 0.5;
            float fiberB = valueNoise(float2(p.x * 125.0, p.y * 36.0 - p.x * 6.0)) - 0.5;
            float fibers = fiberA * 0.55 + fiberB * 0.45;
            float wash = valueNoise(p * 3.4) - 0.5;

            float2 pfCenter = (uPlayfieldBounds.xy + uPlayfieldBounds.zw) * 0.5;
            float2 pfHalf = max((uPlayfieldBounds.zw - uPlayfieldBounds.xy) * 0.5, float2(1.0, 1.0));
            float distBox = roundedBoxSdf(fragCoord - pfCenter, pfHalf, uPlayfieldRadius);
            float inPlayfield = 1.0 - smoothstep(-1.0, 1.0, distBox);

            half3 base = mix(uBaseColor.rgb, uPlayfieldColor.rgb, half(inPlayfield));

            float2 centered = uv - float2(0.5, 0.5);
            float radial = length(centered * float2(1.0, 1.15));
            float vignette = smoothstep(0.28, 0.95, radial);

            float contrast = grain * 0.38 + fibers * 0.62 + wash * 0.35;
            half3 shaded;
            if (uIsDark < 0.5) {
                float factor = 1.0 + contrast * 0.028 - vignette * 0.034;
                shaded = base * half(factor);
            } else {
                float darkVignette = 1.0 - vignette * 0.24;
                float fiberHighlight = max(0.0, contrast) * 0.008;
                shaded = base * half(darkVignette) + half3(half(fiberHighlight), half(fiberHighlight), half(fiberHighlight));
            }
            shaded = clamp(
                shaded,
                half3(0.0, 0.0, 0.0),
                half3(1.0, 1.0, 1.0)
            );
            return half4(shaded, half(1.0));
        }
    """

    private const val RIPPLE_AGSL = """
        uniform float uScale;
        uniform float4 uRipple0;
        uniform float4 uRipple1;
        uniform float4 uRipple2;
        uniform float4 uRipple3;
        uniform float4 uRipple4;
        uniform float4 uRipple5;
        uniform float4 uRipple6;
        uniform float4 uRipple7;
        layout(color) uniform half4 uWallColor;
        layout(color) uniform half4 uStoneColor;
        layout(color) uniform half4 uChimeColor;
        layout(color) uniform half4 uPortalColor;
        layout(color) uniform half4 uClearColor;

        half4 evalRipple(float2 fragCoord, float4 ripple) {
            float p = ripple.z;
            if (p < 0.0 || p >= 1.0) {
                return half4(0.0, 0.0, 0.0, 0.0);
            }

            float kind = ripple.w;
            float maxRadiusUnits = 95.0;
            float maxAlpha = 0.32;
            float echoWeight = 0.25;
            half3 tint = uWallColor.rgb;

            if (kind >= 3.5) {
                maxRadiusUnits = 420.0;
                maxAlpha = 0.46;
                echoWeight = 0.55;
                tint = uClearColor.rgb;
            } else if (kind >= 2.5) {
                maxRadiusUnits = 150.0;
                maxAlpha = 0.50;
                echoWeight = 0.55;
                tint = uPortalColor.rgb;
            } else if (kind >= 1.5) {
                maxRadiusUnits = 180.0;
                maxAlpha = 0.54;
                echoWeight = 0.50;
                tint = uChimeColor.rgb;
            } else if (kind >= 0.5) {
                maxRadiusUnits = 120.0;
                maxAlpha = 0.38;
                echoWeight = 0.35;
                tint = uStoneColor.rgb;
            }

            float scale = max(uScale, 0.1);
            float inv = 1.0 - p;
            float eased = 1.0 - inv * inv * inv;
            float radius1 = maxRadiusUnits * scale * eased;
            float width1 = (9.0 + 18.0 * p) * scale;

            float d = distance(fragCoord, ripple.xy);
            float x1 = (d - radius1) / max(width1, 1.0);
            float ring1 = exp(-x1 * x1 * 2.4);

            float radius2 = radius1 * 0.62;
            float width2 = width1 * 0.72;
            float x2 = (d - radius2) / max(width2, 1.0);
            float ring2 = exp(-x2 * x2 * 2.6) * echoWeight;

            float wash = (1.0 - smoothstep(0.0, radius1 + 1.0, d)) * inv * 0.12;
            float attack = smoothstep(0.0, 0.06, p);
            float decay = inv * inv;
            float alpha = clamp((ring1 + ring2 + wash) * attack * decay * maxAlpha, 0.0, 1.0);

            half a = half(alpha);
            return half4(tint * a, a);
        }

        half4 blendOver(half4 dst, half4 src) {
            return src + dst * (half(1.0) - src.a);
        }

        half4 main(float2 fragCoord) {
            half4 acc = half4(0.0, 0.0, 0.0, 0.0);
            acc = blendOver(acc, evalRipple(fragCoord, uRipple0));
            acc = blendOver(acc, evalRipple(fragCoord, uRipple1));
            acc = blendOver(acc, evalRipple(fragCoord, uRipple2));
            acc = blendOver(acc, evalRipple(fragCoord, uRipple3));
            acc = blendOver(acc, evalRipple(fragCoord, uRipple4));
            acc = blendOver(acc, evalRipple(fragCoord, uRipple5));
            acc = blendOver(acc, evalRipple(fragCoord, uRipple6));
            acc = blendOver(acc, evalRipple(fragCoord, uRipple7));
            return acc;
        }
    """
}
