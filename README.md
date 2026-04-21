# SDKCollectorLab

`SDKCollectorLab` 现在的主目标不再是“改代码后验证几个固定函数”，而是一个可持续使用的“统一交互式采集实验台”。

大多数后续测试现在可以直接这样完成：

1. 打开 App
2. 搜索字段或按能力分类浏览
3. 勾选字段
4. 点击“执行测试”
5. 在结果页查看最新结果、最近历史、重点字段、按能力分组结果和原始结果

也就是说，后续多数测试点不再需要为了新增一个观察字段就重写代码、重打包 APK。

## 当前主交互

首页默认只强调 4 步：

1. `基础环境准备`
1. `字段搜索`
2. `勾选字段`
3. `执行测试`
4. `看结果`

高级内容默认折叠收起：

- 延迟执行 / 重复执行
- 输入与点击上下文
- 附加条件
- 实验模板

首页现在更像“配置台”，职责是：

- 基础环境准备
- 搜字段 / 选字段
- 选模板
- 执行测试

结果页负责：

- 结果摘要
- 重点字段
- 原始结果
- 风险评分
- 历史结果轻量对比
- 导出结果与导出状态

前端中文化命名如下：

- 能力分类
- 字段搜索
- 可选字段
- 已选字段
- 重点字段
- 执行测试
- 测试结果
- 原始结果
- 实验模板
- 附加条件（高级）
- 最近一次导出

## 标准交互实验页怎么用

如果你主要想验证：

- 自动点击
- 无触摸点击 / 无触摸输入
- 粘贴 / setText / 程序写入
- 触摸轨迹 / 点击 / 焦点 / 输入因果链

建议直接切到 `交互实验` 页签。

这个页面把一轮实验窗口定义为：

- 从进入页面或点击 `重置本轮` 开始
- 到点击 `提交测试` 为止

这一轮里会统一记录：

- 触摸
- 点击
- 焦点变化
- 文本输入
- 粘贴
- 程序写入

页面分成 4 个区：

1. `模拟工具栏`
   - 一键触发输入区 / 点击区 / 滑动区的目标行为
2. `输入区`
   - 手打、paste、setText、无触摸写入、焦点跳转
3. `点击区`
   - 标准点击、连续同点点击、无触摸点击
4. `滑动区`
   - 真实滑动、短滑动、长滑动、匀速滑动
5. `提交区`
   - 看本轮轻量摘要
   - 点击 `提交测试`
   - 或点击 `重置本轮`

三个实验区分别负责：

- `输入区`
  - typing / paste / setText / 无触摸写入 / 焦点跳转
- `点击区`
  - click.hasTouchBeforeClick / click.touchToClickGapMs / sameCoordClickRate / 无触摸点击
- `滑动区`
  - touch down / move / up / pathPointCount / pathLength / velocitySummary

点击 `提交测试` 后，App 会统一汇总最近一次实验窗口，并沿用现有结果页展示：

- 结果摘要
- 重点字段
- 原始结果
- 历史记录

## 模拟工具栏如何映射到实验区

输入区相关：

- `程序写入`
- `整段替换写入`
- `分段批量写入`
- `模拟粘贴`
- `长文本粘贴`
- `无触摸写入`
- `焦点跳转`

点击区相关：

- `连续同点点击`
- `无触摸点击`

滑动区相关：

- `模拟短滑动`
- `模拟长滑动`
- `模拟匀速滑动`

## 控制动作为什么不计入采集窗口

交互实验页里有两类动作：

- `控制动作`
  - 模拟工具按钮
  - 提交测试
  - 重置本轮
- `目标区行为`
  - 输入区内真实发生的文本变化 / 焦点变化
  - 点击区内真实发生的点击
  - 滑动区内真实发生的轨迹

控制动作本身不会进入页面会话采集窗口，也不会参与字段统计和风险评分。

也就是说：

- 点击模拟按钮本身不计入
- 点击提交测试按钮本身不计入
- 点击重置本轮按钮本身不计入

