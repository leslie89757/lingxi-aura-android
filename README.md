# 灵犀 Aura (Lingxi Aura) — 端侧双核私人外脑

[![License: MIT](https://img.shields.io/badge/License-MIT-10B981.svg)](./LICENSE)
[![Platform: Android 9+](https://img.shields.io/badge/Platform-Android%209%2B%20(arm64--v8a)-3B82F6.svg)](./AndroidManifest.xml)
[![On-Device LLM: MiniCPM5-1B + MiniCPM-V-4](https://img.shields.io/badge/On--Device%20LLM-MiniCPM5--1B%20%2B%20MiniCPM--V--4-6366F1.svg)](https://github.com/OpenBMB/MiniCPM)
[![Privacy: 100% Local Loopback](https://img.shields.io/badge/Privacy-127.0.0.1%20Zero%20Exfiltration-F59E0B.svg)](#六隐私与安全声明)

> **Open-Source On-Device Personal Agent for Android** · 100% 本地回环推理 · 零公有云上传 · 微信全文件归档 & 私有 NAS 联动 · 首页全链路信息溯源精准直达

**灵犀 Aura v3.2** 是一款开源的旗舰级 Android **端侧双核私人外脑**。应用在手机本地内置原生 `llama-server` 推理引擎，仅监听 `127.0.0.1` 本地回环端口，在**物理级零公网外发**的前提下，实现短信/通知/剪贴板结构化提纯、微信全类型文件离线阅读归档、私有 NAS（`WebDAV over HTTPS`，内置私有根证书信任与绿联共享目录自动发现）双向流式同步、硬件级生物识别证照保险箱，以及每一条焦点信息的一键溯源精准回跳。

---

## 界面预览（Obsidian Titanium Glass & 7 级信息溯源直达）

| 首页 Bento 总览 & 分色来源胶囊 | 对话溯源：直达原始聊天气泡聚光灯 | 文档溯源：定位卡片 & 高亮合同条款 | 短信溯源：原文取件码高亮 & 直达短信 |
| :---: | :---: | :---: | :---: |
| ![首页 Bento 总览](docs/screenshots/home_bento.png) | ![对话原处定位](docs/screenshots/deeplink_chat.png) | ![微信文档摘录高亮](docs/screenshots/deeplink_file.png) | ![短信取件码高亮溯源](docs/screenshots/deeplink_sms.png) |

---

## 一、核心双核推理架构

灵犀 Aura 采用**「1B 极速随身内核 + 4B 离线视觉内核」**双模热切换架构，配合脉冲唤醒省电引擎（Pulse-Wake）：

| 推理内核 | 模型权重规格 | 端侧实测吞吐 | 核心职责与能力 |
| :--- | :--- | :--- | :--- |
| **极速文本 / Agent 核** | `MiniCPM5-1B` (`Q8_0`) | **~44.5 tok/s** | 严格 JSON Schema 结构化信息提纯（快递/账单/停车位/待办）、Office 正文分类摘要、6 大原生系统 Tool Calling（闹钟/倒计时/记账/记忆/待办/硬件状态） |
| **离线多模态视觉核** | `MiniCPM-V-4` (`Q4_K_M` + `mmproj-f16`) | **~18.0 tok/s** | 发票/小票金额提取、纸质合同关键条款识别、药盒用法禁忌解读、证件离线 OCR，全程 0 字节外传 |

- **本地回环零外发**：原生子进程拉起 `libllama_server.so` 绑定 `127.0.0.1:18081`（端口冲突自动动态分配），所有推理流量不出本机沙箱，内置可查阅的**端侧隐私审计账本**。
- **90 秒脉冲唤醒省电引擎（Pulse-Wake）**：App 退至后台且无后台归档任务满 **90 秒**，自动安全终止推理进程并释放约 **1.5 GB** 模型内存，后台待机耗电 **0%**；亮屏回到前台秒级热唤醒。

---

## 二、v3.2 旗舰功能矩阵

### 1. Obsidian Titanium Glass v3.1 视觉系统
- **黑曜石钛金毛玻璃美学**：针对 360px–430px 旗舰移动端视口精调的多层半透明毛玻璃表面、高光微边框与 `tabular-nums` 等宽数字排版。
- **零 Emoji 纯矢量图标库**：内置 `aura-icons.js` **42 枚** 24×24 光学网格定制 SVG 矢量图标（1.85px 统一描边）。
- **首页 Bento 智能总览**：顶部三联 Bento 卡片实时汇总「待取包裹」「本月预算进度」「微信·NAS 已归档文档」，一键丝滑聚焦对应工作区。

### 2. 首页全链路信息溯源 & 7 级精准直达（7-Tier Deep-Link Provenance）
首页「今日焦点」中的每一条包裹、停车计时、归档文档、消费账单、系统闹钟与待办，均持久化绑定结构化 `sourceObj` 彩色溯源芯片，点击即可触发 **7 级原生/页内精准直达**：
1. **灵犀对话气泡原处聚光灯定位**：由对话 Agent 创建的账单、闹钟、车位或记忆，点击来源自动切回「灵犀万能舱」平滑滚动至当时那条用户消息气泡，并触发双色呼吸聚光灯高亮（`deeplink-spotlight`）。
2. **微信归档文档原文摘录高亮 & 原件直开**：针对 `.docx` / `.xlsx` / `.pptx` / `.pdf` / `.txt` 归档文件，点击溯源芯片直接定位文件舱卡片并弹出「文档原文精准定位预览」，高亮命中合同金额/核心条款，支持一键调用 WPS/系统应用打开原文件或转发回微信。
3. **存活通知 `PendingIntent` 会话级秒跳**：`InboxNotificationService` 在内存缓存最近 64 条通知的原生 `PendingIntent`（兼容 Android 13/14+ `ActivityOptions` 后台启动许可），点击直接跳回原微信聊天窗口或银行账单详情页。
4. **小米原生系统时钟 / 倒计时直达**：通过 `AlarmClock.ACTION_SHOW_ALARMS` / `ACTION_SHOW_TIMERS` 与 `com.android.deskclock` 原生唤起小米时钟对应页面。
5. **系统日历日程时间戳直达**：通过 `content://com.android.calendar/time/<eventMs>` 精准打开对应日程时刻。
6. **系统短信收件箱定位**：离线回看驿站取件码/银行扣款完整短信快照（`<mark>` 自动高亮取件码与金额），并一键拉起系统默认短信收件箱。
7. **来源第三方应用包名 / DeepLink 兜底唤起**：当历史通知已被系统清理时，自动展示离线原文高亮溯源卡，并提供微信（`weixin://`）、支付宝（`alipays://`）、招商银行、菜鸟等原应用一键唤起与关键信息复制。

### 3. 微信 `*/*` 全文件接管 & 私有 NAS（WebDAV）双向流式归档
- **微信「用其他应用打开」无缝接管**：注册系统级 `ACTION_VIEW` / `ACTION_SEND` / `ACTION_SEND_MULTIPLE` 全 MIME（`*/*`）过滤器。在微信点开任意合同、表格、PDF、压缩包 → 右上角 `···` → **用其他应用打开** → **存入灵犀 Aura & NAS** 即可零拷贝流式入库。
- **离线 Office 正文解析 + 1B 自动分类摘要**：Java 原生流式解包提取 `.docx`（`word/document.xml`）、`.xlsx`（`xl/sharedStrings.xml`）、`.pptx`（`ppt/slides/slide*.xml`）正文前 1200 字，交由端侧 `MiniCPM5-1B` 自动输出六大分类、一句话核心摘要（保留甲乙方/金额/日期）与检索标签。
- **私有 NAS WebDAV 自动建目录归档 & 绿联 DH4300 Plus 深度适配（v3.2）**：
  - **内置私有 CA 根证书双层信任**：同时通过 `res/xml/network_security_config.xml`（信任 `system` + `user` + `@raw/leslie_home_ca`）与原生复合 `SSLSocketFactory`（合并系统 `X509TrustManager` 与 `assets/leslie-home-ca.crt`），在 `PROPFIND`、`MKCOL`、`PUT` 上传与 `GET` 流式拉回全链路原生支持自建私有 CA 签发的 frp 公网 HTTPS WebDAV 入口。
  - **绿联虚拟只读根目录识别 & 可写共享目录一键点选**：`PROPFIND Depth: 1` 自动探测并解析顶层共享目录（如 `home`、`传输`、`硬盘10T`、`硬盘8T`、`docker`、`迅雷下载`），提供一键点选芯片并支持多级归档路径（如 `home/Aura归档`）逐段编码递进 `MKCOL`（`/<共享目录>/Aura归档/<AI分类>/<YYYY-MM>/原文件名`）。
  - **一键释放手机空间 & 按需流式回拉**：上传后支持释放手机本地空间；后续查看或转发回微信时，由 `AuraFileProvider` 自动从 NAS 流式拉回。

### 4. 硬件级生物识别证照保险箱 & 30 秒自毁剪贴板
- 调用 Android 原生硬件级 `BiometricPrompt`（指纹 / 面容识别，自动降级锁屏凭据验证）保护身份证、企业专票税号、银行卡与密钥。
- 点击「安全复制」后自动启动 **30 秒系统剪贴板定时销毁**（`ClipboardManager.clearPrimaryClip()`），彻底阻断后台应用偷读剪贴板。

### 5. 小米桌面 4×2 实时毛玻璃看板小组件
- 内置原生 `AuraWidgetProvider` 4×2 桌面小组件，无需打开 App 即可在手机桌面一眼查看待取快递取件码、当前地下车库停车位、本月累计账单与 NAS 归档进度。

### 6. 3090 私有算力协同「脱敏透视镜」
- 可选开启私有大模型网关协同：发往远端前在手机端**本地正则+实体替换**，将身份证号、手机号、银行卡号、邮箱实时替换为 `[IDCARD_1]`、`[PHONE_1]` 等占位符（UI 实时透视展示脱敏后外发载荷），推理结果返回手机本地后自动无损还原真实数值。

---

## 三、目录结构

```text
MiniCPM-Android/
├── AndroidManifest.xml                  # 应用清单：微信 */* 接管、通知监听服务、FileProvider、4x2 桌面小组件
├── build.sh                             # Zero-Gradle 5 秒纯 Android SDK 极速构建脚本
├── assets/
│   ├── index.html                       # 四大工作台前端、双核调度、Tool Calling 与 7 级信息溯源引擎
│   ├── aura-design.css                  # Obsidian Titanium Glass v3.1 旗舰视觉样式表
│   ├── aura-icons.js                    # 42 枚 24x24 纯矢量定制 SVG 图标库
│   └── leslie-home-ca.crt               # 内置私有 WebDAV TLS 根证书 (供原生复合 SSLSocketFactory 加载)
├── res/
│   ├── drawable/widget_bg.xml           # 桌面小组件深色毛玻璃圆角背景
│   ├── layout/widget_aura.xml           # 小米桌面 4x2 实时看板布局
│   ├── mipmap-xxxhdpi/ic_launcher.png   # 应用启动图标（build.sh 可自动生成）
│   ├── raw/leslie_home_ca.crt           # 内置私有根证书资源 (供 Android Network Security Config 引用)
│   └── xml/
│       ├── aura_widget_info.xml         # AppWidget 元数据配置
│       └── network_security_config.xml  # Android 网络安全信任锚配置 (system + user + @raw/leslie_home_ca)
└── src/com/guzq/minicpm/
    ├── MainActivity.java                # llama-server 生命周期、90s 脉冲休眠、Office 解析、WebDAV 与 7 级原生跳转桥
    ├── InboxNotificationService.java    # 离线通知静默捕获队列 + 存活通知 PendingIntent 缓存直达
    ├── AuraFileProvider.java            # 零第三方依赖原生 ContentProvider（支持打开原件与转发微信）
    └── AuraWidgetProvider.java          # 4x2 桌面实时小组件渲染器
```

---

## 四、Zero-Gradle 5 秒极速构建指南

本项目摒弃臃肿缓慢的 Gradle 构建链，采用**零第三方 Java 依赖 + 纯 Android SDK 原生工具链（`aapt2` + `javac` + `d8` + `zipalign` + `apksigner`）**，全量编译打包仅需 **~5 秒**。

### 1. 环境准备
- **JDK 17+**（通过 `JAVA_HOME` 或 `JDK_HOME` 指定）
- **Android SDK**（需安装 `platforms/android-35` 与 `build-tools/35.0.0`，通过 `ANDROID_HOME` 指定，macOS 默认读取 `~/Library/Android/sdk`）
- **llama.cpp Android arm64 编译产物目录**（包含 `bin/llama-server` 及 `lib/libllama*.so`、`libggml*.so`、`libmtmd.so`）

### 2. 一键编译打包 APK

```bash
export JAVA_HOME="/path/to/jdk-17"
export ANDROID_HOME="$HOME/Library/Android/sdk"
export LLAMA_DIR="/path/to/llama-android-arm64"

chmod +x build.sh
./build.sh
```

构建成功后将在项目根目录输出已对齐并签名的安装包：
- `MiniCPM-Offline-v1.0.apk`（亦可直接从本仓库 **GitHub Releases** 下载预编译好的 `Lingxi-Aura-v3.2.0-arm64.apk`）

---

## 五、端侧 GGUF 模型部署说明

为保持代码仓库轻量纯净，GGUF 模型权重不随 Git 仓库提交。安装 APK 后可通过以下任一方式部署模型：

### 方式 A：App 内置图形化选择器导入（推荐免电脑操作）
首次启动若未检测到模型，点击启动页上的 **「选择本地 .gguf 模型文件」** 按钮，在系统文件选择器中选中下载好的 `MiniCPM5-1B-Q8_0.gguf`，应用会自动将其导入私有沙箱并立即唤醒引擎。

### 方式 B：通过 `adb` 推送至应用沙箱目录（双核完整版）
支持放置在内部私有目录 `/data/user/0/com.guzq.minicpm/files/` 或外部应用专属目录 `/sdcard/Android/data/com.guzq.minicpm/files/`（无需 root 权限即可通过 `adb push` 写入外部专属目录）：

```bash
# 1. 安装 APK
adb install -r MiniCPM-Offline-v1.0.apk

# 2. 推送 1B 极速文本/Agent 内核（必需，约 1.1 GB）
adb push MiniCPM5-1B-Q8_0.gguf /sdcard/Android/data/com.guzq.minicpm/files/MiniCPM5-1B-Q8_0.gguf

# 3. （可选）推送 4B 离线多模态视觉内核 + 视觉投影器，解锁右上角「4B 视觉」模式
adb push MiniCPM-V-4-Q4_K_M.gguf /sdcard/Android/data/com.guzq.minicpm/files/MiniCPM-V-4-Q4_K_M.gguf
adb push mmproj-MiniCPM-V-4-f16.gguf /sdcard/Android/data/com.guzq.minicpm/files/mmproj-MiniCPM-V-4-f16.gguf
```

> 若开启了 `android:debuggable="true"` 调试构建，也可通过 `run-as com.guzq.minicpm` 直接管理 `/data/user/0/com.guzq.minicpm/files/` 下的模型与 `personal_db/state.json` 数据。

---

## 六、隐私与安全声明

- **端侧零外发**：默认模式下所有语音/文本/图片/文档均由本机 `127.0.0.1` 的 `llama-server` 离线处理，绝不向任何公有云服务器发送一字节数据。
- **凭证零硬编码**：私有 NAS WebDAV 账号密码与可选私有算力网关 Bearer Key 均由用户在本地界面自行配置并仅存储于本机应用私有沙箱中，源码与 Git 历史零硬编码凭证。

---

## 七、开源贡献与许可协议 (Contributing & License)

欢迎提交 Issue 与 Pull Request 共同打磨端侧 Personal Agent 生态（例如适配更多国产 NAS 协议、拓展端侧 MCP 工具链或接入更多轻量化端侧多模态模型）。

本项目基于 **[MIT License](./LICENSE)** 开源发布。
