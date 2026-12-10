# 随手账 · LedgerLeaf

<p align="center">
  <img src="design/app-icon/png/icon_squircle_1024.png" width="112" alt="随手账 App Icon" />
</p>

一款纯本地、零联网、注重质感与克制交互的 **Android Material 3** 个人记账应用。  
界面采用 **Material 3 + 连续曲线体素卡片（哑光描边与立体按压质感）** 风格，搭配**半透明高斯模糊菜单栏与底部悬浮导航胶囊**，支持支付通知自动预填、微信/支付宝历史账单导入与智能查重回填、退款冲减支出、长期支出按月分摊与收入灵活排除统计。

> **开源协议**：本项目采用 [GNU General Public License v3.0 (GPL-3.0)](LICENSE) 开源。

---

## 核心特性

- **Material 3 连续曲线体素界面 & 半透明菜单栏**
  - 哑光连续曲线圆角（Squircle）卡片，带描边、底部立体阴影与按压下沉反馈。
  - 底部悬浮半透明导航胶囊与全屏半透明菜单栏（Android 12+ 支持底层实时高斯模糊）。
  - 内置 5 套 Material 3 色彩主题（海岸蓝等）与跟随系统 / 浅色 / 深色模式。
- **支付通知自动预填（本地解析，确认后入账）**
  - 基于 Android `NotificationListenerService` 本地解析微信支付与支付宝系统通知（支持支出、收款与**退款到账**通知）。
  - 精准提取商户名、交易单号与消费分类，先进入待确认单，经用户确认后再入账。
- **微信 / 支付宝历史账单导入 & 智能查重回填**
  - 支持导入微信 / 支付宝导出的 `CSV`、`XLSX`、`ZIP` 账单（自动识别 `UTF-8` / `GB18030` / `GBK` 编码与 Excel 序列日期）。
  - **严格按原始月份归档**：历史月份账单绝不会扣减当月预算。
  - **跨来源查重与自动补全**：自动与通知入账、待确认通知及手动记账（±10 分钟内同金额同方向，以账单官方商户名为主并保留自拟别称至备注）查重，自动回填缺失的商户名、分类、渠道与交易单号。
- **退款冲减支出（防虚增收入与双重抵消）**
  - 新增独立 `Refund`（退款）类型，自动冲减当月支出与月度预算占用，不会虚增本月收入。
  - 兼容微信部分退款（`已退款(￥xx)` + `商户消费退款`）、支付宝 `退款成功`，并对同文件内的 `已全额退款` 成对记录智能防双重抵消。
- **轻量可选子分类 + 智能预填**
  - 选完大类后下方直接露出紧凑可选子分类胶囊（例如餐饮下的 `早餐 / 午餐 / 晚餐 / 饮品咖啡 / 甜点零食 / 宵夜聚餐`，以及交通、购物、居家、休闲等高频细分），**单点即选、再点取消、绝不强制**。
  - 结合**商户关键词 + 消费时段**自动预填子分类（支付通知、历史账单导入与手动选类均支持）；「支出回顾」默认保持按大类简洁汇总，点击有细分的大类即可原地展开查看子分类占比。
- **统一账单编辑与长期支出分摊**
  - 在「记一笔」手动录入、支付通知「确认入账」或**长按已有账单条目进入编辑页**时，均可在同一页面修改类型、金额、商户、分类、日期与备注，并统一配置**长期支出分摊**（`2 / 3 / 6 / 12 / 24 / 36` 个月预设或 `2–120` 个月自定义）、**收入不计入统计**以及**确认删除账单**。
  - 长期支出有效期内按月精确到分均摊计入每月「本月支出」与月度预算，避免单笔大额消费一次性挤爆当月预算。
- **可滑动周期卡片 & 柱状图双向联动**
  - 告别无限下拉翻找历史账单：账单明细采用可左右滑动切换的卡片分页，与上方消费趋势柱状图实时双向联动（点击任意柱子立即切换到对应卡片，左右滑动卡片同步高亮对应柱子）。
  - **日视图**：每页一天，按逐笔条目显示；**周视图**：每页七日一组，按日显示（点击任意日期展开当日明细）；**月视图**：每页一月，按月度汇总与分类显示（点击任意分类展开当月明细）。
- **收入克制展示 + 长按「不计入收入」**
  - 首页概览卡顶部年月下方以轻量小字展示「本月收入」，底部全宽聚焦「本月支出」。
  - 在「账单明细」中**长按任意收入条目**，可一键切换「不计入收入 / 恢复计入收入」，轻松解决用于预算分配的工资或垫付回款干扰收入统计的问题。
- **完全本地化与隐私优先**
  - 零网络权限、零第三方统计 SDK，所有账单数据均存储于设备本地 SQLite 数据库中。

---

## 下载安装

前往本仓库的 [Releases](../../releases) 页面下载最新签名 APK（如 `sui-shou-zhang-1.3.0-release.apk`）即可直接安装。

- **最低系统要求**：Android 8.0（API 26）及以上（推荐 Android 12+ 以获得完整背景模糊效果）
- **应用包名**：`com.ledgerleaf.app`

---

## 本地构建与签名说明

### 环境要求
- JDK 17
- Android SDK（`compileSdk = 36`，`minSdk = 26`）

### 构建 Debug 包与运行单元测试

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

### 构建 Release 签名包

本仓库**不包含**任何签名密钥或敏感配置文件。如需自行构建 Release 签名 APK，请在仓库外准备密钥库与属性文件（例如 `release-signing.properties`）：

```properties
storeFile=/path/to/your-release.keystore
storePassword=YOUR_STORE_PASSWORD
keyAlias=YOUR_KEY_ALIAS
keyPassword=YOUR_KEY_PASSWORD
```

然后任选以下一种方式指定路径（`local.properties` 已被 `.gitignore` 忽略）：

1. 在项目根目录 `local.properties` 中添加：
   ```properties
   ledgerleaf.signing.properties=/path/to/release-signing.properties
   ```
2. 或通过环境变量传入：
   ```bash
   export LEDGERLEAF_SIGNING_PROPERTIES=/path/to/release-signing.properties
   ```

随后执行：

```bash
./gradlew :app:assembleRelease
```

---

## 技术栈

- **语言**：Kotlin
- **UI**：Jetpack Compose + Material 3 (`1.4.0`) + 自定义 Continuous-Squircle 渲染引擎
- **数据存储**：原生 Android SQLite（平滑版本迁移）+ Kotlin Coroutines / StateFlow
- **构建**：Gradle Kotlin DSL

---

## 开源许可

本项目基于 [GNU General Public License v3.0](LICENSE) 发布。你可以自由使用、学习、修改与再分发本项目代码，但任何基于本项目的修改或衍生发行版本同样须遵循 GPL-3.0 协议开放源码。