只有它们在目标区里真正触发出的行为结果才会进入统计。

## sceneTag 是什么

`sceneTag` 是当前实验窗口的场景标签，用来标记这轮实验主要模拟了什么行为。

常见标签包括：

- `set_text`
- `replace_write`
- `batch_write`
- `paste`
- `long_paste`
- `no_touch_input`
- `focus_jump`
- `fixed_coord_click`
- `no_touch_click`
- `short_swipe`
- `long_swipe`
- `constant_swipe`

`sceneTag` 不会覆盖用户填写的 `experimentName`，而是作为补充标签出现在：

- 交互实验页本轮摘要
- 结果页摘要
- 历史结果轻量对比

## 交互实验页的 UI 约定

为避免用户分不清“按钮作用到哪里”，当前交互实验页按实验区做了颜色区分：

- 输入区相关按钮和区域：蓝色
- 点击区相关按钮和区域：橙色
- 滑动区相关按钮和区域：绿色

每个模拟按钮都会明确写出：

- 它模拟什么
- 它作用在哪个实验区

同时，按钮右侧的 `影响` 提示可以展开查看：

- 按钮作用说明
- 目标实验区
- 主要影响字段
- 主要影响子分

这样在点击前就能快速知道，这个按钮更可能影响哪些字段和评分维度。

当你点击某个模拟按钮后，目标实验区会有轻量高亮反馈，方便确认这个按钮打到了哪里。

## 当前活跃实验区是什么意思

交互实验页右下角悬浮的“本轮记录”面板里会显示：

- `当前活跃实验区`

它表示这轮实验窗口内，最近一次进入采集窗口的目标区行为来自：

- 输入区
- 点击区
- 滑动区
- 暂无

判定规则是：

- 只看目标区里真实发生的行为
- 不看控制动作

所以：

- 模拟工具按钮
- 提交测试
- 重置本轮

都不会影响“当前活跃实验区”。

## 当前能力分类

第一版已预埋以下系统能力分类，并支持字段搜索与勾选执行：

1. 剪贴板
   - `clipboard.hasPrimaryClip`
   - `clipboard.itemCount`
   - `clipboard.mimeTypes`
   - `clipboard.textLength`
   - `clipboard.hasText`
   - `clipboard.label`
   - `clipboard.summary`
   - `clipboard.timestamp`
   - `clipboard.lastWriteTime`
   - `clipboard.copyTime`
   - 说明：Android Clipboard API 未公开稳定的“内容写入时间”接口，因此以上时间字段当前会明确返回“不可用 / 平台限制”，而不是静默失败

2. 设备与系统
   - `device.brand`
   - `device.model`
   - `device.manufacturer`
   - `device.device`
   - `device.product`
   - `system.sdkInt`
   - `system.release`
   - `system.incremental`
   - `system.locale`
   - `system.language`
   - `system.country`
   - `system.timezone`
   - `system.bootTimeSummary`
   - `system.is24HourFormat`

3. 应用与包信息
   - `app.packageName`
   - `app.versionName`
   - `app.versionCode`
   - `app.firstInstallTime`
   - `app.lastUpdateTime`
   - `app.targetSdk`
   - `app.minSdk`
   - `app.processName`
   - `app.isDebuggable`

4. 网络与运营商
   - `network.type`
   - `network.isConnected`
   - `network.isMetered`
   - `network.carrier`
   - `network.countryIso`
   - `network.ipSample`
   - `network.transportSummary`
   - `network.roaming`
   - `network.simStateSummary`

5. 屏幕与方向
   - `screen.orientation`
   - `screen.widthPx`
   - `screen.heightPx`
   - `screen.density`
   - `screen.densityDpi`
   - `screen.refreshRate`
   - `screen.rotation`
   - `screen.fontScale`
   - `screen.nightMode`

6. 时间与地区
   - `time.currentTimeMillis`
   - `time.elapsedRealtime`
   - `time.timezoneId`
   - `time.offsetSummary`
   - `time.locale`
   - `time.dateFormatMode`
   - `time.calendarSummary`
   - `system.is24HourFormat`

