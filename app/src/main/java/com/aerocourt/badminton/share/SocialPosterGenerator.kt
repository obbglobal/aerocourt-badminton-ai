package com.aerocourt.badminton.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.*
import androidx.core.content.FileProvider
import com.aerocourt.badminton.i18n.AppStrings
import com.aerocourt.badminton.model.*
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.*

object SocialPosterGenerator {

    fun renderTrainingPoster(
        record: SwingRecord,
        fastestShuttle: SwingRecord?,
        totalSessionSwings: Int,
        lang: AppLanguage
    ): Bitmap {
        val W = 1080
        val H = 1520
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, W.toFloat(), H.toFloat(),
                intArrayOf(
                    Color.parseColor("#070B14"),
                    Color.parseColor("#0D1729"),
                    Color.parseColor("#09111E")
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, W.toFloat(), H.toFloat(), bgPaint)

        val glowShuttle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                210f, 290f, 380f,
                Color.argb(46, 163, 230, 53),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, W.toFloat(), 720f, glowShuttle)

        // Diagonal Anti-Crop "AeroCourt" Background Watermark
        canvas.save()
        canvas.rotate(-22f, W / 2f, H / 2f)
        val tileWmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(14, 148, 163, 184)
            textSize = 29f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.12f
        }
        var wy = -260f
        while (wy < H + 340f) {
            var wx = -360f
            while (wx < W + 420f) {
                canvas.drawText("AEROCOURT AI V3  •  SHUTTLE RADAR", wx, wy, tileWmPaint)
                wx += 640f
            }
            wy += 190f
        }
        canvas.restore()

        // Top Header & Brand Emblem
        drawRacketLogo(canvas, cx = 84f, cy = 88f, radius = 33f)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F8FAFC")
            textSize = 39f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 22f
        }
        canvas.drawText(
            if (lang == AppLanguage.ZH) "AeroCourt · 羽动智析 V3" else "AeroCourt AI Lab V3",
            136f, 82f, titlePaint
        )
        canvas.drawText(
            if (lang == AppLanguage.ZH) "羽毛球飞行球速 · 拍头极速 · 100分生物力学战报" else "Shuttlecock Speed · Racket Speed · 100-Pt Biomechanics",
            136f, 116f, subPaint
        )

        val pillRect = RectF(W - 316f, 48f, W - 48f, 120f)
        val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#162238") }
        val pillBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(115, 163, 230, 53)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(pillRect, 20f, 20f, pillBg)
        canvas.drawRoundRect(pillRect, 20f, 20f, pillBorder)

        val verPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A3E635")
            textSize = 21f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 18.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("AeroCourt v$APP_VERSION_NAME", pillRect.centerX(), 78f, verPaint)
        canvas.drawText(record.dateStr, pillRect.centerX(), 106f, timePaint)

        // 3 Hero KPI Cards: Shuttle Speed (Lime) | Racket Speed (Gold) | 100-Pt Score (Emerald)
        val cTop = 152f
        val cBot = 406f
        val card1 = RectF(48f, cTop, 362f, cBot)
        val card2 = RectF(384f, cTop, 696f, cBot)
        val card3 = RectF(718f, cTop, W - 48f, cBot)

        drawPanel(canvas, card1, "#111A2E", "#A3E635", 130)
        drawPanel(canvas, card2, "#111A2E", "#F59E0B", 115)
        drawPanel(canvas, card3, "#111A2E", "#10B981", 115)

        val lblP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 20.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val unitP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 22f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subMetaP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            textSize = 18.5f
        }

        // Card 1: Shuttle Speed
        canvas.drawText(if (lang == AppLanguage.ZH) "🏸 羽毛球离拍初速" else "🏸 SHUTTLE SPEED", card1.left + 20f, card1.top + 42f, lblP)
        val bigVolt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A3E635")
            textSize = 68f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val shStr = "%.1f".format(Locale.US, record.shuttleSpeedKmh)
        canvas.drawText(shStr, card1.left + 18f, card1.top + 136f, bigVolt)
        canvas.drawText("km/h", card1.left + 24f + bigVolt.measureText(shStr), card1.top + 134f, unitP)
        val shMode = AppStrings.shuttleModeBadge(lang, record.shuttleMeasured)
        canvas.drawText("$shMode · ${record.smashFactor}x", card1.left + 20f, card1.top + 186f, subMetaP)
        val bestSh = max(record.shuttleSpeedKmh, fastestShuttle?.shuttleSpeedKmh ?: record.shuttleSpeedKmh)
        canvas.drawText(
            if (lang == AppLanguage.ZH) "本组极速 ${"%.1f".format(Locale.US, bestSh)} km/h" else "Session Max ${"%.1f".format(Locale.US, bestSh)}",
            card1.left + 20f, card1.top + 222f, subMetaP.apply { color = Color.parseColor("#BEF264") }
        )

        // Card 2: Racket Speed
        canvas.drawText(if (lang == AppLanguage.ZH) "⚡ 拍头挥动极速" else "⚡ RACKET SPEED", card2.left + 20f, card2.top + 42f, lblP)
        val bigGold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F59E0B")
            textSize = 68f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val rkStr = "%.1f".format(Locale.US, record.peakSpeedKmh)
        canvas.drawText(rkStr, card2.left + 18f, card2.top + 136f, bigGold)
        canvas.drawText("km/h", card2.left + 24f + bigGold.measureText(rkStr), card2.top + 134f, unitP)
        val subMetaWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E2E8F0"); textSize = 18.5f }
        canvas.drawText(
            if (lang == AppLanguage.ZH) "手腕 ${record.wristSpeedKmh} · 鞭打 ${record.whipGain}x" else "Wrist ${record.wristSpeedKmh} · Whip ${record.whipGain}x",
            card2.left + 20f, card2.top + 186f, subMetaWhite
        )
        canvas.drawText(
            "${record.strokeType.fullTitle(lang)} · #$totalSessionSwings",
            card2.left + 20f, card2.top + 222f, Paint(subMetaWhite).apply { color = Color.parseColor("#38BDF8") }
        )

        // Card 3: 100-Pt Score
        canvas.drawText(if (lang == AppLanguage.ZH) "🎯 动作合理性总评" else "🎯 FORM SCORE", card3.left + 20f, card3.top + 42f, lblP)
        val bigEmerald = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#10B981")
            textSize = 72f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val scStr = record.totalScore.toString()
        canvas.drawText(scStr, card3.left + 20f, card3.top + 138f, bigEmerald)
        canvas.drawText("/100", card3.left + 26f + bigEmerald.measureText(scStr), card3.top + 134f, unitP)
        canvas.drawText(
            record.gradeLabel.get(lang),
            card3.left + 20f, card3.top + 186f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#34D399")
                textSize = 20f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
        )
        canvas.drawText(
            if (lang == AppLanguage.ZH) "加速 ${record.peakAccelMs2} m/s²" else "Accel ${record.peakAccelMs2} m/s²",
            card3.left + 20f, card3.top + 222f, subMetaWhite
        )

        // Middle Visual Analytics Card (Radar + 3-Curve Waveform)
        val vizCard = RectF(48f, 430f, W - 48f, 796f)
        drawPanel(canvas, vizCard, "#101829", "#334155", 130)

        val vizTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F5F9")
            textSize = 22f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(
            if (lang == AppLanguage.ZH) "五维动作雷达" else "5-Dim Radar",
            78f, 474f, vizTitlePaint
        )
        canvas.drawText(
            if (lang == AppLanguage.ZH) "球速(绿) · 拍速(金) · 手腕(蓝)" else "Shuttle(Lime) · Racket(Gold) · Wrist",
            516f, 474f, vizTitlePaint
        )
        drawPosterRadar(canvas, record.breakdown, lang, cx = 274f, cy = 630f, radius = 110f)
        drawPosterCurve(canvas, record.curvePoints, RectF(516f, 502f, W - 80f, 764f))

        // Five-Dimension Bars + Coach Advice Card
        val rubCard = RectF(48f, 820f, W - 48f, 1372f)
        drawPanel(canvas, rubCard, "#101829", "#334155", 130)
        canvas.drawText(
            if (lang == AppLanguage.ZH) "🧬 五维 100 分制评分明细与教练诊断" else "🧬 100-Pt 5-Dimension Breakdown & Coach Notes",
            80f, 866f, vizTitlePaint
        )

        var rowY = 910f
        val dimNamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            textSize = 21.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val dimScorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#10B981")
            textSize = 21.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val barTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B") }
        val barFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#10B981") }

        for (dim in record.breakdown) {
            canvas.drawText(dim.name.get(lang), 80f, rowY, dimNamePaint)
            canvas.drawText("${dim.score}/${dim.maxScore}", W - 80f, rowY, dimScorePaint)
            val track = RectF(80f, rowY + 11f, W - 80f, rowY + 25f)
            canvas.drawRoundRect(track, 7f, 7f, barTrackPaint)
            val ratio = (dim.score.toFloat() / dim.maxScore.toFloat()).coerceIn(0.06f, 1f)
            canvas.drawRoundRect(RectF(80f, rowY + 11f, 80f + track.width() * ratio, rowY + 25f), 7f, 7f, barFillPaint)
            rowY += 66f
        }

        val tipRect = RectF(76f, 1254f, W - 76f, 1346f)
        canvas.drawRoundRect(tipRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#162338") })
        val tipTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FDE68A")
            textSize = 20f
        }
        val summaryTip = if (record.issues.isEmpty()) {
            AppStrings.perfectFormMsg(lang)
        } else {
            "💡 " + record.issues.take(2).joinToString("  •  ") { it.get(lang) }
        }
        drawEllipsizedSingleOrTwoLines(canvas, summaryTip, tipRect.left + 20f, tipRect.top + 36f, tipRect.width() - 40f, tipTextPaint)

        // Official AeroCourt Watermark Footer Bar
        val footerRect = RectF(48f, 1396f, W - 48f, 1484f)
        val footerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                footerRect.left, footerRect.top, footerRect.right, footerRect.bottom,
                Color.parseColor("#0D2829"),
                Color.parseColor("#0F2038"),
                Shader.TileMode.CLAMP
            )
        }
        val footerStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(155, 163, 230, 53)
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        canvas.drawRoundRect(footerRect, 20f, 20f, footerBg)
        canvas.drawRoundRect(footerRect, 20f, 20f, footerStroke)

        drawRacketLogo(canvas, cx = 96f, cy = footerRect.centerY(), radius = 24f)

        val wmMainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F8FAFC")
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val wmSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A3E635")
            textSize = 18.5f
        }
        canvas.drawText("AeroCourt", 134f, footerRect.top + 38f, wmMainPaint)
        canvas.drawText(
            if (lang == AppLanguage.ZH) "AI 羽毛球球速雷达与动作评估系统 · 官方认证水印"
            else "Verified by AeroCourt AI Shuttlecock Radar · Official Watermark",
            134f, footerRect.top + 68f, wmSubPaint
        )

        val wmStampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 56, 189, 248)
            textSize = 19f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("AEROCOURT AI • v$APP_VERSION_NAME", footerRect.right - 26f, footerRect.centerY() + 7f, wmStampPaint)

        return bmp
    }

    fun sharePosterToSocialMedia(
        context: Context,
        bitmap: Bitmap,
        record: SwingRecord,
        lang: AppLanguage
    ) {
        val shareDir = File(context.cacheDir, "shares").apply { mkdirs() }
        val outFile = File(shareDir, "AeroCourt_V3_Shot_${record.id}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val shareText = if (lang == AppLanguage.ZH) {
            "🏸 我在 AeroCourt 羽动智析 V3 测出了 ${record.shuttleSpeedKmh} km/h 的羽毛球球速（拍速 ${record.peakSpeedKmh} km/h，动作评分 ${record.totalScore}/100）！"
        } else {
            "🏸 Clocked ${record.shuttleSpeedKmh} km/h shuttlecock speed (${record.peakSpeedKmh} km/h racket, ${record.totalScore}/100 form score) on AeroCourt AI V3!"
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, shareText)
            clipData = ClipData.newRawUri("AeroCourt", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, AppStrings.shareChooserTitle(lang)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun drawPanel(canvas: Canvas, rect: RectF, bgHex: String, borderHex: String, borderAlpha: Int) {
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(bgHex) }
        val borderColor = Color.parseColor(borderHex)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(borderAlpha, Color.red(borderColor), Color.green(borderColor), Color.blue(borderColor))
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        canvas.drawRoundRect(rect, 22f, 22f, bg)
        canvas.drawRoundRect(rect, 22f, 22f, stroke)
    }

    private fun drawRacketLogo(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        canvas.drawCircle(cx, cy, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#13233A") })
        canvas.drawCircle(cx, cy, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A3E635")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        })
        canvas.drawCircle(cx + radius * 0.18f, cy - radius * 0.18f, radius * 0.36f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#10B981")
            style = Paint.Style.STROKE
            strokeWidth = 4f
        })
        canvas.drawLine(
            cx - radius * 0.08f, cy + radius * 0.08f,
            cx - radius * 0.48f, cy + radius * 0.48f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#06B6D4")
                strokeWidth = 4.5f
                strokeCap = Paint.Cap.ROUND
            }
        )
    }

    private fun drawPosterRadar(
        canvas: Canvas,
        breakdown: List<DimensionScore>,
        lang: AppLanguage,
        cx: Float,
        cy: Float,
        radius: Float
    ) {
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 148, 163, 184)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        for (lv in listOf(0.25f, 0.5f, 0.75f, 1.0f)) {
            val p = Path()
            for (i in 0 until 5) {
                val ang = (-PI / 2.0 + i * 2.0 * PI / 5.0).toFloat()
                val x = cx + cos(ang) * radius * lv
                val y = cy + sin(ang) * radius * lv
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            canvas.drawPath(p, gridPaint)
        }

        if (breakdown.size == 5) {
            val valPath = Path()
            val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                textSize = 18f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            breakdown.forEachIndexed { i, dim ->
                val ratio = (dim.score.toFloat() / dim.maxScore.toFloat()).coerceIn(0.12f, 1f)
                val ang = (-PI / 2.0 + i * 2.0 * PI / 5.0).toFloat()
                val x = cx + cos(ang) * radius * ratio
                val y = cy + sin(ang) * radius * ratio
                if (i == 0) valPath.moveTo(x, y) else valPath.lineTo(x, y)
                canvas.drawText(dim.shortAxisLabel.get(lang), cx + cos(ang) * (radius + 28f), cy + sin(ang) * (radius + 23f) + 6f, axisPaint)
            }
            valPath.close()
            canvas.drawPath(valPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(80, 16, 185, 129)
                style = Paint.Style.FILL
            })
            canvas.drawPath(valPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#10B981")
                style = Paint.Style.STROKE
                strokeWidth = 5f
            })
        }
    }

    private fun drawPosterCurve(canvas: Canvas, samples: List<CurveSample>, rect: RectF) {
        if (samples.size < 2) return
        val maxRk = samples.maxOf { it.racketKmh }
        val maxSh = samples.mapNotNull { it.shuttleKmh }.maxOrNull() ?: 0f
        val maxSpd = max(130f, max(maxRk, maxSh) * 1.16f)
        fun xOf(i: Int) = rect.left + (i.toFloat() / (samples.size - 1)) * rect.width()
        fun yOf(kmh: Float) = rect.bottom - (kmh / maxSpd).coerceIn(0f, 1f) * (rect.height() * 0.88f) - 10f

        val wristPath = Path()
        val racketPath = Path()
        val shuttlePath = Path()
        var shStarted = false
        var peakIdx = 0

        samples.forEachIndexed { idx, s ->
            if (s.isPeak) peakIdx = idx
            val x = xOf(idx)
            if (idx == 0) {
                wristPath.moveTo(x, yOf(s.wristKmh))
                racketPath.moveTo(x, yOf(s.racketKmh))
            } else {
                wristPath.lineTo(x, yOf(s.wristKmh))
                racketPath.lineTo(x, yOf(s.racketKmh))
            }
            if (s.shuttleKmh != null) {
                if (!shStarted) {
                    shuttlePath.moveTo(x, yOf(s.shuttleKmh))
                    shStarted = true
                } else {
                    shuttlePath.lineTo(x, yOf(s.shuttleKmh))
                }
            }
        }

        canvas.drawPath(wristPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#06B6D4"); style = Paint.Style.STROKE; strokeWidth = 4f
        })
        canvas.drawPath(racketPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F59E0B"); style = Paint.Style.STROKE; strokeWidth = 5.5f
        })
        if (shStarted) {
            canvas.drawPath(shuttlePath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#A3E635"); style = Paint.Style.STROKE; strokeWidth = 6.2f
            })
        }

        val px = xOf(peakIdx)
        val topVal = samples[peakIdx].shuttleKmh ?: samples[peakIdx].racketKmh
        canvas.drawCircle(px, yOf(topVal), 9.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#A3E635") })
    }

    private fun drawEllipsizedSingleOrTwoLines(
        canvas: Canvas,
        text: String,
        x: Float,
        firstLineY: Float,
        maxWidth: Float,
        paint: Paint
    ) {
        if (paint.measureText(text) <= maxWidth) {
            canvas.drawText(text, x, firstLineY + 12f, paint)
            return
        }
        var cut = text.length
        while (cut > 1 && paint.measureText(text, 0, cut) > maxWidth) cut--
        val line1 = text.substring(0, cut)
        var rem = text.substring(cut).trimStart()
        while (rem.length > 2 && paint.measureText("$rem…") > maxWidth) rem = rem.dropLast(1)
        val line2 = if (rem.length < text.length - cut) "$rem…" else rem
        canvas.drawText(line1, x, firstLineY - 2f, paint)
        canvas.drawText(line2, x, firstLineY + 26f, paint)
    }
}
