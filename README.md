# 悄记 · 支付自动记账

> 付完就记好了。

监听微信/支付宝通知与银行短信，自动归并、识别退款、分类入账；
微信零钱付不出通知的场景靠手动补录兜底。数据全部存在本机。

## 下载

正式包在 [Releases](https://github.com/Ohio-HYF/ledger/releases) 页面下载。
仓库只放源码，APK 不进 git 历史 —— 否则每个版本的 18MB 二进制都会永久堆积。

## 一、环境要求

| 项 | 版本 |
|---|---|
| Android Studio | Ladybug (2024.2) 或更新 |
| JDK | 17 |
| compileSdk / targetSdk | 35 |
| minSdk | 31（Android 12） |
| 真机 | vivo X200 / X300 |

## 二、构建（两条路，选一条）

### 路线 A：命令行（已在本机跑通，不需要 Android Studio）

工程内已经装好了 SDK 与 Gradle，直接：

```bash
./build.sh                        # 调试包
./build.sh :app:assembleRelease   # 正式包
# 产物：app/build/outputs/apk/debug/app-debug.apk
#       app/build/outputs/apk/release/app-release.apk
```

依赖的工具链都在 `.toolchain/`（已 gitignore）：

```
.toolchain/
├── sdk/platforms/android-35        编译用 android.jar
├── sdk/build-tools/35.0.0          aapt2 / d8 / apksigner
├── sdk/platform-tools/adb          装机与看日志
├── gradle-8.9/                     构建器
├── gradle-home/                    依赖缓存（GRADLE_USER_HOME）
├── debug.keystore                  调试签名
└── release.keystore                正式签名（与 debug 同一把钥匙，便于覆盖升级）
```

### 路线 B：Android Studio

1. Android Studio → Open → 选 `ledger-app` 目录
2. 首次同步会提示缺 Gradle Wrapper，用 `gradle wrapper --gradle-version 8.9` 或让 AS 生成
3. `local.properties` 里的 `sdk.dir` 已指向 `.toolchain/sdk`，也可以改成你自己的 SDK 路径

### 三个已经踩掉的构建坑（复现时直接跳过）

| 现象 | 原因 | 解法 |
|---|---|---|
| `Failed to load native library 'libnative-platform.dylib'` | Gradle 缓存默认写 `~/.gradle`，沙箱不可写 | `GRADLE_USER_HOME` 指到工程内 |
| `Failed to find Build Tools revision 34.0.0` | AGP 8.7 默认版本是 34.0.0，我们只装了 35 | `buildToolsVersion = "35.0.0"` |
| `Unable to create debug keystore in ~/.android` | 同上，沙箱限制 | 工程内 `.toolchain/debug.keystore` + `signingConfigs.debug` |

## 三、安装到手机

```bash
.toolchain/sdk/platform-tools/adb install -r 自动记账-0.1.0-debug.apk
```

或者直接点 Android Studio 的 Run。

## 四、授予权限（关键）

> 下文的 `adb` 指 `.toolchain/sdk/platform-tools/adb`，先加进 PATH 省事：
> `export PATH="$PWD/.toolchain/sdk/platform-tools:$PATH"`

App 内点击按钮授权，或者用 adb 一条条给（更快）：

```bash
# 短信权限
adb shell pm grant com.hyf.ledger android.permission.READ_SMS
adb shell pm grant com.hyf.ledger android.permission.RECEIVE_SMS

# 通知读取权限（Android 12+）
adb shell cmd notification allow_listener \
  com.hyf.ledger/com.hyf.ledger.service.PayNotificationListener

# 上面这条不通时用这个兜底
adb shell settings put secure enabled_notification_listeners \
  com.hyf.ledger/com.hyf.ledger.service.PayNotificationListener
```

### vivo 必做 5 处设置

| # | 路径 | 设置 |
|---|---|---|
| 1 | 设置 → 应用与权限 → 应用管理 → 自动记账 → 耗电管理 | 允许后台高耗电 |
| 2 | i管家 → 权限管理 → 自启动 | 打开 |
| 3 | i管家 → 权限管理 → 关联启动 | 打开 |
| 4 | 设置 → 电池 → 睡眠模式 | 加白名单 |
| 5 | 设置 → 通知与状态栏 → 通知管理 → 微信 | **通知显示消息详情 = 开** |

第 5 条决定微信通道能否工作，务必确认。

## 五、验证采集是否正常

```bash
adb logcat -s Ledger
```

正常会看到：

```
I Ledger: schema executed, ok=xx failed=0
I Ledger: notification listener connected
I Ledger: NOTI [com.tencent.mm] 微信支付 | 微信支付凭证 ￥23.00 ...
I Ledger: SMS [95555] 【招商银行】您账户1234于...
```

然后分别做这几件事，每种至少一笔：

- [ ] 微信零钱付一笔
- [ ] 微信绑定银行卡付一笔
- [ ] 支付宝余额付一笔
- [ ] 支付宝绑定银行卡付一笔
- [ ] 直接刷卡/云闪付一笔
- [ ] 一笔退款

App 首页的"通道自检"会显示每个渠道**带金额的比例**：

- 微信 0% → "通知显示消息详情"没开
- 银行短信 0% → 发件人号码不在白名单，或正文格式特殊

## 六、导出样本给我

攒够 3 天（至少 20 条）后：

```bash
adb exec-out run-as com.hyf.ledger cat databases/ledger.db > ledger.db
```

把 `ledger.db` 发我，我按真实文案写 `parse_rule` 正则。

只想看文本的话：

```bash
adb shell "run-as com.hyf.ledger sqlite3 /data/data/com.hyf.ledger/databases/ledger.db \
  'SELECT source, package_name, sender, title, body FROM event ORDER BY received_at DESC LIMIT 50;'"
```

> 手机里不一定装了 sqlite3，装不上就直接拉 db 文件。

## 七、代码结构（v1.0.0）

```
app/src/main/java/com/hyf/ledger/
├── LedgerApp.kt                     Application，持有 repo / txns 单例
├── data/
│   ├── LedgerDb.kt                  SQLiteOpenHelper，执行 assets/schema.sql
│   ├── EventRecord.kt               事件模型 + 通道自检结果
│   ├── EventRepository.kt           原始事件幂等写入与查询
│   ├── Parser.kt                    从文本抽金额/卡尾号/商户/退款标记
│   ├── PaymentFilter.kt             按标题识别支付通知（挡聊天/营销）
│   ├── TxnStore.kt                  归并、建账、分类、统计、增删改
│   ├── CsvExporter.kt               CSV 导出（BOM + RFC4180）
│   └── Ingest.kt                    统一入口：先落证据，再尝试入账
├── service/
│   └── PayNotificationListener.kt   通知采集（白名单 + 标题识别 + 嗅探日志）
├── receiver/
│   └── SmsReceiver.kt               银行短信采集（号码 + 金额 + 动词三重过滤）
├── util/
│   ├── Hashing.kt                   事件去重主键
│   ├── BankSenders.kt               银行号码库与短信判定
│   ├── NotificationAccess.kt        通知使用权读取、判定与跳转
│   └── Prefs.kt                     连接状态 + 通知标题统计
└── ui/
    ├── MainActivity.kt              只负责挂 AppRoot
    ├── AppRoot.kt                   底部导航 + 编辑弹窗 + 导出
    ├── LedgerScreen.kt              账单：月份卡 + 按天分组流水
    ├── StatsScreen.kt               统计：分类 / 平台 / 渠道
    ├── SettingsScreen.kt            设置：权限 / 数据 / 诊断
    ├── RawScreen.kt                 原始证据二级页
    ├── TxnEditDialog.kt             编辑：收支 / 金额 / 分类 / 删除
    ├── ManualEntryDialog.kt        手动补录：收支 / 金额 / 日期 / 分类 / 备注
    ├── CategoryManageScreen.kt     分类增删改 + 排序
    ├── Components.kt                通用卡片、金额格式化、配色
    └── theme/Theme.kt               Material3 主题
```

## 八、归并规则：为什么两条证据只算一笔

一笔"支付宝绑卡支付"会产生**两条原始证据**：

```
支付宝通知  你已成功付款 23.00 元
银行短信    【招商银行】您账户1234于...消费人民币23.00元
```

两条都是真的，都必须存进 `event` 表（原始证据）。但账本上应该只有**一笔** `txn`，
带两条证据。归并逻辑（`TxnStore.findMergeCandidate`）：

| 条件 | 说明 |
|---|---|
| 金额绝对相等 | 一分不差才算同一笔 |
| 时间差 ≤ 300 秒 | 银行短信常延迟 1–3 分钟 |
| **渠道不同** | 支付宝 + 银行短信算同一笔；两条都来自支付宝则视为两笔 |

命中后，主记录保留**渠道可信度最高**的那条：
`银行短信 > 银行推送 > 支付宝 > 微信`（银行短信带卡号和余额，信息最全）。

### 怎么验证归并生效

```bash
adb logcat -s Ledger | grep MERGED
```

看到这条就是合并成功：

```
I Ledger: MERGED txn=a1b2c3d4 <- event=9f8e7d6c channel=BANK_SMS
```

App 首页切到「按笔」视图，那条账下方会显示 `已归并 2 条证据`。

### 注意：归并只发生在新事件入库时

升级到 0.4.0 之前采集的旧数据**不会自动重新归并**。想干净验证一次：

```bash
adb shell pm clear com.hyf.ledger      # 清库（通知使用权不受影响）
```

然后重新付一笔支付宝绑卡，应该只出 1 笔、`已归并 2 条证据`。

## 九、分类规则：只信商户名，不信广告

早期版本拿整段通知去匹配关键词，结果支付宝尾巴上的 **"点击领1元话费券"**
把一笔厨房用纸归成了「通讯·话费」。修法两条：

**1. 匹配前先清洗**
按标点切段，含 `领券/领取/点击/优惠券/红包/立减/满减/抽奖/积分/秒杀/活动/话费券`
的段落整段丢弃。

**2. 匹配顺序：商户名 → 清洗后的正文**
商户名是强信号；正文只作兜底。两者都没命中就留「未分类」，**不猜**。

### 金额提取也会被带偏，一起修了

"1元话费券"里的 `1元` 曾经可能被当成支付金额。现在改成**候选打分取最高**：

| 特征 | 权重 |
|---|---|
| 带 ¥ / ￥ | +100 |
| 带"元" | +40 |
| 两位小数 | +30 |
| 前文有"付款/支付/消费/扣款" | +25 |
| 后接"券/红包/优惠" | −150 |
| 纯整数且无符号 | −40 |
| 长整数（订单号） | −200 |

低于 30 分直接丢弃。

### 验证过的用例

| 输入 | 期望 | 实际 |
|---|---|---|
| `你已成功付款 23.00 元` + `点击领1元话费券` | 23.00，不进话费 | ✅ |
| `恭喜获得1元话费券，点击领取` | 不记账 | ✅ 未识别金额 |
| `¥128.50 收款方：美团` | 128.50 | ✅ |
| `订单号 20261123163000123 支付成功 9.90 元` | 9.90 | ✅ 忽略订单号 |
| 招行短信含"在星巴克消费" | 23.00 + 餐饮 | ✅ |

> 局限：分类只能依据文字里出现的信息。通知里没有商品名时，只能靠商户名，
> 两者都没有就只能是「未分类」—— 这比猜错好。

## 十、支付通知识别：两道闸

### 第一道：包白名单

只处理三类来源，其余应用的通知**在入口就丢弃** —— 避免被海量无关通知淹没：

```
微信  com.tencent.mm
支付宝 com.eg.android.AlipayGphone
银行  工行、招行(cmb.pb)、中行、建行、农行、交行、邮储、中信、
      民生、兴业、光大、平安、浦发、广发、华夏、云闪付
```

被挡下但"内容像银行动账"的包名会记进设置页的「白名单候补」，
补白名单时照单添加即可，不用靠猜。

### 第二道：内容校验（白名单内）

| 来源 | 判定条件 |
|---|---|
| 微信 | 标题含「微信支付 / 微信收款助手」，**或**正文含「微信支付凭证」；且正文有支付语境 |
| 支付宝 | 标题或正文含「交易提醒 / 退款提醒」；兜底：标题含「支付宝/支付助手」+ 支付语境 |
| 银行 App | 卡号(尾号/账户 4 位) + 动账动词；先按段落剔除营销段 |

支付语境词：`付款｜支付成功｜已支付｜消费｜扣款｜收款｜到账｜退款｜交易｜缴费｜转账`

> 依据：微信支付凭证由「微信支付」服务号发出，聊天通知的标题是好友昵称。
> 开源实现 [WhereIsMyMoney](https://github.com/FridayKoi/WhereIsMyMoney)
> 也是按 `title == "微信支付"` 认的（但它额外放行了 `title == "微信"`，会误收聊天）。

### 标题会随版本变，所以把标题记下来

首页「**通知标题分布**」卡片列出实际抓到的 `(包名, 标题, 次数)`。
如果支付通知没被识别，先看这张表里支付通知的真实标题是什么，
告诉我就能加进规则，不用重新猜。

### 解析层还有第二道闸

金额候选必须**带 ¥/￥ 或前面有支付动词**才认，否则：

```
"我转你23.00元"      → 无符号、无支付动词 → 丢弃
"这个23.00元很值"     → 同上 → 丢弃
"你已成功付款23.00元"  → 有"付款" → 23.00 ✓
"¥23.00"            → 有符号 → 23.00 ✓
```

### 验证过的用例（11/11 通过）

| 用例 | 标题 | 放行 | 结果 |
|---|---|---|---|
| 支付宝·付款 | 交易提醒 | ✅ | 记账 |
| 支付宝·退款 | 退款提醒 | ✅ | 记账（负数冲抵） |
| 支付宝·标题在正文 | 支付宝 + 【交易提醒】 | ✅ | 记账 |
| 支付宝·营销红包 | 支付宝 | ❌ | 不记账 |
| 支付宝·普通消息 | 支付宝 | ❌ | 不记账 |
| 微信·支付凭证 | 微信支付 | ✅ | 23.00 / 咖啡奶茶 |
| 微信·服务通知聚合 | 服务通知 + 正文含凭证 | ✅ | 记账 |
| 微信·好友聊天带金额 | 张三 | ❌ | 不记账 |
| 微信·聊天提到"微信支付" | 张三 | ❌ | 不记账 |
| 微信·群消息带金额 | 家庭群 | ❌ | 不记账 |
| 微信·支付营销"立减金" | 微信支付 | ❌ | 不记账 |

### 过滤掉的会打日志

```bash
adb logcat -s Ledger | grep FILTERED
# D Ledger: FILTERED [com.tencent.mm] 张三 | 我转你23.00元，收一下
```

## 十一、排查：为什么某笔没记上

先看 App 首页的「监听服务诊断」卡片，三种状态对应三种原因：

| 卡片显示 | 含义 | 处理 |
|---|---|---|
| 通知使用权未授予（红） | 监听服务根本没启动，所有 App 通知都收不到 | 点「去授权」，在系统列表里打开本 App |
| 已授权但从未连上（橙） | 权限给了，服务没跑起来，多为被 vivo 冻结 | 加自启动 + 后台高耗电白名单，重启手机，重进本页 |
| 已连接 N 次（绿） | 服务正常，没记上就是**那条通知不存在**或**包名不在白名单** | 用下面的嗅探命令定位 |

### 通知嗅探（定位真实包名）

v0.2 起，**所有**通知都会打一条 `LedgerSniff` 日志，只含包名和标题：

```bash
adb logcat -s LedgerSniff
```

然后去付一笔，看日志里出现哪些包名。若支付宝通知出现了但没入库，
说明包名和白名单不一致，把日志里的包名发我，加进 `PayNotificationListener.WATCHED`。

### 各渠道的固有限制

| 渠道 | 能否自动 | 说明 |
|---|---|---|
| 银行短信 | ✅ 可靠 | 只要卡有动账短信就是最稳的 |
| 银行 App 推送 | ✅ 一般可靠 | 包名随版本变化，需嗅探确认 |
| 支付宝 | 🟡 取决于通知 | 需确认支付宝的通知权限与"支付助手"渠道未被关闭 |
| 微信零钱 | ❌ 经常没有通知 | 微信支付凭证是服务号消息，用户关掉通知就完全没有系统通知，无兜底 |
| 微信绑卡 | 🟡 短信兜底 | 即使微信通知没有，银行短信也会记到 |

> 微信零钱是这套方案唯一无法自动覆盖的场景。兜底只有两条：
> ①确认微信「接收新消息通知」「通知显示消息详情」都开着；
> ②每月用微信账单 CSV 做一次对账补录。

## 十二、这一版有意没做的事

- **解析**：`parse_rule` 表是空的，等你攒够样本
- **归并去重**：现在只保证"同内容同分钟不重复"，跨渠道归并要等解析之后再写
- **记账 UI**：没有账本页，只有采集台
- **CSV 导出**：Day 4 再做
- **Room**：直接用 SQLiteOpenHelper 执行 schema.sql，避免两份 schema 打架

## 十三、已知待验证

- 微信"通知显示消息详情"是否开启（B1）—— 用首页"通道自检"看
- 三家银行短信的真实模板 —— 等样本
- vivo X200 / X300 上的后台存活表现 —— 采集 3 天统计断档