7. 页面 / 应用上下文
   - `context.packageName`
   - `context.activityName`
   - `context.isForeground`
   - `context.lifecycleStateSummary`
   - `context.windowFocus`
   - `context.taskIdSummary`
   - `context.appTaskStateSummary`
   - `context.screenOn`
   - `context.lockedStateSummary`

8. 输入 / 输入法 / 输入上下文
   - `input.hasFocusView`
   - `input.inputMethodSummary`
   - `input.editorInfoSummary`
   - `input.selectionSummary`
   - `input.textLengthSummary`
   - `input.clipboardPossibleRelation`

9. 传感器 / 硬件状态摘要
   - `sensor.hasAccelerometer`
   - `sensor.hasGyroscope`
   - `sensor.hasMagneticField`
   - `sensor.sensorCount`
   - `sensor.availableSensorNamesSummary`
   - `sensor.hardwareSummary`

10. 电池与电源状态
   - `battery.level`
   - `battery.status`
   - `battery.charging`
   - `battery.temperatureSummary`
   - `battery.healthSummary`
   - `power.saveMode`
   - `power.interactive`

11. 存储与内存摘要
   - `memory.totalMemSummary`
   - `memory.lowMemory`
   - `storage.internalAvailableSummary`
   - `storage.internalTotalSummary`
   - `storage.externalMountedSummary`

12. 系统设置摘要
   - `settings.screenBrightnessSummary`
   - `settings.autoRotateEnabled`
   - `settings.animatorDurationScaleSummary`
   - `settings.accessibilityEnabledSummary`
   - `settings.developmentSettingsSummary`

13. 自动化控制 / 风险线索
   - `automation.accessibilityEnabled`
   - `automation.accessibilityServiceCount`
   - `automation.accessibilityServicesSummary`
   - `automation.enabledAccessibilityServicesRaw`
   - `automation.touchExplorationEnabled`
   - `automation.overlayPermissionGranted`
   - `automation.overlaySummary`
   - `automation.showTouchesEnabled`
   - `automation.pointerLocationEnabled`
   - `automation.adbEnabledSummary`
   - `automation.screenReaderLikely`
   - `automation.controlRiskSummary`
   - `automation.pressureDataSupportSummary`（当前标记为未接入）
   - `automation.touchTraceSupportSummary`（当前标记为未接入）

## 如何搜索字段并执行

1. 在首页输入实验名称（可选）
2. 使用 `字段搜索`
   - 可搜中文，如“剪贴板”“方向”“网络”“品牌”
   - 可搜原始 key，如 `device.brand`
   - 可搜关键词，如 `timezone`、`sim`
3. 在 `可选字段` 区勾选要验证的字段
4. 已选中的字段会出现在 `已选字段` 区
5. 在已选字段上点击“设为重点”，即可进入结果页的 `重点字段`
6. 进入首页后会自动完成基础环境准备；只有失败时才需要点“重试基础环境准备”
7. 点击 `执行测试`
8. 到 `测试结果` 页查看：
   - 最新结果（完整）
   - 最近历史（轻量对比）
   - 重点字段
   - 按能力查看
   - 原始结果

## 如何保存实验模板

1. 先选好字段
2. 如有需要，再展开 `附加条件（高级）` 设置延迟、重复和附加条件
3. 展开 `实验模板`
4. 点击 `保存为实验模板`
5. 后续可直接在最近模板列表里点 `加载`

模板会保存：

- 实验名称
- 已选字段
- 重点字段
- 执行参数（延迟、重复、间隔）
- 附加条件
- 输入与场景上下文

## 结果页怎么看

结果页现在按 5 个层次展示：

1. `最新结果`
   - 保留完整展示

2. `最近历史`
   - 保留最近 5 次轻量摘要
   - 默认会展示更多重点字段，方便直接横向比较
   - 如果重点字段较多，点击 `展开` 可查看更多重点字段和更详细摘要

