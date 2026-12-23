package com.example.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

object BuiltInWallpapers {
    const val ID_PREFIX = "builtin_"

    val ALL: List<HomeWallpaperItem> = listOf(
        // 4 Gradients
        HomeWallpaperItem(
            id = "builtin_gradient_sunset",
            fileName = "",
            displayName = "Sunset Glow",
            dominantColorHex = 0xFFDB2777L,
            addedAtMillis = 0L,
            isPinned = false,
            isBuiltIn = true
        ),
        HomeWallpaperItem(
            id = "builtin_gradient_ocean",
            fileName = "",
            displayName = "Ocean Dusk",
            dominantColorHex = 0xFF0284C7L,
            addedAtMillis = 0L,
            isPinned = false,
            isBuiltIn = true
        ),
        HomeWallpaperItem(
            id = "builtin_gradient_aurora",
            fileName = "",
            displayName = "Emerald Aurora",
            dominantColorHex = 0xFF059669L,
            addedAtMillis = 0L,
            isPinned = false,
            isBuiltIn = true
        ),
        HomeWallpaperItem(
            id = "builtin_gradient_lavender",
            fileName = "",
            displayName = "Lavender Mist",
            dominantColorHex = 0xFFA78BFAL,
            addedAtMillis = 0L,
            isPinned = false,
            isBuiltIn = true
        ),
        // 4 Gradient + Blur
        HomeWallpaperItem(
            id = "builtin_grad_blur_berry",
            fileName = "",
            displayName = "Berry Blur",
            dominantColorHex = 0xFF9D174DL,
            addedAtMillis = 0L,
            isPinned = false,
            isBuiltIn = true
        ),
        HomeWallpaperItem(
            id = "builtin_grad_blur_lagoon",
            fileName = "",
            displayName = "Lagoon Blur",
            dominantColorHex = 0xFF0E7490L,
            addedAtMillis = 0L,
            isPinned = false,
            isBuiltIn = true
        ),
        HomeWallpaperItem(
            id = "builtin_grad_blur_ember",
            fileName = "",
            displayName = "Ember Blur",
            dominantColorHex = 0xFFEA580CL,
            addedAtMillis = 0L,
            isPinned = false,
            isBuiltIn = true
        ),
        HomeWallpaperItem(
            id = "builtin_grad_blur_iris",
            fileName = "",
            displayName = "Iris Blur",
            dominantColorHex = 0xFF4F46E5L,
            addedAtMillis = 0L,
            isPinned = false,
            isBuiltIn = true
        ),
        // 4 Gradient + Frost
        HomeWallpaperItem(
            id = "builtin_grad_frost_glacier",
            fileName = "",
            displayName = "Glacier Frost",
            dominantColorHex = 0xFF0284C7L,
            addedAtMillis = 0L,
            isPinned = false,
            isBuiltIn = true
        ),
        HomeWallpaperItem(
            id = "builtin_grad_frost_rose",
            fileName = "",
            displayName = "Rose Frost",
            dominantColorHex = 0xFFE11D48L,
            addedAtMillis = 0L,
            isPinned = false,
            isBuiltIn = true
        ),
        HomeWallpaperItem(
            id = "builtin_grad_frost_mint",
            fileName = "",
            displayName = "Mint Frost",
            dominantColorHex = 0xFF0D9488L,
            addedAtMillis = 0L,
            isPinned = false,
            isBuiltIn = true
        ),
        HomeWallpaperItem(
            id = "builtin_grad_frost_dusk",
            fileName = "",
            displayName = "Dusk Frost",
            dominantColorHex = 0xFF4338CAL,
            addedAtMillis = 0L,
            isPinned = false,
            isBuiltIn = true
        )
    )

    fun isBuiltIn(item: HomeWallpaperItem): Boolean =
        item.isBuiltIn || item.id.startsWith(ID_PREFIX)

    fun findById(id: String?): HomeWallpaperItem? =
        if (id.isNullOrBlank()) null else ALL.firstOrNull { it.id == id }

