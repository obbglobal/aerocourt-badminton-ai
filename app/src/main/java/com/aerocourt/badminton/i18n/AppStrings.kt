package com.aerocourt.badminton.i18n

import com.aerocourt.badminton.model.AppLanguage

object AppStrings {
    fun appTitle(l: AppLanguage) = if (l == AppLanguage.ZH) "羽动智析 AeroCourt AI" else "AeroCourt AI"
    fun frontCam(l: AppLanguage) = if (l == AppLanguage.ZH) "🔄 前置" else "🔄 Front"
    fun rearCam(l: AppLanguage) = if (l == AppLanguage.ZH) "🔄 后置60帧" else "🔄 Rear 60fps"
    fun voiceOn(l: AppLanguage) = if (l == AppLanguage.ZH) "🔊 语音" else "🔊 Voice"
    fun voiceOff(l: AppLanguage) = if (l == AppLanguage.ZH) "🔇 静音" else "🔇 Mute"
    fun autoLangTag(l: AppLanguage) = if (l == AppLanguage.ZH) "自动" else "Auto"
    fun checkUpdate(l: AppLanguage) = if (l == AppLanguage.ZH) "⬆️ 检查更新" else "⬆️ Update"

    fun cameraPermPrompt(l: AppLanguage) = if (l == AppLanguage.ZH) {
        "需要相机权限以实时追踪羽毛球飞行球速、3D骨骼与拍头极速"
    } else {
        "Camera permission is required for live shuttlecock speed & 3D swing analysis"
    }

    fun grantCameraBtn(l: AppLanguage) = if (l == AppLanguage.ZH) "授权开启手机摄像头" else "Grant Camera Access"
    fun liveShuttleSpeed(l: AppLanguage) = if (l == AppLanguage.ZH) "🏸 实时羽毛球速" else "🏸 SHUTTLE SPEED"
    fun liveTipSpeed(l: AppLanguage) = if (l == AppLanguage.ZH) "⚡ 瞬时拍头挥速" else "⚡ RACKET SPEED"
    fun expandStage(l: AppLanguage, expanded: Boolean) = when {
        l == AppLanguage.ZH && expanded -> "⤡ 标准视图"
        l == AppLanguage.ZH && !expanded -> "⤢ 放大镜头"
        expanded -> "⤡ Split View"
        else -> "⤢ Expand Cam"
    }

    fun hudAngles(l: AppLanguage, elbow: Int, shoulder: Int, isRight: Boolean): String {
        return if (l == AppLanguage.ZH) {
            "肘角 ${elbow}° | 抬肘 ${shoulder}° | ${if (isRight) "右手" else "左手"}"
        } else {
            "Elbow ${elbow}° | Lift ${shoulder}° | ${if (isRight) "R-Arm" else "L-Arm"}"
        }
    }

    fun recalibrateBtn(l: AppLanguage) = if (l == AppLanguage.ZH) "🎯 标定比例" else "🎯 Calibrate"
    fun simLabel(l: AppLanguage) = if (l == AppLanguage.ZH) "V3实弹仿真:" else "V3 Sim:"
    fun simPro(l: AppLanguage) = if (l == AppLanguage.ZH) "🏆 专业重杀测球速" else "🏆 Pro Smash"
    fun simClub(l: AppLanguage) = if (l == AppLanguage.ZH) "⚡ 进阶高远球" else "⚡ High Clear"
    fun simAmateur(l: AppLanguage) = if (l == AppLanguage.ZH) "⚠️ 业余切拍" else "⚠️ Amateur"

    fun sharePosterBtn(l: AppLanguage) = if (l == AppLanguage.ZH) "🖼️ 晒图转发社交媒体" else "🖼️ Share Result Image"
    fun exportCsvBtn(l: AppLanguage) = if (l == AppLanguage.ZH) "📤 导出CSV" else "📤 Export CSV"

    fun maxShuttleCardTitle(l: AppLanguage) = if (l == AppLanguage.ZH) "🏸 最快羽毛球球速 (MAX)" else "🏸 MAX SHUTTLE SPEED"
    fun shuttleModeBadge(l: AppLanguage, measured: Boolean?) = when {
        measured == null && l == AppLanguage.ZH -> "等待击球测速"
        measured == null -> "Ready for shot"
        measured && l == AppLanguage.ZH -> "🎯 光学实测 V₀"
        measured -> "🎯 Optical V₀"
        l == AppLanguage.ZH -> "📐 空挥气动推算"
        else -> "📐 Shadow Est."
    }

    fun maxSpeedCardTitle(l: AppLanguage) = if (l == AppLanguage.ZH) "🏆 最快拍头挥速 (MAX)" else "🏆 MAX RACKET SPEED"
    fun smashFactorSub(l: AppLanguage, smashFactor: Float?, curRacket: Float?) = when {
        smashFactor != null && curRacket != null && l == AppLanguage.ZH -> "本拍拍速 $curRacket · 传递比 ${smashFactor}x"
        smashFactor != null && curRacket != null -> "Shot $curRacket · Smash ${smashFactor}x"
        l == AppLanguage.ZH -> "自动锁定最快拍速与传递比"
        else -> "Auto-locks max racket & smash factor"
    }