3. `结果摘要`
   - 实验名称
   - 执行时间
   - 已选字段数
   - 成功字段数
   - 异常字段数
   - 简要状态总结

4. `重点字段`
   - 优先看你标记过的字段
   - 会明确显示：
     - 正常值
     - 缺失
     - 空值
     - 错误
     - 需要权限
     - 不可用

5. `按能力查看`
   - 按“剪贴板 / 设备与系统 / 网络与运营商”等分组展示结果

6. `原始结果`
   - 格式化 JSON
   - 支持复制
   - 支持折叠 / 展开

7. `风险评分`
   - 风险分
   - 自动化概率
   - 风险等级
   - reasons（业务解释）
   - signalDetails（技术细节，可展开）

8. `对账调试`
   - 只用于排查“过程里发生了，但详细上报数据里没体现”的问题
   - 会同时展示 4 层：
     - `recorder`
       - 原始事件计数
     - `snapshot`
       - 提交测试时页面会话读取到的窗口值
     - `result`
       - 写入 `ExperimentResult` 的字段结果
     - `payload`
       - 最终进入详细上报数据 / 原始结果的字段结果
   - 如果某个字段显示 `未纳入本轮字段配置`，说明这次没有在测试配置里勾选它，所以不会进入字段结果和上报数据

## recorder / snapshot / result / payload 的关系

详细上报数据不是直接从页面控件取值，而是走这条链路：

1. `InteractionSignalRecorder`
   - 记录触摸、点击、按键、文本变化等原始事件

2. `PageSessionRecorder`
   - 在当前页面会话窗口内汇总这些事件，并在提交时产出会话快照

3. `ExperimentResult`
   - 根据本轮测试配置，把已选字段从快照和环境采集层映射成字段结果

4. `upload payload / 原始结果`
   - 由 `ExperimentResult` 再序列化出来，作为详细上报数据展示

如果 recorder 或 snapshot 层已经有值，但 result / payload 层没有值，优先查看结果页的 `对账调试` 区，确认是：

- recorder 没记上
- snapshot 没取到
- 这次没勾选该字段
- 结果映射没带上

## 端侧页面会话风险评分器

当前版本在页面会话提交时，会基于本轮会话内的端侧特征计算一套轻量规则分：

- `score`
  - 0 到 100 的规则总分，分值越高表示当前页面会话中的自动化 / 风控异常组合越多
- `probability`
  - 把规则总分通过平滑映射得到的自动化概率，用于让风险输出更容易阅读
- `riskLevel`
  - 当前分三档：
    - `low`
    - `medium`
    - `high`

当前评分器为什么先用规则分，而不是模型分：

- 端上先需要可解释、可调、可回归
- 当前主要服务于短期目标：
  - 群控
  - 外挂插件
  - 自动点击
  - 辅助功能类自动化
- 规则分更适合快速真机验证，不依赖复杂模型、服务端图谱或 uplift 逻辑

`reasons` 和 `signalDetails` 的区别：

- `reasons`
  - 面向业务或审核的一级解释
  - 例如：`存在无触摸输入`、`输入来源以程序写入为主`
- `signalDetails`
  - 面向技术排查的信号明细
  - 例如：`causality.inputWithoutTouch = true`
- 例如：`input.sourceTypeSummary = setText=3, typing=0`

风险评分器中的权重和阈值现在已经配置化，默认配置位于：

- `app/src/main/java/com/example/sdkcollectorlab/data/EdgeRiskScoringConfig.kt`

当前可配置项包括：

- `Integrity / Cause / Input / Automation / Cost` 权重
- `riskLevel` 阈值
- `probability` 映射曲线参数
- 一级 `reasons` 模板

这意味着后续如果只是想微调风险分行为，优先改配置层，不需要改评分主流程。

首页为什么要把初始化放在前部：

- 很多测试依赖 SDK 初始化
- 把初始化入口前置，用户进入首页后就能先确认：
  - 是否已初始化
  - 是否初始化中
  - 是否初始化失败
