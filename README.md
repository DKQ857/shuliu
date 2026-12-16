# 枢流 · Shuliu

一个轻量的 Android AI 对话客户端：**不是 Agent**，只做「调用 API 聊天」这件事，但供应商、Base URL、API Key 和模型全部由你自己配置。

除流式文本对话外，还支持图片/文本附件、语音输入、文生视频，以及本地优先的「星云记忆库」。

## 界面预览

| 首页 | 会话抽屉 | 供应商管理 |
| --- | --- | --- |
| ![首页](docs/screenshot-home.png) | ![会话抽屉](docs/screenshot-drawer.png) | ![供应商管理](docs/screenshot-providers.png) |

| 设置 | 星云记忆 | 3D 星图 |
| --- | --- | --- |
| ![设置](docs/screenshot-settings.png) | ![星云记忆](docs/screenshot-memory.png) | ![3D 星图](docs/screenshot-star-map.png) |

## 功能

- **流式对话**：SSE 逐字输出，推理内容（reasoning）单独展示，支持停止与重新生成
- **Markdown 渲染**：标题、列表、表格、引用与代码块
- **自定义供应商**：任意 OpenAI 兼容接口、Anthropic 原生接口
- **多模型管理**：每个供应商可维护多个模型，聊天页顶部随时切换
- **文生视频**：火山方舟 Seedance、通义万相，异步任务轮询、进度展示、内嵌播放器
- **附件与语音**：图片（自动压缩，走多模态格式）、视频（支持 `video_url` 的模型直传原视频，其余自动抽 6 张关键帧）、音频（走 `input_audio`，需模型支持）、常见文本/代码/PDF/Word 文件；系统语音识别输入
- **省 token**：模型滚动摘要（每约 6 轮压缩一次旧历史）、旧图片只注入一次生成的文字描述、按话题相关度决定是否注入
- **星云记忆**：会话抽屉直达，本地长期记忆，自动提炼 / 手动管理 / 3D 星图可视化，按重要度与时间衰减召回
- **应用内更新**：启动时每天检查一次版本，发现新版本可直接下载并调起系统安装器
- **本地存储**：会话与消息保存在本机 Room 数据库，会话抽屉管理
- **外观**：深/浅色主题、青绿粒子流动态背景、循环动态 Logo

## 支持的接口

| 协议 | 默认 Base URL | 说明 |
| --- | --- | --- |
| OpenAI 兼容 | 由供应商决定 | `/chat/completions` 流式 |
| Anthropic | `https://api.anthropic.com/v1` | `/messages` 流式 |
| 火山方舟 · 视频 | `https://ark.cn-beijing.volces.com/api/v3` | `contents/generations/tasks` |
| 通义万相 · 视频 | `https://dashscope.aliyuncs.com/api/v1` | `services/aigc/video-generation/video-synthesis` |
| 视频理解 | 由供应商决定 | 支持时用 `video_url` 直传，否则抽帧 |

内置 OpenAI、DeepSeek、Kimi、通义千问、智谱 GLM、硅基流动、OpenRouter、Anthropic 以及两种视频服务的快速填充预设，也可以完全手动填写。

> 视频模型需要你的账号已开通对应模型，模型名请填写服务端实际可用的 ID。生成结果的视频链接由服务方提供，通常 24 小时后失效。

## 构建

环境要求：

- JDK 17+（推荐 21）
- Android SDK 36
- Gradle 8.13（仓库自带 wrapper）

```bash
# Linux / macOS
./gradlew assembleRelease

# Windows
gradlew.bat assembleRelease
```

产物位于 `app/build/outputs/apk/release/app-release.apk`。

当前默认使用 debug 签名，正式分发前请在 `app/build.gradle.kts` 中配置自己的签名。

## 项目结构

```
app/src/main/java/com/apichat/app/
├── api/          # 聊天与视频接口、SSE 解析
├── data/         # Room 实体、DAO、仓库、设置存储
├── ui/           # Compose 界面、主题、背景与动态 Logo
└── MainActivity.kt
```

## 隐私

- 所有 API Key 仅保存在本机数据库，不会上传到任何第三方服务器
- 应用没有自建后端，请求直接发往你配置的接口地址
- 对话记录与星云记忆只保存在本机，可随时在设置中关闭记忆功能

## License

本项目采用 [MIT License](LICENSE)。