    fun renderBitmap(id: String, width: Int, height: Int): Bitmap {
        val w = width.coerceIn(64, 1440)
        val h = height.coerceIn(64, 2560)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

        when (id) {
            "builtin_gradient_sunset" -> drawLinearGradient(
                canvas, paint, w, h,
                intArrayOf(0xFF4C1D95.toInt(), 0xFFDB2777.toInt(), 0xFFF97316.toInt(), 0xFFFCD34D.toInt()),
                floatArrayOf(0f, 0.38f, 0.74f, 1f),
                0f, 0f, w.toFloat(), h.toFloat()
            )

            "builtin_gradient_ocean" -> drawLinearGradient(
                canvas, paint, w, h,
                intArrayOf(0xFF082F49.toInt(), 0xFF0369A1.toInt(), 0xFF0EA5E9.toInt(), 0xFF67E8F9.toInt()),
                floatArrayOf(0f, 0.42f, 0.78f, 1f),
                0f, h.toFloat(), w.toFloat(), 0f
            )

            "builtin_gradient_aurora" -> {
                drawLinearGradient(
                    canvas, paint, w, h,
                    intArrayOf(0xFF064E3B.toInt(), 0xFF047857.toInt(), 0xFF0F766E.toInt(), 0xFF0F172A.toInt()),
                    floatArrayOf(0f, 0.35f, 0.68f, 1f),
                    w.toFloat(), 0f, 0f, h.toFloat()
                )
                drawOrb(canvas, paint, w * 0.22f, h * 0.28f, max(w, h) * 0.48f, 0xAA34D399.toInt())
                drawOrb(canvas, paint, w * 0.80f, h * 0.62f, max(w, h) * 0.46f, 0x882DD4BF.toInt())
            }

            "builtin_gradient_lavender" -> drawLinearGradient(
                canvas, paint, w, h,
                intArrayOf(0xFF7C3AED.toInt(), 0xFFA78BFA.toInt(), 0xFFC4B5FD.toInt(), 0xFFFBCFE8.toInt()),
                floatArrayOf(0f, 0.36f, 0.70f, 1f),
                0f, 0f, w.toFloat(), h.toFloat()
            )

            // 4 Gradient + Blur
            "builtin_grad_blur_berry" -> {
                drawLinearGradient(
                    canvas, paint, w, h,
                    intArrayOf(0xFF3B0764.toInt(), 0xFF9D174D.toInt(), 0xFFE11D48.toInt(), 0xFFFB7185.toInt()),
                    floatArrayOf(0f, 0.36f, 0.72f, 1f),
                    0f, 0f, w.toFloat(), h.toFloat()
                )
                drawOrb(canvas, paint, w * 0.18f, h * 0.22f, max(w, h) * 0.54f, 0xDDC026D3.toInt())
                drawOrb(canvas, paint, w * 0.86f, h * 0.42f, max(w, h) * 0.50f, 0xCCF97316.toInt())
                drawOrb(canvas, paint, w * 0.28f, h * 0.78f, max(w, h) * 0.56f, 0xCC7E22CE.toInt())
                applySoftBlur(bitmap, radius = 6, passes = 2)
            }

            "builtin_grad_blur_lagoon" -> {
                drawLinearGradient(
                    canvas, paint, w, h,
                    intArrayOf(0xFF082F49.toInt(), 0xFF0E7490.toInt(), 0xFF0D9488.toInt(), 0xFF064E3B.toInt()),
                    floatArrayOf(0f, 0.35f, 0.70f, 1f),
                    w.toFloat(), 0f, 0f, h.toFloat()
                )
                drawOrb(canvas, paint, w * 0.22f, h * 0.20f, max(w, h) * 0.54f, 0xCC22D3EE.toInt())
                drawOrb(canvas, paint, w * 0.84f, h * 0.52f, max(w, h) * 0.52f, 0xBB34D399.toInt())
                drawOrb(canvas, paint, w * 0.26f, h * 0.84f, max(w, h) * 0.50f, 0xBB38BDF8.toInt())
                applySoftBlur(bitmap, radius = 6, passes = 2)
            }

            "builtin_grad_blur_ember" -> {
                drawLinearGradient(
                    canvas, paint, w, h,
                    intArrayOf(0xFF450A0A.toInt(), 0xFF9A3412.toInt(), 0xFFEA580C.toInt(), 0xFFF59E0B.toInt()),
                    floatArrayOf(0f, 0.38f, 0.72f, 1f),
                    0f, 0f, w.toFloat(), h.toFloat()
                )
                drawOrb(canvas, paint, w * 0.82f, h * 0.18f, max(w, h) * 0.54f, 0xDDFBBF24.toInt())
                drawOrb(canvas, paint, w * 0.18f, h * 0.48f, max(w, h) * 0.56f, 0xDDEF4444.toInt())
                drawOrb(canvas, paint, w * 0.72f, h * 0.82f, max(w, h) * 0.52f, 0xCCFDE047.toInt())
                applySoftBlur(bitmap, radius = 6, passes = 2)
            }

            "builtin_grad_blur_iris" -> {
                drawLinearGradient(
                    canvas, paint, w, h,
                    intArrayOf(0xFF1E1B4B.toInt(), 0xFF3730A3.toInt(), 0xFF6366F1.toInt(), 0xFF0284C7.toInt()),
                    floatArrayOf(0f, 0.36f, 0.70f, 1f),
                    0f, h.toFloat(), w.toFloat(), 0f
                )
                drawOrb(canvas, paint, w * 0.20f, h * 0.24f, max(w, h) * 0.54f, 0xDDA78BFA.toInt())
                drawOrb(canvas, paint, w * 0.84f, h * 0.38f, max(w, h) * 0.50f, 0xCC38BDF8.toInt())
                drawOrb(canvas, paint, w * 0.30f, h * 0.78f, max(w, h) * 0.56f, 0xCCEC4899.toInt())
                applySoftBlur(bitmap, radius = 6, passes = 2)
            }

            // 4 Gradient + Frost
            "builtin_grad_frost_glacier" -> {
                drawLinearGradient(
                    canvas, paint, w, h,
                    intArrayOf(0xFFBAE6FD.toInt(), 0xFF7DD3FC.toInt(), 0xFF818CF8.toInt(), 0xFFE0E7FF.toInt()),
                    floatArrayOf(0f, 0.34f, 0.68f, 1f),
                    0f, 0f, w.toFloat(), h.toFloat()
                )
                drawOrb(canvas, paint, w * 0.22f, h * 0.20f, max(w, h) * 0.52f, 0xBBFFFFFF.toInt())
                drawOrb(canvas, paint, w * 0.82f, h * 0.58f, max(w, h) * 0.48f, 0x8838BDF8.toInt())
                applySoftBlur(bitmap, radius = 5, passes = 2)
                drawFrostedSheenAndGrain(bitmap, canvas, paint, w, h, isDark = false)
            }

            "builtin_grad_frost_rose" -> {
                drawLinearGradient(
                    canvas, paint, w, h,
                    intArrayOf(0xFFFFE4E6.toInt(), 0xFFFDA4AF.toInt(), 0xFFC4B5FD.toInt(), 0xFFFED7AA.toInt()),
                    floatArrayOf(0f, 0.34f, 0.68f, 1f),
                    w.toFloat(), 0f, 0f, h.toFloat()
                )
                drawOrb(canvas, paint, w * 0.24f, h * 0.24f, max(w, h) * 0.52f, 0xAAFFFFFF.toInt())
                drawOrb(canvas, paint, w * 0.78f, h * 0.72f, max(w, h) * 0.50f, 0x88FB7185.toInt())
                applySoftBlur(bitmap, radius = 5, passes = 2)
                drawFrostedSheenAndGrain(bitmap, canvas, paint, w, h, isDark = false)
            }

            "builtin_grad_frost_mint" -> {
                drawLinearGradient(
                    canvas, paint, w, h,
                    intArrayOf(0xFF064E3B.toInt(), 0xFF0F766E.toInt(), 0xFF0284C7.toInt(), 0xFF0F172A.toInt()),
                    floatArrayOf(0f, 0.36f, 0.70f, 1f),
                    0f, 0f, w.toFloat(), h.toFloat()
                )
                drawOrb(canvas, paint, w * 0.24f, h * 0.26f, max(w, h) * 0.50f, 0x7734D399.toInt())
                drawOrb(canvas, paint, w * 0.80f, h * 0.62f, max(w, h) * 0.48f, 0x6667E8F9.toInt())
                applySoftBlur(bitmap, radius = 5, passes = 2)
                drawFrostedSheenAndGrain(bitmap, canvas, paint, w, h, isDark = true)
            }

            "builtin_grad_frost_dusk" -> {
                drawLinearGradient(
                    canvas, paint, w, h,
                    intArrayOf(0xFF0F172A.toInt(), 0xFF312E81.toInt(), 0xFF6D28D9.toInt(), 0xFF1E293B.toInt()),
                    floatArrayOf(0f, 0.38f, 0.72f, 1f),
                    w.toFloat(), 0f, 0f, h.toFloat()
                )
                drawOrb(canvas, paint, w * 0.22f, h * 0.22f, max(w, h) * 0.50f, 0x66818CF8.toInt())
                drawOrb(canvas, paint, w * 0.82f, h * 0.64f, max(w, h) * 0.50f, 0x55C084FC.toInt())
                applySoftBlur(bitmap, radius = 5, passes = 2)
                drawFrostedSheenAndGrain(bitmap, canvas, paint, w, h, isDark = true)
            }
            else -> canvas.drawColor(0xFF1F2937.toInt())
        }

        return bitmap
    }