- 这样可以减少“执行时才发现没初始化”的误判

## PageSessionRecorder 设计目的

`PageSessionRecorder` 是关键页面会话采集器。

它的目标不是全局一直采，而是支持“关键页面在关键按钮提交时统一汇总”：

- 进入页面时开始会话
- 页面内持续记录事件
- 点击关键按钮时结束会话并统一汇总

当前已接入：

- 交互实验页

后续接入登录页 / 注册页的最小方式：

1. 进入页面时调用 `beginSession(PageSessionDefinition(...))`
2. 页面内输入、点击、焦点变化继续走现有记录方法
3. 点击 `登录 / 注册` 按钮时调用 `completeSession()`

这样不需要重做采集模型，只需要把关键页面接到现有页面会话抽象上。

## 本轮新增的 6 个业务导向分类

本轮不再泛化补普通系统信息，而是围绕短期风控目标补齐以下分类：

1. `完整性 / 环境改造`
   - 例如：`debug.adbEnabled`、`integrity.root.suExists`、`integrity.hook.xposedPkgHit`
2. `辅助功能 / 自动化`
   - 例如：`accessibility.enabled`、`accessibility.enabledServicePkgs`、`automation.accessibilityActionCount`
3. `交互因果链`
   - 例如：`click.hasTouchBeforeClick`、`causality.clickWithoutTouch`、`causality.touchFocusInputClickChainComplete`
4. `输入行为`
   - 例如：`input.sourceType`、`input.pasteCount`、`input.setTextCount`、`input.rhythmVariance`
5. `覆盖层 / 外挂窗口`
   - 例如：`overlay.systemAlertWindowGranted`、`overlay.hasObscuredTouch`、`window.screenCaptureRiskHint`
6. `成本画像`
   - 例如：`deviceSecurity.hasLockScreen`、`deviceSecurity.biometricEnrolledSummary`、`usage.longOnlineFlag`

## 静态快照字段 vs 事件化字段

当前字段目录里，采集方式会直接标为：

- `静态快照`
  - 例如：`debug.adbEnabled`、`accessibility.enabledServiceCount`、`overlay.systemAlertWindowGranted`
- `事件化采集`
  - 例如：`causality.clickWithoutTouch`、`touch.pathLength`、`input.sourceType`、`input.pasteCount`

事件化字段不是瞬时系统读取，而是依赖 App 当前实验窗口内记录到的触摸、焦点、文本写入、点击等事件。

## 事件化字段的汇总方式

当前事件化字段统一使用 4 类汇总口径：

- `LAST`
  - 取本轮实验窗口内最近一次相关事件的值
  - 例如：`touch.lastDownTs`、`click.clickTs`
- `ANY`
  - 本轮实验窗口内只要发生过一次，就算命中
  - 例如：`causality.clickWithoutTouch`、`input.clipboardRelatedWrite`
- `COUNT`
  - 本轮实验窗口内累计发生次数
  - 例如：`input.setTextCount`、`input.pasteCount`、`automation.accessibilityWriteCount`
- `STATS`
  - 对本轮实验窗口内样本做统计摘要
  - 例如：`input.avgInterKeyGapMs`、`causality.sameCoordClickRate`、`causality.uiPathStabilitySummary`

之所以不是所有字段都看同一种口径，是因为字段语义不同：

- 有些字段天然是在看“最近一次”
- 有些字段更关心“本轮有没有发生过”
- 有些字段需要看“累计次数”
- 有些字段只能在一批样本上做统计

结果页里，事件化字段会额外显示：

- 判定对象
- 判定时机
- 统计窗口
- 汇总方式
- 样本数（如果当前字段适用）

如果当前实验窗口内没有足够样本，会明确显示：

- `当前无事件样本`
- `未触发相关交互`
- `统计窗口为空`
- `样本不足`

## 如何触发自动点击 / 无障碍 / 粘贴 / setText 相关字段

建议按下面方式在真机上验证：

