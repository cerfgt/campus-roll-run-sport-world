# 校园滚木跑

> 校园运动 · Android 客户端完整开源实现

一个用 Android 原生（Java + SQLite/Room）重写的校园跑步 / AI 运动客户端，覆盖**登录、跑步（全部跑步形式）、AI 运动（20 种运动类型）**三大业务线，含完整的**网络协议层（信封加密 / 签名 / 请求头契约）**、**轨迹与路径算法**，以及随包分发的**原生安全库**。

## 功能特性

### 账号与登录
- 手机号 + 密码登录，`LoginProtocol` 构造登录期请求体
- `checkGeeUse` 响应**显式三分支**处理（`LoginProtocol.classifyCheckGeeUse`）：业务错误 → 明确提示；`data=true` → 免验证直登；`data=false` → 拉起 GT4 滑块；空响应 / 解密失败 → 明确报错（不再静默通过）
- 图形验证码（GT4 滑块）内嵌 WebView 完成，登录态写入本地会话
- **DEBUG 构建**把登录关键节点（解密后 error/message/data、direct 判定、GT4 回调、异常栈）追加到 `/sdcard/Android/data/<applicationId>/files/gt4_diag.txt`（`Gt4Diag`，写入 app 专属外部目录无需存储权限；RELEASE 下 R8 剥离全部方法为 no-op，且不写任何凭据）
- 登录后自动同步用户信息、运动目标与任务目录
- 未登录时进入本地预览态（不发起网络请求）

### 跑步
- 三种跑步形式：普通跑 / 记分跑 / 顺序跑（点位组由服务端下发，用户自行选择）
- 轨迹按 **5 秒采样**生成：速度窗口内正弦扰动 + 相邻采样加速度限制，位置沿闭合环单向连续插值
- 顺序跑路径择优：对打卡点全排列做球面距离计算，按规则带三桶选择（含 8! 排列保护）
- 轨迹合法性校验、取点限频（进程内 5 分钟 ≤3 次）、时钟偏差 fail-closed
- 成绩表单按 31 字段子集签名后提交，提交后回读核验

### AI 运动
- 20 种运动类型目录（服务端在线目录 + 离线映射），支持**计数 / 计时 / 自由**三种记录模式
- 目标指标以**每日达标数**为准（缺失时回退运动详情接口并标注来源）
- 计数曲线按 `(seed, duration)` 生成：热身爬坡 → 主体波动 → 收尾衰减
- 四种上报协议模板；**先落库后上传**，支持跳过等待直接按当前进度生成并上传
- 结束后保存记录（不自动上传）/ 跳过等待上传两种收尾路径

### 记录与本机存储
- 本机 Room 数据库存储训练记录（跑步 + AI 运动按时间合并展示）
- 每条记录含上传状态与最后错误信息，支持查看详情
- 未登录时数据完全留在本机

### 界面
- 底部导航四页：**跑步 / AI 运动 / 记录 / 我的**
- 深色主题 + 自定义面板风格；支持离线预览
- 地图页使用高德定位（`AMAP_KEY` 由构建注入，仓库不含密钥）

## 目录结构