    fun scoreCardTitle(l: AppLanguage) = if (l == AppLanguage.ZH) "🎯 动作合理性评分" else "🎯 SWING RATIONALITY"
    fun scoreUnit(l: AppLanguage) = if (l == AppLanguage.ZH) "/ 100分" else "/ 100"
    fun scoreSubtitleEmpty(l: AppLanguage) = if (l == AppLanguage.ZH) "满分 100 分五维评估" else "5-Dim 100-Pt Evaluation"

    fun curShotCardTitle(l: AppLanguage) = if (l == AppLanguage.ZH) "⚡ 本拍球速与鞭打" else "⚡ SHOT SHUTTLE & WHIP"

    fun curveTitle(l: AppLanguage, id: Int, shuttleKmh: Float, racketKmh: Float) = if (l == AppLanguage.ZH) {
        "📈 第 #$id 拍速度曲线（绿:球速 $shuttleKmh / 金:拍速 $racketKmh / 蓝:手腕 km/h）"
    } else {
        "📈 Shot #$id Speeds (Lime: Shuttle $shuttleKmh / Gold: Racket $racketKmh km/h)"
    }

    fun rubricHeader(l: AppLanguage) = if (l == AppLanguage.ZH) {
        "🧬 100分制五维动作合理性打分说明"
    } else {
        "🧬 100-Point 5-Dimension Biomechanics Breakdown"
    }

    fun perfectFormMsg(l: AppLanguage) = if (l == AppLanguage.ZH) {
        "✅ 发力链与甜区球速传递极佳！侧身蓄力、高点伸展与随挥卸力均达专业示范标准。"
    } else {
        "✅ Textbook kinetic chain & sweet-spot shuttle speed transfer!"
    }

    fun keyAdvicePrefix(l: AppLanguage) = if (l == AppLanguage.ZH) "💡 重点提速与纠偏建议：\n• " else "💡 Coach Key Fixes:\n• "

    fun historyHeader(l: AppLanguage, count: Int) = if (l == AppLanguage.ZH) {
        "🗂️ 球速与挥拍记录（共 $count 拍，点击回看）"
    } else {
        "🗂️ Shuttle & Swing Log ($count shots · tap to inspect)"
    }

    fun clearBtn(l: AppLanguage) = if (l == AppLanguage.ZH) "清空" else "Clear"
    fun pointsSuffix(l: AppLanguage, s: Int, m: Int) = if (l == AppLanguage.ZH) "$s / $m 分" else "$s / $m pts"

    // Poster preview & Social Share
    fun posterDialogTitle(l: AppLanguage) = if (l == AppLanguage.ZH) {
        "V3 训练战报海报预览（已附 AeroCourt 水印）"
    } else {
        "V3 Training Card (Watermarked by AeroCourt)"
    }
    fun shareNowBtn(l: AppLanguage) = if (l == AppLanguage.ZH) "📲 立即转发至社交媒体" else "📲 Share to Social Media"
    fun closeBtn(l: AppLanguage) = if (l == AppLanguage.ZH) "关闭" else "Close"
    fun shareChooserTitle(l: AppLanguage) = if (l == AppLanguage.ZH) {
        "转发羽毛球球速与挥拍战报至社交媒体"
    } else {
        "Share AeroCourt V3 Shuttle & Swing Result"
    }
    fun noSwingToShareHint(l: AppLanguage) = if (l == AppLanguage.ZH) {
        "请先挥拍击球或点击上方「专业重杀测球速」生成数据后再晒图转发"
    } else {
        "Complete a shot or run 'Pro Smash' demo first to generate your shareable card"
    }

    // Update Dialog
    fun updateAvailableTitle(l: AppLanguage, ver: String) = if (l == AppLanguage.ZH) {
        "🚀 发现新版本 v$ver"
    } else {
        "🚀 Update Available: v$ver"
    }
    fun updateCurrentLatest(l: AppLanguage, ver: String) = if (l == AppLanguage.ZH) {
        "✅ 当前已是最新版本 v$ver"
    } else {
        "✅ You are on the latest version v$ver"
    }
    fun updateCheckFailed(l: AppLanguage) = if (l == AppLanguage.ZH) {
        "⚠️ 暂时无法连接更新服务器，请检查网络后重试"
    } else {
        "⚠️ Unable to reach GitHub release server right now"
    }
    fun updateDownloadBtn(l: AppLanguage) = if (l == AppLanguage.ZH) "⬇️ 立即下载更新 APK" else "⬇️ Download & Update APK"
    fun updateDownloadingHint(l: AppLanguage, ver: String) = if (l == AppLanguage.ZH) {
        "⬇️ 正在后台下载 AeroCourt v$ver，完成后请在系统通知栏点击安装"
    } else {
        "⬇️ Downloading AeroCourt v$ver — tap the system notification when complete to install"
    }
}