1. `辅助功能 / 自动化`
   - 打开或关闭系统辅助功能服务
   - 回到 App 搜索 `辅助功能`、`无障碍`
   - 执行后观察服务数量、包名、摘要

2. `自动点击 / 无触摸点击`
   - 勾选：
     - `click.hasTouchBeforeClick`
     - `causality.clickWithoutTouch`
     - `automation.accessibilityActionCount`
   - 正常手点页面元素再执行一次
   - 如用自动化方式触发点击，再执行一次对比

3. `粘贴 / setText / 程序写入`
   - 展开首页 `附加条件（高级）`
   - 在 `输入文本` 里分别做：
     - 手工逐字输入
     - 粘贴一段文本
     - 通过自动化或程序方式整段写入
   - 勾选：
     - `input.sourceType`
     - `input.pasteCount`
     - `input.setTextCount`
     - `input.clipboardRelatedWrite`

4. `交互因果链`
   - 勾选：
     - `focus.focusChangeBeforeInput`
     - `input.inputAfterFocusGapMs`
     - `causality.touchFocusInputClickChainComplete`
   - 先点击输入框，再输入，再点击执行，观察链路是否完整

## 当前仍受平台限制或实现限制的字段

- `integrity.attestation.*`
  - 当前版本未接入完整性证明能力，只会明确返回“未接入/不可用”
- `window.mediaProjectionActiveHint`
  - 当前版本未接入真实录屏会话检测，只提供受限说明
- `input.selectionJumpCount`
  - 当前版本未跟踪 TextField 的 selection 事件，会明确显示未跟踪
- 某些事件化字段在当前实验窗口内如果没有足够样本，会明确显示：
  - `当前无事件样本`
  - `未触发相关交互`
  - `统计窗口为空`

## 剪贴板时间字段说明

当前目录中与剪贴板时间相关的字段包括：

- `clipboard.timestamp`
- `clipboard.lastWriteTime`
- `clipboard.copyTime`

它们的目标都是表达“当前剪贴板内容最近一次写入/复制时间”。

当前实现说明：

- Android 官方 Clipboard API 没有公开稳定的写入时间字段
- 因此当前版本不会伪造一个时间值
- 执行时会明确返回：
  - `不可用`
  - 原因：`Android Clipboard API 未公开剪贴板写入时间，当前版本无法稳定获取`

这意味着你在结果页和历史摘要里看到这个字段时，可以明确判断：

- 不是“没采到”
- 也不是“逻辑错误”
- 而是“平台限制，当前无法稳定读取”

## 导出结果与文件位置

导出后，App 会明确显示：

- 文件名
- 完整路径
- 导出时间
- 最近一次导出记录

导出文件使用更容易在手机文件管理器中定位的 app-specific Download 目录，默认保存在：

```text
Android/data/com.example.sdkcollectorlab/files/Download/
```

常见完整路径示例：

```text
/storage/emulated/0/Android/data/com.example.sdkcollectorlab/files/Download/sdk-collector-lab-20260417-101530.json
```

### 手机上如何找到导出文件

Android 11 及以上：

1. 先在 App 内记下完整路径和文件名
2. 打开“文件”或“文件管理”
3. 尝试进入：
   - `Android/data/com.example.sdkcollectorlab/files/Download/`
4. 如果厂商文件管理器隐藏了 `Android/data`
   - 尝试直接搜索文件名
   - 或连接电脑查看

Android 10 及以下：

1. 打开文件管理器
2. 进入内部存储
3. 找到：
   - `Android/data/com.example.sdkcollectorlab/files/Download/`

### 无 adb 环境时如何验证导出文件存在

1. 在 App 中执行导出
2. 记下页面显示的：
   - 文件名
   - 完整路径
   - 导出状态
3. 打开手机文件管理器
4. 搜索文件名，或按路径进入对应目录
5. 确认文件实际存在

如果导出失败：

1. 先看结果页 `导出结果` 区里的状态
2. 页面会直接显示：
   - 导出中
   - 导出成功
   - 导出失败
3. 导出失败原因会跟在状态后面显示