    private fun drawLinearGradient(
        canvas: Canvas,
        paint: Paint,
        w: Int,
        h: Int,
        colors: IntArray,
        positions: FloatArray,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float
    ) {
        paint.shader = LinearGradient(x0, y0, x1, y1, colors, positions, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null
    }

    private fun drawOrb(
        canvas: Canvas,
        paint: Paint,
        cx: Float,
        cy: Float,
        radius: Float,
        centerColor: Int
    ) {
        val edgeColor = Color.argb(
            0,
            Color.red(centerColor),
            Color.green(centerColor),
            Color.blue(centerColor)
        )
        paint.shader = RadialGradient(
            cx,
            cy,
            radius.coerceAtLeast(1f),
            intArrayOf(centerColor, edgeColor),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), paint)
        paint.shader = null
    }

    private fun applySoftBlur(bitmap: Bitmap, radius: Int, passes: Int) {
        val w = bitmap.width
        val h = bitmap.height
        val smallW = min(w, 96).coerceAtLeast(16)
        val smallH = (smallW * (h.toFloat() / w.toFloat())).toInt().coerceIn(16, 160)
        val scaled = Bitmap.createScaledBitmap(bitmap, smallW, smallH, true)
        val blurred = HomeWallpaperStore.boxBlurBitmap(scaled, radius = radius, passes = passes)
        if (blurred !== scaled) scaled.recycle()
        val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val canvas = Canvas(bitmap)
        canvas.drawBitmap(
            blurred,
            null,
            android.graphics.Rect(0, 0, w, h),
            drawPaint
        )
        blurred.recycle()
    }

