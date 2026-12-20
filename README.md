# 校园滚木跑-运动世界(校园)

校园运动客户端的核心实现整理：**网络协议层（信封加密 / 签名 / 请求头契约）**、运动轨迹与路径算法、AI 运动目标规划，以及随包分发的原生安全库。仅保留各模块自身的函数实现，不含界面层与业务流程编排代码。

## 目录结构

```
src/
├── net/       网络协议层（核心）
│   ├── CampusApi.java             全部接口声明（路径 / 方法 / 请求体形态）
│   ├── CryptoInterceptor.java     信封层拦截器（请求加密 / 响应解密）
│   ├── NetSecEnvelope.java        原生信封封装（加密 / 解密 / 初始化探针）
│   ├── HeaderInterceptor.java     请求头契约（设备指纹 / 时间戳 / 签名头）
│   ├── ErrorInterceptor.java      统一错误码处理
│   ├── Signature.java             签名算法（排序串 + 盐 → md5 小写；盐运行时注入）
│   ├── SaltProvider.java          盐来源链（编译期注入 / 运行期覆盖 / 占位回退）
│   ├── LoginProtocol.java         登录期请求体构造
│   ├── NetClient.java             OkHttp 客户端与拦截器装配
│   ├── SessionStore.java          会话状态存取
│   ├── Device.java                设备信息采集
│   └── Ai*.java                   业务实体（AI 任务 / 达成记录 / 运动详情）
├── run/       跑步算法
│   ├── GeoPoint / TrackPoint / Track            坐标与轨迹模型
│   ├── TrackGenerator                           轨迹生成（5s 采样、物理边界、闭环绕圈）
│   ├── TrackValidator                           轨迹合法性校验
│   ├── RunPoint / RunPointPlan / RunPointRateLimiter   打卡点模型与取点频控
│   ├── RunMode / RunModeConfig                  跑步形式与规则参数
│   ├── SequenceRouteCalculator                  顺序跑路径择优（全排列 + 距离带）
│   └── RunPayloadBuilder                        成绩表单装配（签名字段子集）
├── jumprope/  AI 运动
│   ├── AiSport / AiSportCatalog / AiSportMode   运动条目与上报模式
│   ├── AiTargetProfile                          目标指标（每日达标数语义）
│   ├── AiSportSessionPlan                       会话计划推演
│   ├── JumpRopeCurve                            计数曲线
│   └── JumpRopePayload                          成绩数据装配
└── data/      本地记录实体

libs/arm64-v8a/libnetseckit-4.2.4.so    随包原生安全库（信封加解密实现）
```

## 协议层要点

### 信封加解密

请求体在 `CryptoInterceptor` 内按路径白名单分流：命中白名单的路径按明文发送，其余路径经 `NetSecEnvelope` 交给原生库加密为 `{d,h,k,p,t}` 信封；响应统一解密后再进入业务层。

### 签名

```
originalSign = 排序后的键值串（31 字段子集）
signature    = md5Lower(originalSign + salt)
tokenSign    = md5Lower("timeStamp=..&token=..&uid=.." + salt)
```

盐由 `SaltProvider` 三级获取（编译期注入 → 运行期覆盖 → 占位回退）；**本仓库不含真实盐值**，`Signature.FIXED_SALT` 为占位符。

### 请求头契约

`HeaderInterceptor` 注入设备与身份头（appVersion / 设备指纹 / timeStamp / nonce / tokenSign / headerSign 等）；未登录态不下发身份头。

## 算法层要点

### 轨迹生成（TrackGenerator）

5 秒采样窗口；速度在规则窗口内做正弦扰动 + 相邻采样加速度限制；总距离按速度权重分配；位置沿闭合环单向连续插值（跨圈不折返）；时钟偏差 / 最短时长 / 最小距离 fail-closed。

### 顺序跑路径择优（SequenceRouteCalculator）

对 N 个打卡点做 DFS 全排列，逐排列计算相邻点球面直线总距，升序排序后按规则带三桶选择：

```
高强度: [0.6 × dayGoal, dayGoal]
普通:   [0.8 × minDistance, min(1.2 × minDistance, dayGoal)]

带内非空 → 带内均匀随机
全部过短 → 取最长（贴近下限）
全部过长 → 取最短（贴近上限）
规则带空 → 服务端原序
```

选中排列后把通过顺序写回 `position`（0..n-1）；点数超过 8 直接 fail-closed（8! 排列保护）。

### 计数曲线与目标规划

`JumpRopeCurve` 按 `(seed, duration)` 生成确定性节奏曲线（热身爬坡 / 主体波动 / 收尾衰减）；`AiTargetProfile` 以每日达标数为默认目标，缺失时回退运动详情接口并标注来源；纯时长类目标以分钟计，计数类按目标次数 ÷ 目标频率推演时长。

## 构建说明

- `src/net`、`src/run`、`src/jumprope`、`src/data` 为 Android 工程源码，需置于应用模块的 `src/main/java` 下编译（依赖 OkHttp、Gson 与 Android SDK）；
- `src/run`、`src/jumprope`、`src/data` 中的纯算法类可脱离 Android 单独编译（仅依赖 Gson）；
- `libs/arm64-v8a/` 下的原生库放入 `src/main/jniLibs/arm64-v8a/`。

## 免责声明

本项目仅用于协议与算法的学习、研究和技术交流；不包含界面与业务编排代码，不提供可直接运行的完整应用。使用者请遵守所在学校与平台的相关规定。