## 字段受限说明

并不是所有字段在所有设备、权限和前后台状态下都保证可读。首页每个字段都会显示基础条件提示。

常见限制包括：

- `需要前台`
  - 如 `context.activityName`、`context.windowFocus`、部分输入上下文字段
- `需要权限`
  - 如 `network.carrier`、`network.roaming`、`network.simStateSummary`
- `系统能力已接入但当前仍为摘要级`
  - 如自动化控制 / 风险线索中的辅助功能、悬浮窗、ADB、触摸显示开关
- `系统版本限制`
  - 某些设置或显示字段在低版本系统上不可用
- `未支持 / 未实现`
  - 例如 `clipboard.timestamp`、`automation.pressureDataSupportSummary`、`automation.touchTraceSupportSummary`

结果页会把这些限制明确显示成：

- 缺失
- 空值
- 错误
- 需要权限
- 不可用

## 测试配置页与交互实验页职责

`测试配置` 页现在只负责真正有价值的配置能力：

- 字段搜索
- 字段选择
- 实验模板保存 / 加载
- 附加条件（高级）

原先显式展示的“基础环境准备 / 设备环境检测”模块已经删除或隐藏，原因是：

- 它更多是底层准备动作，不适合作为用户主交互
- 对测试同学的直接帮助较弱
- 容易让首页承担执行和过程状态职责

如果底层仍需要这一步，会在后台静默完成，但不会让首页承担执行、日志或结果查看职责。

同时请注意日志边界：

- 首页 `测试配置` 不产生日志
- 首页上的字段搜索、字段选择、模板配置、状态变化都不产生日志
- 只有在 `交互实验` 页里点击 `提交测试`，才会生成正式测试日志和测试结果记录

在 `交互实验` 页里的 `测试模板` 区也遵循同样规则：

- 模板区属于控制层，不进入汇总
- 模板卡片点击、模板切换、模板说明展开/收起都不进入统计
- 只有模板真正作用到目标区之后产生的真实行为，才进入统计
  - 例如 `setText / paste / 焦点跳转 / 目标点击 / 滑动轨迹`

## 交互实验页三个实验区

- 输入区
  - 采输入框文本变化、焦点变化、paste、setText、无触摸写入
- 点击区
  - 采目标点击按钮和目标点击区域里的触摸/点击
- 滑动区
  - 采滑动区里的 down / move / up、轨迹点数、路径长度、速度摘要

touch 范围不是“整页所有 touch”。当前主要采：

- 输入区相关触摸
- 点击区目标触摸
- 滑动区轨迹

## 模拟工具栏与悬浮本轮记录

模拟工具栏按实验区分组：

- 输入类：蓝色
- 点击类：橙色
- 滑动类：绿色

有组合价值的测试模板已经合并进工具栏，并保持和其他模拟工具一致的外观与“影响”提示：

- `输入写入模板`
- `固定点击模板`

如果某个模板只是重复点几次单工具，没有额外场景价值，就不会单独保留。例如滑动模板已删除。

每个模拟按钮右侧可以点 `影响`，查看：

- 这个按钮模拟什么
- 作用到哪个实验区
- 主要影响哪些字段
- 主要影响哪些评分子分

“本轮记录”现在改成更轻量的悬浮状态条，方便在不滚到底部的情况下查看：

- 当前活跃实验区
- sceneTag
- touch / click / input 计数
- 当前推断的输入来源
- 最近活跃时间

这个悬浮状态条本身属于控制层，不进入采集窗口，也不会参与字段统计和风险评分。

提交测试 / 重置本轮仍保留在页尾，原因是：

- 它们只负责结束会话和清空窗口
- 不参与字段统计
- 不参与风险评分
- 放在页尾更不容易和“目标区行为”混淆

## 静态字段与事件字段

当前项目明确区分两类字段：

- 静态字段
  - 例如 `adb`、`isDebuggerConnected`、`accessibility.enabled`、`root/hook/virtualization`、锁屏安全、覆盖层权限
