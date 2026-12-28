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
        "需要相机权限以实时捕捉羽毛球挥拍骨骼与拍头极速"
    } else {
        "Camera permission is required for live 3D pose & swing speed analysis"
    }

    fun grantCameraBtn(l: AppLanguage) = if (l == AppLanguage.ZH) "授权开启手机摄像头" else "Grant Camera Access"
    fun liveTipSpeed(l: AppLanguage) = if (l == AppLanguage.ZH) "瞬时拍头挥速" else "LIVE RACKET SPEED"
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
    fun simLabel(l: AppLanguage) = if (l == AppLanguage.ZH) "免镜头体验:" else "Demo Sim:"
    fun simPro(l: AppLanguage) = if (l == AppLanguage.ZH) "🏆 专业杀球" else "🏆 Pro Smash"
    fun simClub(l: AppLanguage) = if (l == AppLanguage.ZH) "⚡ 进阶挥拍" else "⚡ Club Clear"
    fun simAmateur(l: AppLanguage) = if (l == AppLanguage.ZH) "⚠️ 业余错误" else "⚠️ Amateur"

    fun sharePosterBtn(l: AppLanguage) = if (l == AppLanguage.ZH) "🖼️ 晒图转发社交媒体" else "🖼️ Share Result Image"
    fun exportCsvBtn(l: AppLanguage) = if (l == AppLanguage.ZH) "📤 导出CSV" else "📤 Export CSV"

    fun maxSpeedCardTitle(l: AppLanguage) = if (l == AppLanguage.ZH) "🏆 最快拍头挥速 (MAX)" else "🏆 MAX RACKET SPEED"
    fun estShuttle(l: AppLanguage, kmh: Int?) = when {
        kmh != null && l == AppLanguage.ZH -> "理论球速 ~$kmh km/h"
        kmh != null -> "Est. Shuttle ~$kmh km/h"
        l == AppLanguage.ZH -> "挥拍后自动锁定极速"
        else -> "Auto-locks fastest swing"
    }

    fun scoreCardTitle(l: AppLanguage) = if (l == AppLanguage.ZH) "🎯 动作合理性评分" else "🎯 SWING RATIONALITY"
    fun scoreUnit(l: AppLanguage) = if (l == AppLanguage.ZH) "/ 100分" else "/ 100"
    fun scoreSubtitleEmpty(l: AppLanguage) = if (l == AppLanguage.ZH) "满分 100 分五维评估" else "5-Dim 100-Pt Evaluation"

    fun curveTitle(l: AppLanguage, id: Int, racketKmh: Float, wristKmh: Float) = if (l == AppLanguage.ZH) {
        "📈 第 #$id 拍速度时序曲线（金:拍头 $racketKmh / 蓝:手腕 $wristKmh km/h）"
    } else {
        "📈 Swing #$id Velocity Curve (Gold: Head $racketKmh / Cyan: Wrist $wristKmh km/h)"
    }

    fun rubricHeader(l: AppLanguage) = if (l == AppLanguage.ZH) {
        "🧬 100分制五维动作合理性打分说明"
    } else {
        "🧬 100-Point 5-Dimension Biomechanics Breakdown"
    }

    fun perfectFormMsg(l: AppLanguage) = if (l == AppLanguage.ZH) {
        "✅ 动作非常标准！侧身蓄力、高点全伸展与随挥卸力均达专业示范标准。"
    } else {
        "✅ Pro-level biomechanics! Hip-shoulder turn, high contact extension & follow-through are spot on."
    }

    fun keyAdvicePrefix(l: AppLanguage) = if (l == AppLanguage.ZH) "💡 重点改进建议：\n• " else "💡 Coach Key Fixes:\n• "

    fun historyHeader(l: AppLanguage, count: Int) = if (l == AppLanguage.ZH) {
        "🗂️ 本组挥拍记录（共 $count 拍，点击回看）"
    } else {
        "🗂️ Session Swings ($count total · tap to inspect)"
    }

    fun clearBtn(l: AppLanguage) = if (l == AppLanguage.ZH) "清空" else "Clear"
    fun pointsSuffix(l: AppLanguage, s: Int, m: Int) = if (l == AppLanguage.ZH) "$s / $m 分" else "$s / $m pts"

    // Poster preview & Social Share
    fun posterDialogTitle(l: AppLanguage) = if (l == AppLanguage.ZH) {
        "训练战报海报预览（已附 AeroCourt 水印）"
    } else {
        "Training Result Card (Watermarked by AeroCourt)"
    }
    fun shareNowBtn(l: AppLanguage) = if (l == AppLanguage.ZH) "📲 立即转发至社交媒体" else "📲 Share to Social Media"
    fun closeBtn(l: AppLanguage) = if (l == AppLanguage.ZH) "关闭" else "Close"
    fun shareChooserTitle(l: AppLanguage) = if (l == AppLanguage.ZH) {
        "转发羽毛球训练战报至社交媒体"
    } else {
        "Share AeroCourt Training Result"
    }
    fun noSwingToShareHint(l: AppLanguage) = if (l == AppLanguage.ZH) {
        "请先挥拍一次或点击上方「专业杀球」生成数据后再晒图转发"
    } else {
        "Complete a swing or run 'Pro Smash' demo first to generate your shareable card"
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
