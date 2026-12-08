# KotoNote（ことノート）

一款采用和纸（Washi）与墨韵（Sumi）美学设计的日语生词本与间隔重复（SRS）学习 Android 应用，基于 Kotlin、Jetpack Compose、Room 与 DeepSeek AI 构建。

## 核心功能

- **AI 智能查词与防重录入**
  - 接入 DeepSeek（及自定义 OpenAI 兼容接口/模型），输入汉字或假名自动解析标准写法、纯平假名读音、东京音调核、词性、中文释义、分类标签、例句与常用搭配。
  - 自动按假名归一化查重，发现已有词条时支持**查看已有**或**覆盖更新**（保留收藏状态与复习记录）。
  - 支持随时绕过查词，**手动录入**完整词条并实时预览音调折线。
- **日语高低音调核可视化**
  - 基于拍（Mora）拆分绘制流畅高低音调折线图，显示带圈音调核编号（⓪ ① ②…）与音调型标识（平板型 / 頭高型 / 中高型 / 尾高型）。
- **多引擎日语发音**
  - 优先支持在线高精度词典音频并本地磁盘缓存（LRU 20 MB 上限），同时兼容系统原生 `TextToSpeech` 自动回退，支持 `0.6x–1.4x` 语速调节。
  - 列表卡片、词条详情、例句行与闪卡复习均支持一键朗读。
- **高效检索、整理与复习**
  - 支持平假名/片假名统一搜索、多维排序（最新 / 最早 / 五十音顺序 / 待巩固优先）、`★ 收藏` 与 `未掌握` 筛选、带统计数字的分类标签，以及删除后 SnackBar **撤销恢复**。
  - 内置**闪卡 SRS 复习模式**（支持待复习 / 收藏 / 全部范围切换、正卡隐藏假名自测、三档复习间隔调度与复习统计）。
- **数据安全与迁移**
  - Room 数据库 `v1 → v2` 无损自动迁移，保留既有词条并扩展收藏与 SRS 进度。
  - 支持 v1 / v2 JSON 全量导入导出备份恢复；支持和纸浅色 / 墨韵深色 / 跟随系统三模式主题切换。

## 技术栈

- **UI**: Kotlin 2.0, Jetpack Compose (Material 3), Navigation Compose
- **Persistence**: Room (`exportSchema = true`, `MIGRATION_1_2`), Preferences DataStore
- **Network**: Retrofit 2 + OkHttp + Kotlinx Serialization
- **Audio**: Android `TextToSpeech` + `MediaPlayer`（磁盘缓存回退）
- **Min / Target SDK**: Android 8.0 (API 26) / Android 15 (API 35)

## 本地构建与测试

在项目根目录创建 `local.properties` 指定本地 Android SDK 路径后运行：

```bash
# 运行单元测试
./gradlew testDebugUnitTest

# 构建 Debug APK
./gradlew assembleDebug
```