    private fun drawFrostedSheenAndGrain(
        bitmap: Bitmap,
        canvas: Canvas,
        paint: Paint,
        w: Int,
        h: Int,
        isDark: Boolean
    ) {
        // Diagonal glass reflection bands
        val sheenColor = if (isDark) 0x20FFFFFF else 0x55FFFFFF
        paint.shader = LinearGradient(
            0f,
            0f,
            w.toFloat(),
            h.toFloat(),
            intArrayOf(0x00FFFFFF, sheenColor, 0x00FFFFFF, sheenColor, 0x00FFFFFF),
            floatArrayOf(0f, 0.24f, 0.48f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null

        // Subtle deterministic frosted glass grain
        val grainW = min(w, 180)
        val grainH = (grainW * (h.toFloat() / w.toFloat())).toInt().coerceIn(64, 320)
        val pixels = IntArray(grainW * grainH)
        val rng = Random(if (isDark) 1999 else 2026)
        val maxAlpha = if (isDark) 18 else 22
        for (i in pixels.indices) {
            val bright = rng.nextBoolean()
            val alpha = rng.nextInt(maxAlpha)
            val c = if (bright) 255 else 0
            pixels[i] = (alpha shl 24) or (c shl 16) or (c shl 8) or c
        }
        val grain = Bitmap.createBitmap(pixels, grainW, grainH, Bitmap.Config.ARGB_8888)
        val grainPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(grain, null, android.graphics.Rect(0, 0, w, h), grainPaint)
        grain.recycle()
    }
}