```
app/src/main/java/com/campus/rollrun/
├── LoginActivity.java / MainActivity.java / RunnerApp.java   入口
├── net/        网络协议层（30 个文件）
│   ├── CampusApi.java             全部接口声明（路径 / 方法 / 请求体形态）
│   ├── CryptoInterceptor.java     信封层拦截器（请求加密 / 响应解密）
│   ├── NetSecEnvelope.java        原生信封封装（加密 / 解密 / 初始化探针）
│   ├── HeaderInterceptor.java     请求头契约（设备指纹 / 时间戳 / 签名头）
│   ├── ErrorInterceptor.java      统一错误码处理
│   ├── Signature.java             签名算法（排序串 + 盐 → md5 小写；盐运行时注入）
│   ├── SaltProvider.java          盐来源链（编译期注入 / 运行期覆盖 / 占位回退）
│   ├── LoginProtocol.java         登录期请求体构造 + `classifyCheckGeeUse` 分支判定
│   ├── Gt4Diag.java               DEBUG 登录诊断落盘（不写凭据；RELEASE no-op）
│   ├── NetClient.java             OkHttp 客户端与拦截器装配
│   ├── SessionStore.java          会话状态存取
│   ├── Device.java                设备信息采集
│   └── Ai*.java                   业务实体（AI 任务 / 达成记录 / 运动详情）
├── run/        跑步算法（22 个文件）
│   ├── GeoPoint / TrackPoint / Track            坐标与轨迹模型
│   ├── TrackGenerator                           轨迹生成（5s 采样、物理边界、闭环绕圈）
│   ├── TrackValidator                           轨迹合法性校验
│   ├── RunPoint / RunPointPlan / RunPointRateLimiter   打卡点模型与取点频控
│   ├── RunMode / RunModeConfig                  跑步形式与规则参数
│   ├── SequenceRouteCalculator                  顺序跑路径择优（全排列 + 距离带）
│   └── RunPayloadBuilder                        成绩表单装配（签名字段子集）
├── jumprope/   AI 运动（9 个文件）
│   ├── AiSport / AiSportCatalog / AiSportMode   运动条目与上报模式
│   ├── AiTargetProfile                          目标指标（每日达标数语义）
│   ├── AiSportSessionPlan                       会话计划推演
│   ├── JumpRopeCurve                            计数曲线
│   └── JumpRopePayload                          成绩数据装配
├── data/       本地记录实体（3 个文件）
└── ui/         界面（5 个 Fragment + 入口 Activity）

app/src/main/
├── assets/     本地前端资源（AI 运动视频 / 离线地图数据）
├── jniLibs/    arm64-v8a 原生安全库与定位库
└── res/        布局 / 图标 / 字符串
```

## 技术要点

### 协议层

**信封加解密**：请求体在 `CryptoInterceptor` 内按路径白名单分流——命中白名单的路径按明文发送，其余路径经 `NetSecEnvelope` 交给原生库加密为 `{d,h,k,p,t}` 信封；响应统一解密后再进入业务层。

**签名**：

```
originalSign = 排序后的键值串（31 字段子集）
signature    = md5Lower(originalSign + salt)
tokenSign    = md5Lower("timeStamp=..&token=..&uid=.." + salt)
```

盐由 `SaltProvider` 三级获取（编译期注入 → 运行期覆盖 → 占位回退）。**本仓库不含真实盐值**，`Signature.FIXED_SALT` 为占位符，构建时通过 `NETLAYER_KEY5` 注入。

**请求头契约**：`HeaderInterceptor` 注入设备与身份头（appVersion / 设备指纹 / timeStamp / nonce / tokenSign / headerSign 等）；未登录态不下发身份头。

**登录分支判定**（`LoginProtocol.classifyCheckGeeUse`，对应 V80 修复）：

```
bean 为空 / error<=0 且无 message/data → BRANCH_EMPTY   空响应，明确报错
error != 10000                        → BRANCH_ERROR   业务错误，明确提示
data == true                          → BRANCH_DIRECT  免验证直登
data == false                         → BRANCH_GT4     拉起 GT4 滑块
```

四路都有明确出口，不会静默通过；DEBUG 构建把判定依据写入 `/sdcard/Android/data/<applicationId>/files/gt4_diag.txt`，便于在真机上核对服务端真实返回形态。

**版本对齐**：`appVersion` 取自 `BuildConfig.VERSION_NAME`（默认 `7.4.31` / versionCode `414`，对齐官方与 vivo 商店当前版本），可用 `-PVERSION_NAME` 覆盖。

### 算法层

**轨迹生成（TrackGenerator）**：5 秒采样窗口；速度在规则窗口内做正弦扰动 + 相邻采样加速度限制；总距离按速度权重分配；位置沿闭合环单向连续插值（跨圈不折返）；时钟偏差 / 最短时长 / 最小距离 fail-closed。

**顺序跑路径择优（SequenceRouteCalculator）**：对 N 个打卡点做 DFS 全排列，逐排列计算相邻点球面直线总距，升序排序后按规则带三桶选择：

```
高强度: [0.6 × dayGoal, dayGoal]
普通:   [0.8 × minDistance, min(1.2 × minDistance, dayGoal)]

带内非空 → 带内均匀随机
全部过短 → 取最长（贴近下限）
全部过长 → 取最短（贴近上限）
规则带空 → 服务端原序
```

选中排列后把通过顺序写回 `position`（0..n-1）；点数超过 8 直接 fail-closed（8! 排列保护）。

