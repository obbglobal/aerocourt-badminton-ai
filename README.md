# 羽动智析 AeroCourt AI — 原生 Android App 工程

本项目是基于 **Kotlin 2.0 + Jetpack Compose + CameraX (60fps 高帧率模式) + Google MediaPipe Pose Landmarker (3D GPU 加速) + Android 原生中文 TTS** 构建的羽毛球挥拍动作合理性（100分制）与极速测量原生 Android 客户端。

---

## 核心特性

1. **CameraX 60fps 硬件级高帧率采集**：默认调用手机后置高帧率主摄（支持一键切换前/后置镜头），通过 `Camera2Interop` 请求 `[30, 60] FPS` 高速曝光以抑制球拍运动模糊。
2. **V2 抗抖动精准运动学引擎**：
   - 严格使用硬件图像传感器真实时间戳计算帧间 `dt`，彻底根除帧率错位引起的 `300+ km/h` 虚高毛刺。
   - 内置 **前置跳变门控 + 1€ (One-Euro) 自适应低通滤波器**，静止噪点低于 `1.5 km/h`，高速挥拍零延迟跟手。
   - **首帧即时多段人体比例尺锁定** + **1.5 秒走位防误触倒计时** + **智能左右手自动识别** + **非挥拍日常动作过滤**。
3. **100 分制五维动作合理性评分与打分说明**：
   - 架拍与引拍蓄力（20分）、蹬转与鞭打发力链（20分）、最高击球点与伸展度（25分）、内旋闪动加速爆发（20分）、随挥卸力与重心稳定（15分），实时绘制五维雷达图与双速度曲线。
4. **最快挥拍速度自动锁定与离线中文语音播报**：
   - 自动记录并高亮本组最快拍头挥速（`km/h` 及理论击球初速换算），调用 Android 原生 `TextToSpeech` 实时播报挥速与动作纠偏提示，支持一键导出分享 CSV 报告。

---

## 生成可安装 `.apk` 的两种方式

### 方式一：使用 Android Studio 本地一键运行 / 打包 APK（推荐）
1. 打开 **Android Studio Ladybug (2024.2.1) 或更新版本**，选择 **Open** 打开解压后的 `AeroCourt_Badminton_Android_App` 目录。
2. 首次 Gradle Sync 与构建时，`app/build.gradle.kts` 中的 `downloadPoseModel` 任务会**自动下载** Google MediaPipe 官方 `pose_landmarker_full.task` 模型至 `app/src/main/assets/`（无需手动拷贝模型文件）。
3. 连接 Android 手机运行，或点击菜单 **Build → Build Bundle(s) / APK(s) → Build APK(s)**，生成的安装包位于：
   `app/build/outputs/apk/debug/app-debug.apk`

### 方式二：免安装 Android Studio，用 GitHub Actions 云端自动编译 APK
1. 在 GitHub 新建一个仓库（私有或公开均可），将本目录全部文件上传/推送至仓库。
2. 项目已内置 `.github/workflows/build-apk.yml`，推送后会自动在云端配置 JDK 17、Android SDK、拉取模型并编译打包。
3. 约 2～3 分钟后，进入 GitHub 仓库的 **Actions** 页面，点击最新完成的构建任务即可直接下载 **`AeroCourt-Badminton-AI-debug-apk`** 安装到手机。
