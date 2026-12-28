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
        fastestSwing: SwingRecord?,
        totalSessionSwings: Int,
        lang: AppLanguage
    ): Bitmap {
        val W = 1080
        val H = 1480
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // 1. Deep Sport-Tech Gradient Background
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

        // Subtle Radial Glow behind Hero Cards
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                280f, 310f, 420f,
                Color.argb(46, 245, 158, 11),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, W.toFloat(), 750f, glowPaint)

        val glowPaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                820f, 310f, 420f,
                Color.argb(44, 16, 185, 129),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, W.toFloat(), 750f, glowPaint2)

        // 2. Diagonal Anti-Crop Tiled "AeroCourt" Background Watermark
        canvas.save()
        canvas.rotate(-22f, W / 2f, H / 2f)
        val tileWmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(13, 148, 163, 184)
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.14f
        }
        var wy = -260f
        while (wy < H + 340f) {
            var wx = -360f
            while (wx < W + 420f) {
                canvas.drawText("AEROCOURT AI  •  BADMINTON", wx, wy, tileWmPaint)
                wx += 620f
            }
            wy += 190f
        }
        canvas.restore()

        // 3. Top Header & Brand Emblem
        drawRacketLogo(canvas, cx = 86f, cy = 88f, radius = 34f)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F8FAFC")
            textSize = 40f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 23f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText(
            if (lang == AppLanguage.ZH) "AeroCourt · 羽动智析" else "AeroCourt AI Lab",
            140f, 82f, titlePaint
        )
        canvas.drawText(
            if (lang == AppLanguage.ZH) "羽毛球挥拍智能测速与100分制诊断报告" else "Badminton Swing Speed & 100-Pt Biomechanics",
            140f, 116f, subPaint
        )

        // Top-right Version & Timestamp Pill
        val pillRect = RectF(W - 320f, 48f, W - 48f, 120f)
        val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#162238") }
        val pillBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 6, 182, 212)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(pillRect, 20f, 20f, pillBg)
        canvas.drawRoundRect(pillRect, 20f, 20f, pillBorder)

        val verPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#06B6D4")
            textSize = 21f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 19f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("AeroCourt v$APP_VERSION_NAME", pillRect.centerX(), 78f, verPaint)
        canvas.drawText(record.dateStr, pillRect.centerX(), 106f, timePaint)

        // 4. Dual Hero KPI Cards (Peak/Max Speed + 100-Pt Score)
        val cardTop = 152f
        val cardBottom = 418f
        val leftCard = RectF(48f, cardTop, 524f, cardBottom)
        val rightCard = RectF(556f, cardTop, W - 48f, cardBottom)

        drawPanel(canvas, leftCard, "#111A2E", "#F59E0B", 115)
        drawPanel(canvas, rightCard, "#111A2E", "#10B981", 115)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 23f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val maxBest = max(record.peakSpeedKmh, fastestSwing?.peakSpeedKmh ?: record.peakSpeedKmh)
        val isBest = record.peakSpeedKmh >= maxBest - 0.05f
        val speedTitle = when {
            lang == AppLanguage.ZH && isBest -> "🏆 最快拍头挥速 (MAX)"
            lang == AppLanguage.ZH -> "⚡ 本拍峰值挥速"
            isBest -> "🏆 MAX RACKET SPEED"
            else -> "⚡ PEAK RACKET SPEED"
        }
        canvas.drawText(speedTitle, leftCard.left + 30f, leftCard.top + 48f, labelPaint)

        val bigGold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F59E0B")
            textSize = 92f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val speedStr = "%.1f".format(Locale.US, record.peakSpeedKmh)
        canvas.drawText(speedStr, leftCard.left + 28f, leftCard.top + 154f, bigGold)
        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("km/h", leftCard.left + 36f + bigGold.measureText(speedStr), leftCard.top + 152f, unitPaint)

        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            textSize = 22f
        }
        val shuttleLine = if (lang == AppLanguage.ZH) {
            "理论初速 ~${record.estShuttleKmh} km/h · 本组 ${totalSessionSwings} 拍 (极速 ${"%.1f".format(Locale.US, maxBest)})"
        } else {
            "Shuttle ~${record.estShuttleKmh} km/h · $totalSessionSwings Swings (Best ${"%.1f".format(Locale.US, maxBest)})"
        }
        canvas.drawText(shuttleLine, leftCard.left + 30f, leftCard.top + 206f, metaPaint.apply { textSize = 20.5f })

        val strokeBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
            textSize = 21f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val strokeInfo = if (lang == AppLanguage.ZH) {
            "技术动作：${record.strokeType.fullTitle(lang)}  |  鞭打增益 ${record.whipGain}x"
        } else {
            "Stroke: ${record.strokeType.fullTitle(lang)}  |  Whip ${record.whipGain}x"
        }
        canvas.drawText(strokeInfo, leftCard.left + 30f, leftCard.top + 242f, strokeBadgePaint)

        // Right Card: 100-Point Score
        canvas.drawText(
            if (lang == AppLanguage.ZH) "🎯 动作合理性总评" else "🎯 BIOMECHANICS SCORE",
            rightCard.left + 30f, rightCard.top + 48f, labelPaint
        )
        val bigEmerald = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#10B981")
            textSize = 96f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val scoreStr = record.totalScore.toString()
        canvas.drawText(scoreStr, rightCard.left + 30f, rightCard.top + 156f, bigEmerald)
        canvas.drawText(
            if (lang == AppLanguage.ZH) "/ 100分" else "/ 100 PTS",
            rightCard.left + 40f + bigEmerald.measureText(scoreStr),
            rightCard.top + 152f,
            unitPaint
        )

        val gradePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#34D399")
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(record.gradeLabel.get(lang), rightCard.left + 30f, rightCard.top + 208f, gradePaint)

        val accelInfo = if (lang == AppLanguage.ZH) {
            "手腕速度 ${record.wristSpeedKmh} km/h  |  峰值加速 ${record.peakAccelMs2} m/s²"
        } else {
            "Wrist ${record.wristSpeedKmh} km/h  |  Accel ${record.peakAccelMs2} m/s²"
        }
        canvas.drawText(accelInfo, rightCard.left + 30f, rightCard.top + 242f, metaPaint)

        // 5. Middle Visual Analytics Card (Radar Chart + Velocity Curve)
        val vizCard = RectF(48f, 444f, W - 48f, 804f)
        drawPanel(canvas, vizCard, "#101829", "#334155", 130)

        drawPosterRadar(canvas, record.breakdown, lang, cx = 278f, cy = 636f, radius = 112f)
        val vizTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F5F9")
            textSize = 23f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(
            if (lang == AppLanguage.ZH) "五维动作雷达 (虚线:专业基准)" else "5-Dim Radar (Gold: Pro Ref)",
            78f, 486f, vizTitlePaint
        )
        canvas.drawText(
            if (lang == AppLanguage.ZH) "拍头(金) vs 手腕(蓝) 速度曲线" else "Racket (Gold) vs Wrist (Cyan)",
            530f, 486f, vizTitlePaint
        )
        drawPosterCurve(canvas, record.curvePoints, RectF(530f, 514f, W - 82f, 770f))

        // 6. Five-Dimension Bars + Coach Advice Card
        val rubCard = RectF(48f, 830f, W - 48f, 1340f)
        drawPanel(canvas, rubCard, "#101829", "#334155", 130)

        canvas.drawText(
            if (lang == AppLanguage.ZH) "🧬 五维 100 分制评分明细与教练诊断" else "🧬 100-Pt 5-Dimension Breakdown & Coach Notes",
            80f, 876f, vizTitlePaint
        )

        var rowY = 918f
        val dimNamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            textSize = 22f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val dimScorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#10B981")
            textSize = 22f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val barTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B") }
        val barFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#10B981") }

        for (dim in record.breakdown) {
            canvas.drawText(dim.name.get(lang), 80f, rowY, dimNamePaint)
            canvas.drawText("${dim.score}/${dim.maxScore}", W - 80f, rowY, dimScorePaint)

            val track = RectF(80f, rowY + 12f, W - 80f, rowY + 26f)
            canvas.drawRoundRect(track, 7f, 7f, barTrackPaint)
            val ratio = (dim.score.toFloat() / dim.maxScore.toFloat()).coerceIn(0.06f, 1f)
            val fill = RectF(80f, rowY + 12f, 80f + track.width() * ratio, rowY + 26f)
            canvas.drawRoundRect(fill, 7f, 7f, barFillPaint)
            rowY += 64f
        }

        // Coach Highlight Box
        val tipRect = RectF(76f, 1242f, W - 76f, 1318f)
        val tipBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#162338") }
        canvas.drawRoundRect(tipRect, 14f, 14f, tipBg)
        val tipTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FDE68A")
            textSize = 20.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val summaryTip = if (record.issues.isEmpty()) {
            AppStrings.perfectFormMsg(lang)
        } else {
            val joined = record.issues.take(2).joinToString("  •  ") { it.get(lang) }
            "💡 $joined"
        }
        drawEllipsizedSingleOrTwoLines(canvas, summaryTip, tipRect.left + 20f, tipRect.top + 32f, tipRect.width() - 40f, tipTextPaint)

        // 7. Prominent Official "AeroCourt" Brand Watermark Footer Bar
        val footerRect = RectF(48f, 1364f, W - 48f, 1448f)
        val footerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                footerRect.left, footerRect.top, footerRect.right, footerRect.bottom,
                Color.parseColor("#0D2829"),
                Color.parseColor("#0F2038"),
                Shader.TileMode.CLAMP
            )
        }
        val footerStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(140, 16, 185, 129)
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
            letterSpacing = 0.05f
        }
        val wmSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6EE7B7")
            textSize = 18.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText("AeroCourt", 134f, footerRect.top + 38f, wmMainPaint)
        canvas.drawText(
            if (lang == AppLanguage.ZH) "AI 羽毛球挥拍测速与动作评估系统 · 官方认证水印"
            else "Verified by AeroCourt AI Badminton Lab · Official Watermark",
            134f, footerRect.top + 66f, wmSubPaint
        )

        val wmStampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 56, 189, 248)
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
        val outFile = File(shareDir, "AeroCourt_Swing_${record.id}_v210.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val shareText = if (lang == AppLanguage.ZH) {
            "🏸 我在 AeroCourt 羽动智析测出了 ${record.peakSpeedKmh} km/h 的拍头挥速，动作合理性得分 ${record.totalScore}/100（${record.gradeLetter}级）！"
        } else {
            "🏸 Just hit ${record.peakSpeedKmh} km/h racket speed with a ${record.totalScore}/100 (${record.gradeLetter}) biomechanics score on AeroCourt AI!"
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
        canvas.drawRoundRect(rect, 24f, 24f, bg)
        canvas.drawRoundRect(rect, 24f, 24f, stroke)
    }

    private fun drawRacketLogo(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#13233A") }
        val badgeRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#10B981")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawCircle(cx, cy, radius, badgeBg)
        canvas.drawCircle(cx, cy, radius, badgeRing)

        val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#10B981")
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        val shaftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#06B6D4")
            strokeWidth = 4.5f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawCircle(cx + radius * 0.18f, cy - radius * 0.18f, radius * 0.36f, headPaint)
        canvas.drawLine(
            cx - radius * 0.08f, cy + radius * 0.08f,
            cx - radius * 0.48f, cy + radius * 0.48f,
            shaftPaint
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

        val refPath = Path()
        for (i in 0 until 5) {
            val ang = (-PI / 2.0 + i * 2.0 * PI / 5.0).toFloat()
            val x = cx + cos(ang) * radius * 0.90f
            val y = cy + sin(ang) * radius * 0.90f
            if (i == 0) refPath.moveTo(x, y) else refPath.lineTo(x, y)
        }
        refPath.close()
        val refPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 245, 158, 11)
            style = Paint.Style.STROKE
            strokeWidth = 3f
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        canvas.drawPath(refPath, refPaint)

        if (breakdown.size == 5) {
            val valPath = Path()
            val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                textSize = 18.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            breakdown.forEachIndexed { i, dim ->
                val ratio = (dim.score.toFloat() / dim.maxScore.toFloat()).coerceIn(0.12f, 1f)
                val ang = (-PI / 2.0 + i * 2.0 * PI / 5.0).toFloat()
                val x = cx + cos(ang) * radius * ratio
                val y = cy + sin(ang) * radius * ratio
                if (i == 0) valPath.moveTo(x, y) else valPath.lineTo(x, y)

                val lx = cx + cos(ang) * (radius + 28f)
                val ly = cy + sin(ang) * (radius + 24f) + 6f
                canvas.drawText(dim.shortAxisLabel.get(lang), lx, ly, axisPaint)
            }
            valPath.close()
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(80, 16, 185, 129)
                style = Paint.Style.FILL
            }
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#10B981")
                style = Paint.Style.STROKE
                strokeWidth = 5f
            }
            canvas.drawPath(valPath, fillPaint)
            canvas.drawPath(valPath, strokePaint)
        }
    }

    private fun drawPosterCurve(canvas: Canvas, samples: List<CurveSample>, rect: RectF) {
        if (samples.size < 2) return
        val maxSpd = max(120f, samples.maxOf { it.racketKmh } * 1.18f)
        fun xOf(i: Int) = rect.left + (i.toFloat() / (samples.size - 1)) * rect.width()
        fun yOf(kmh: Float) = rect.bottom - (kmh / maxSpd).coerceIn(0f, 1f) * (rect.height() * 0.88f) - 10f

        val wristPath = Path()
        val racketPath = Path()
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
        }

        val wristPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#06B6D4")
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
        }
        val racketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F59E0B")
            style = Paint.Style.STROKE
            strokeWidth = 6.5f
        }
        canvas.drawPath(wristPath, wristPaint)
        canvas.drawPath(racketPath, racketPaint)

        val px = xOf(peakIdx)
        val py = yOf(samples[peakIdx].racketKmh)
        val peakLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 244, 63, 94)
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            pathEffect = DashPathEffect(floatArrayOf(8f, 8f), 0f)
        }
        canvas.drawLine(px, rect.top, px, rect.bottom, peakLine)
        canvas.drawCircle(px, py, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F43F5E") })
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
        while (cut > 1 && paint.measureText(text, 0, cut) > maxWidth) {
            cut--
        }
        val line1 = text.substring(0, cut)
        var rem = text.substring(cut).trimStart()
        while (rem.length > 2 && paint.measureText("$rem…") > maxWidth) {
            rem = rem.dropLast(1)
        }
        val line2 = if (rem.length < text.length - cut) "$rem…" else rem
        canvas.drawText(line1, x, firstLineY - 2f, paint)
        canvas.drawText(line2, x, firstLineY + 26f, paint)
    }
}