- 事件字段
  - 例如 `touch.*`、`click.*`、`input.*`、`causality.*`、`automation.*`

两类字段的“无值原因”文案不同：

- 静态字段
  - 优先使用：
    - `已读取为 true / false`
    - `平台限制`
    - `未实现`
    - `权限受限`
    - `检测失败`
    - `不适用`
- 事件字段
  - 可以使用：
    - `当前无事件样本`
    - `未触发相关交互`
    - `样本不足`
    - `统计窗口为空`

这样可以避免把静态环境字段误解成“交互没触发”。

## 测试结果页如何查看

现在“测试结果”页只围绕最近一次 `交互实验 -> 提交测试` 的正式结果来组织，不再要求先翻历史。

结果页按 3 个主区块查看：

- `本轮测试整体结果`
  - 先看风险等级 / 风险分 / 自动化概率
  - 再看 experimentName、sceneTag、测试时间
  - 再看最近一次输入来源、本轮输入分布、是否记录到滑动 / 点击、是否出现无触摸输入
  - 最后看 3~5 条主要 reasons
- `群控 / 自动化相关指标命中详情`
  - 按评分维度展示：
    - `Integrity`
    - `Cause`
    - `Input`
    - `Automation`
    - `Cost`
  - 每个维度下看：
    - 子分
    - 一行命中摘要
    - 展开后再看：
      - 具体打分明细
      - 命中的关键信号
      - 组合加分
      - 未参与评分的重要信号
- `采集字段详情`
  - 按业务分组查看字段，而不是把所有字段混成一堆：
    - `群控关键字段`
    - `输入行为字段`
    - `交互链字段`
    - `自动化字段`
    - `环境字段`
    - `其他字段`
  - 静态字段和事件字段仍然继续区分
  - 字段主显示名优先用中文，raw key 作为副标题小字展示
  - 每个字段组支持折叠 / 展开
  - 默认只保留真正的字段分组展示，不再混入关联日志、对账调试、独立风险评分块等调试块

这样组织的原因是：

- 区块 1：先回答“这轮像不像群控 / 自动化”
- 区块 2：再回答“到底是哪一类打分维度拉高了”
- 区块 3：最后再回答“具体是哪些字段支撑这个判断”

## 原始上报如何快捷复制

原始上报入口现在位于 `测试结果` 页的第 4 个模块 `原始上报` 中，便于和这轮结论、维度命中、字段详情联动查看。

这个模块支持：

- 查看最近一次交互实验提交对应的原始上报 JSON（仅保留本轮实际采集到的 key / value）
- 复制最近一次交互实验提交对应的原始上报 JSON（仅保留本轮实际采集到的 key / value）

这里的原始上报始终指：

- 最近一次 `交互实验 -> 提交测试` 生成的正式结果

不是首页配置状态，也不是未提交会话。

## 本地环境要求

- JDK: `17`
- Android Studio: 建议较新的稳定版
- Android SDK:
  - `compileSdk = 35`
  - `targetSdk = 35`
  - `minSdk = 24`

## 本地构建与测试

执行单元测试：

```bash
./gradlew test
```

构建 Debug APK：

```bash
./gradlew assembleDebug
```

APK 输出路径：

```text
app/build/outputs/apk/debug/app-debug.apk
```

绝对路径示例：

```text
/Users/pengcheng/SDKCollectorLab/app/build/outputs/apk/debug/app-debug.apk
```

## 安装到 Android 手机

ADB 安装：

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

无 `adb` 环境时：

1. 把 `app-debug.apk` 传到手机
2. 在手机文件管理器里找到它
3. 点击安装
4. 如被系统拦截，则允许当前来源安装应用

## 当前边界

- 当前默认仍接的是 `FakeSdkCollector`，主要用于保留初始化链路和 SDK 壳层验证
- 主执行路径已改为“字段选择执行”，后续多数常见系统读取测试不再需要加新按钮或改代码
- 极少数更深、更敏感或受权限限制强的场景，未来仍可能继续补字段或补约束说明
