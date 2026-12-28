# 羽动智析 AeroCourt AI v2.1.0 — 原生 Android 客户端 (ZH / EN Bilingual)

基于 **Kotlin 2.0 + Jetpack Compose + CameraX + Google MediaPipe Pose Landmarker (3D GPU 加速) + 双语 TTS** 构建的羽毛球挥拍合理性（100分制）与极速测量原生 Android 应用。

## ✨ v2.1.0 更新亮点 / What's New in v2.1.0

1. **中英双语全面支持 (Full English & Chinese Support)**：完整支持中英文界面、五维 100 分制生物力学评估明细、纠偏建议、双语 CSV 导出及中/美式英语实时 TTS 语音教练播报。
2. **跟随操作系统自动切换 + 手动自由切换 (OS Language Auto-Detection + Manual Switch)**：
   - 操作系统语言为中文（`zh*`）时自动默认**中文**，其他所有系统语言自动默认 **English**。
   - 顶部状态栏提供 `中文 | EN` 一键手动切换（可随时切回 `Auto` 跟随系统），切换语言后当前已测历史挥拍数据也会实时无损翻译。
3. **社交媒体高清战报图片转发（带 AeroCourt 专属水印）**：
   - 内置 `1080×1480` 竖版高清海报渲染引擎，自动绘制最快挥速、100分制评级、五维雷达图、双速度波形、教练建议，并附带**防裁切斜向暗纹 + 底部 AeroCourt 官方品牌水印栏**。
   - 支持应用内预览并一键调起系统分享面板，直接以图片形式转发至微信、朋友圈、小红书、Instagram、WhatsApp、X 等社交媒体。
4. **全屏幕尺寸与横竖屏自适应 (Adaptive Responsive Layout)**：
   - 基于 `BoxWithConstraints` 自动适配紧凑小屏手机、标准大屏手机、折叠屏展开态、平板电脑及横屏三脚架模式（宽屏/横屏自动切换为左右双栏驾驶舱布局）。
   - 骨骼与虚拟球拍图层按相机传感器真实比例（`FIT_CENTER`）精准对齐，任何屏幕比例下均不拉伸变形。
5. **应用内自动更新检测 (`v2.1.0`)**：启动时自动静默检查 GitHub Releases 最新版本，支持一键后台下载升级包。