**计数曲线与目标规划**：`JumpRopeCurve` 按 `(seed, duration)` 生成确定性节奏曲线（热身爬坡 / 主体波动 / 收尾衰减）；`AiTargetProfile` 以每日达标数为默认目标，缺失时回退运动详情接口并标注来源；纯时长类目标以分钟计，计数类按目标次数 ÷ 目标频率推演时长。

## 构建

**前置**：JDK 17+、Android SDK（platform 35 / build-tools 34+）

```bash
# 1) 配置 SDK 路径（本文件不入库）
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

# 2) 配置构建参数（本文件不入库；示例见 signing.properties.example）
cat > signing.properties <<EOF
RELEASE_STORE_FILE=/path/to/your-release.jks
RELEASE_STORE_PASSWORD=******
RELEASE_KEY_ALIAS=your-alias
RELEASE_KEY_PASSWORD=******
EOF

# 3) 构建 Debug
bash build-debug.sh assembleDebug
# 或直接
./gradlew assembleDebug

# 4) 构建 Release（需签名配置）
bash build-final.sh assembleRelease
```

**可选 Gradle 属性**（`gradle.properties` 或 `-P` 传入）：

| 属性 | 默认 | 说明 |
| --- | --- | --- |
| `APP_ID` | `com.campus.rollrun` | 应用 applicationId（单套源码出两个变体） |
| `VERSION_NAME` | `7.4.31` | versionName（同时作为请求头 `appVersion`，默认对齐官方最新版） |
| `VERSION_CODE` | `414` | versionCode |
| `NETLAYER_KEY5` | 空 | 协议签名盐（构建时注入 `BuildConfig`，仓库与 APK 均不含明文） |
| `AMAP_KEY` | 空 | 高德定位 API Key（仓库不含默认值） |

**两个变体（同一套源码）**：

```bash
# 发布变体（默认 identity + 发布 keystore）
bash build-final.sh assembleRelease

# 本地自用变体（沿用原包名与原签名，便于在已安装设备上原地升级）
bash build-final.sh -PAPP_ID=com.campus.runne1 assembleRelease
```

> **发布变体与本地自用变体的包名、签名身份是有意不同的**：`com.campus.rollrun` 用发布 keystore 签，`com.campus.runne1` 用本地 keystore 签；两者不能互相覆盖安装。签名配置从 `signing.properties`（不入库）读取，缺失时该变体不签名。

**输出**：`app/build/outputs/apk/release/app-release.apk`

**测试**：`./gradlew testDebugUnitTest`（127 个单测：协议签名、登录分支判定与反例、轨迹算法、顺序跑择优、表单装配、UI 契约等）

## 使用说明

1. **登录**：首次打开进入登录页，输入手机号与密码，按提示完成滑块验证后自动进入主页；也可点「本地预览」跳过登录浏览界面（不发起请求）。若登录异常，DEBUG 构建会在 `/sdcard/Android/data/<applicationId>/files/gt4_diag.txt` 留下判定依据（解密后 error/message/data、走的分支、异常栈），可直接用 `adb shell cat` 或文件管理器取出。
2. **跑步**：底部导航「跑步」→ 选择跑步形式（普通 / 记分 / 顺序）→ 需要点位组时从服务端下发列表中选择一组 → 开始跑步。界面显示实时配速、距离与打卡点进度；结束后自动生成轨迹并提交。
3. **AI 运动**：底部导航「AI 运动」→ 选择运动类型与记录模式（计数 / 计时 / 自由）→ 按服务端目标推演时长 → 开始。中途可「跳过等待」按当前进度生成并上传，或「结束并保存」仅落库不自动上传。
4. **记录**：底部导航「记录」→ 按时间合并查看跑步与 AI 运动历史，点击可看详情与上传状态。
5. **我的**：查看账号信息与本地预览态。
6. **本机数据**：所有记录保存在应用私有目录的 Room 数据库中，不随仓库分发；卸载后清除。

## 免责声明

本项目为协议与算法的学习、研究和技术交流用途。仓库源码已脱敏（不含真实盐值、第三方 API Key 与签名证书）：要跑通签名，请通过 `NETLAYER_KEY5` 属性或 `SaltProvider.setRuntimeKey5()` 注入你自己的盐值；要编译安装包，请使用自己的签名证书。使用者请遵守所在学校与平台的相关规定，切勿用于违反服务条款或法律法规的用途。
