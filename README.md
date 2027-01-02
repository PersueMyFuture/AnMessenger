# AnMessenger（Telegram Android 自用构建分支）

本仓库是 [Telegram Android 官方源码](https://github.com/DrKLO/Telegram) 的构建分支，应用名为 **AnMessenger**（debug 包为 **AnMsgDebug**），在官方源码基础上集成了一批自用增强：扫码登录、代理列表分组、聊天文件夹/背景/通知调整、Stories 手势与播放控制、媒体查看器增强等（见下文各节）。

- 所有产物使用仓库内的 `TMessagesProj/config/release.keystore` 签名
- 构建在 GitHub Actions 中进行，每次 push 自动触发
- 三个包名各自独立编译（独立 job，互不等待），构建完成后统一发布到 Releases

> 本仓库产物仅供学习、调试与兼容性测试使用，不是 Telegram 官方发行版。

## 三个包名与用途

| 文件 | 包名 | 用途 |
| --- | --- | --- |
| `AnMessenger-{version}-build{build}-arm64.apk` | `An.Messenger` | normal 包（standalone 构建），走官方 FCM 推送通道，适合日常使用 |
| `AnMessenger-{version}-build{build}-arm64-web.apk` | `org.telegram.messenger.web` | web 包（standalone 构建），不依赖 GMS 也能独立运行，用于 Web 客户端相关测试 |
| `AnMsgDebug-{version}-build{build}-arm64-DEBUG-unsigned.apk` | `org.telegram.messenger.debug` | debug 包（standalone 构建），使用官方 Pc 端登录 API，带 AnMsgDebug 全局水印；**未签名**，需自行 `apksigner sign`。如遇登录问题可参照 [opentele API 说明](https://deepwiki.com/thedemons/opentele/2.4-api-system#1) 自行修改 api_id/api_hash |

三者可以同时安装在同一台设备上，互不覆盖。

## 构建配置

- 签名固定为仓库内 `release.keystore`，三个包共用
- ABI 固定为 `arm64-v8a`

## AnMsgDebug 包的登录 API

`AnMsgDebug` 与 `.web` 是同一套 standalone 构建，仅登录 API 不同（使用官方 Pc 端登录 API，可绕过官方付费短信登录限制，验证码会发送到其他已登录的 app）。

**如遇登录问题可参照 https://deepwiki.com/thedemons/opentele/2.4-api-system#1 自行修改 api_id/api_hash。**

## 扫码登录（QR Login）

三个包都在登录页新增了二维码登录，入口是手机号输入页下方的 **Log in with QR code**：

- 二维码登录：在另一部已登录的 Telegram 里打开「设置 → 设备 → 关联桌面设备」，扫描本机二维码即可登录；账号开启二步验证时会接着弹出密码页，校验通过后完成登录
- 反向扫码：登录页的「Scan QR code」可打开摄像头，扫描其他设备展示的 `tg://login?token=...` 二维码来完成登录
- 本地相册：扫码界面支持从相册选图识别二维码（相册按钮），方便导入截图；已登录账号在「设备 → 关联桌面设备」的扫码页同样支持相册选图
- 二维码每 30 秒过期，界面在到期前 5 秒才重绘，避免扫到临期码；同时以 4 秒间隔轻量轮询登录状态，扫码确认后能快速进入下一步

实现要点（`TMessagesProj/src/main/java/org/telegram/ui/`）：

- `QRLoginSheet.java`：二维码登录的底部弹层，使用 `auth.exportLoginToken` 生成 `tg://login?token=` 二维码，`auth.importLoginToken` 处理扫码结果
- 收到 `auth.loginTokenMigrateTo` 后调用 `setDefaultDatacenterId` 切换默认 DC，保证后续的二步验证 `account.getPassword` / `auth.checkPassword` 在同一 DC 上完成
- 收到 `SESSION_PASSWORD_NEEDED` 时读取 `account.getPassword`，把 `TL_account.Password` 序列化后交给现有密码页（`LoginActivity.openPasswordPage`），复用官方 SRP 校验流程
- `auth.loginTokenSuccess` 直接把 `auth.authorization` 交给 `LoginActivity.onAuthSuccess`，与手机号登录走同一条落库/初始化路径
- `SessionsActivity.java` 的设备扫码入口改为带相册按钮

## 代理列表（分组 / 全选 / 剪贴板导入）

「设置 → 数据和存储 → 代理」列表做了改造：

- **IPv6 开关**挪到顶部「使用代理」开关下方，勾选后优先使用 IPv6 连接，失败自动回退 IPv4
- **分组依据**：列表顶部「Group By」下拉菜单可选「不分组（默认）/ 按最近连接时间 / 按可用性 / 按导入时间」
  - 不分组时按最近连接时间倒序平铺
  - 最近连接时间与导入时间：三天内 / 一周内 / 一月内 / 超过一月 / 从未
  - 可用性：优（延迟 < 200ms）/ 良（200–500ms）/ 差（> 500ms）/ 不可用
  - 选定分组依据后会展示该依据下全部组名（含空组），组名右侧显示条目数
- 每个分组标题右侧有 **Select all**，一键选中/取消整组；点标题折叠/展开该组，长按标题也能全选；折叠状态会持久化，刷新或重进列表不丢
- 列表顶部「添加代理」「Import from clipboard」紧跟在「自动切换代理」下方
- 顶栏右侧菜单新增 **刷新**：重新检测所有代理的可用性与延迟
- **双击顶栏标题**回到列表顶部
- **同一地址多个密钥**合并为一组：点击条目弹出密钥选择，选中后立即连接；条目右侧菜单支持编辑参数、复制 `tg://`、分享 `https://t.me` 链接、直接加入当前列表
- **已连接代理优先**：列表最前面固定显示当前已连接的代理，其余按分组依据排序
~~- **自动切换代理只切 HTTP**：socks5 / MTProto 代理不参与自动切换~~
- 底部新增 **Import from clipboard**：读取剪贴板里的代理并批量导入，支持
  - `tg://proxy?...` / `tg://socks?...` / `tg://webproxy?...`
  - `https://t.me/proxy?...`（也支持 `telegram.me`、`telegram.dog`，缺 `https://` 会自动补齐）
  - 纯文本 `server:port:secret`
  - 多行、逗号/分号/空格分隔都可以，自动去重
- 分组下拉按钮做了样式统一：半透明底色 + 展开箭头，跟随主题强调色

实现要点：

- `TMessagesProj/src/main/java/org/telegram/ui/ProxyListActivity.java`：`buildProxyRows()` 负责分组与排序、`ProxyGroupCell` 是分组标题单元格、`ProxyGroupSpinnerCell` 是分组下拉、`importProxiesFromClipboard()` / `parseProxyFromText()` 处理批量导入
- `TMessagesProj/src/main/java/org/telegram/messenger/SharedConfig.java`：`ProxyInfo` 新增 `importTime` / `lastConnectedTime`，代理列表存储 schema 升到 v4（旧数据按「从未」处理）；分组折叠状态与分组依据分别存在 `proxy_collapsed_groups`、`proxy_group_mode`

## 会话与聊天

- **隐藏「全部对话」标签**：「设置 → 聊天设置 → 文件夹」新增开关，开启后标签栏只隐藏「全部对话」，默认顺延显示下一个文件夹；**长按顶部 Telegram 标题**可临时显示「全部对话」并跳过去，手动切到其他文件夹后自动收起
- **保存聊天背景到相册**：聊天窗口右上角菜单 →「保存背景到相册」，优先保存自定义背景的原始图片，没有原图时保存当前渲染结果；保存后通知相册刷新
- **频道 ↔ 讨论群互跳**：频道资料页菜单「查看讨论组」跳到关联群，群资料页菜单「查看频道」跳到关联频道
- **忽略私聊倒计时自毁**：接收私聊（含 secret chat）时自动把对方的 TTL 置 0，避免消息到期消失
- **通知统一**：除已设为静音的会话外，其余通知统一使用系统默认提示音，并强制高优先级（悬浮横幅 + 锁屏可见）
- **本地缓存自动清理默认「从不」**：私聊/群组/频道/动态四类缓存保留期默认都改成「从不」
- **搜索结果直接发消息**：~~搜索出聊天后可直接在搜索框输入并发送，发送后停留在聊天列表~~；从搜索结果进入的聊天，返回时回到聊天列表而不是搜索页
- **频道 ↔ 讨论组直达**：频道资料页「进入讨论组」、群资料页「查看频道」直接切换，不再只弹提示
- ~~**退群 / 删除频道保留消息**：群、频道菜单新增「保留消息退出」「保留消息删除」，可选只移除会话并清空本地消息~~
- ~~**悬浮工具栏**：聊天菜单可把输入框上方工具栏切换为悬浮样式~~
- **保存备注**：联系人资料页可保存备注（昵称/姓名/电话）并在聊天中生效
- ~~**标签未读计数**：底部聊天标签（含全部/文件夹）显示未读数，红点与数字随已读实时刷新~~

## Stories 预览器（Posts）

- **视频 / 动图**：底部显示可拖动的进度条；中间显示播放/暂停按钮；**双击播放/暂停**；播放结束后停在当前 story，不自动跳下一个（再点播放从头重播）
- **图片**：不自动翻页；左右滑切换同一条 story 的下一张子图，边界处才切到下一条 story
- **缩放**：双击放大 / 再次双击还原；双指缩放连续（第二次缩放从当前比例继续，锚定手指中点不漂移）；放大后单指可平移，平移有边界，到边界继续用力划动会切到上/下一个
- **界面显隐**：单击任意位置（含放大状态）显示/隐藏界面；隐藏后不会再误点到下层的按钮；右上角菜单也提供「显示/隐藏界面」
- **横屏**：支持横屏展示
- **修复**：图片不再被误判为视频（之前图片会显示视频进度条/播放按钮）

实现要点：`TMessagesProj/src/main/java/org/telegram/ui/Stories/StoryViewer.java`（触摸分流、进度条、中心按钮）、`PeerStoriesView.java`（UI 显隐、双击缩放、子图切换）、`PinchToZoomHelper.java`（双指缩放锚点、平移边界、`persistZoom`）

## 登录页与系统设置

- 登录页手机号输入下方新增 **API ID / API Hash** 入口：可临时切到自定义 api_id/api_hash（弹窗带「参考 Api」链接），保存后自动重启生效，也可一键恢复默认
- 省电设置里的 **液态玻璃** 开关不再受 Android 版本 / 设备性能等级限制，强制显示

## 存储缓存与快速滚动条

- 「设置 → 数据与存储 → 存储使用情况」：按月分组（折叠/展开、吸顶标题、全选、已选数量）；支持图片/视频筛选（全部缓存或指定对话）；分页加载更多
- 缓存文件显示发布时间（可切换发送时间/下载时间），支持按时间、按大小排序；本地缓存清理保留期与自动清理时间均可自由设置
- **快速滚动条**：聊天列表、聊天记录、缓存文件列表均支持拖动时显示浏览日期气泡；滑块为固定尺寸长方形，带描边；仅按住滑块时拖动，点击轨道空白不跳转；页面静止时自动隐藏且不接收触摸，滚动时显示

## 媒体查看器（图片 / 视频 / GIF）

- **视频默认画质**：「设置 → 其他功能」可设置视频预览/下载的默认画质，并在视频查看器官网画质菜单中按默认值选择
- **实时字幕双语翻译**：视频即时字幕可在原文下方显示当前翻译目标语言的译文（使用「翻译为」设置的目标语言）
- 缓存媒体列表的媒体查看器复用消息查看器的菜单与转发逻辑，可直接从缓存文件跳回原消息、转发或分享

视频播放器：
- 倍速播放：左下角「倍速」按钮弹出紧凑倍速面板（0.5x/1x/1.25x/1.5x/2x），菜单常驻不自动消失，当前档位打勾；速度按钮与旋转锁定按钮间距自适应
- 进度预览：底部进度条拖动/点击跳转，预览帧按 5 秒取整；未缓存完的视频也能用下载中的缓存文件生成预览；预览窗与视频同向时放大 1.5 倍，居中显示
- 拖动/手势调节进度时冻结播放进度刷新，时间与进度条显示目标位置，避免抖动；提示文字（进度跳转、音量、亮度）按视频区域自适应定位
- 拖动/手势进度提示时间格式：超过 1 小时显示 `hh:mm:ss`，否则显示 `mm:ss`；倍速面板常驻，档位 0.5x/1x/1.25x/1.5x/2x
- 进度条右侧按当前时间文字宽度留白，不再与 `当前 / 总时长` 重叠
- 播放按钮与计数胶囊按整屏/容器宽度居中；切换到上/下一个的按钮与图片查看器箭头同位置、垂直居中，横屏按挖孔安全区避让摄像头
- 左下角「锁定旋转」按钮；加载转圈按全宽居中，转圈旁显示网速（无底图）
- 退出播放器时恢复~~进入前的亮度~~/自动亮度设置
- 单击暂停/继续、双击切换；音量/亮度手势提示随视频区域自适应

图片查看器：
- 图片左右两侧箭头切换上下张（首次打开延迟刷新，隐藏界面时同步隐藏）
- 双击缩放、双指缩放与平移；缩放状态单击隐藏/显示界面
- ~~图片圆角与气泡圆角同步（`bubbleRadius`）~~
- 菜单「锁定屏幕方向」持久化

GIF：
- 「其他功能」中可切换 GIF 视频播放（默认开）：GIF 以视频形式播放，~~带进度条/时间、拖动跳转、倍速~~、锁定旋转、循环静音

## 其他功能（设置 → 其他功能）

新增独立设置页，入口在设置主列表「其他功能」：

- **免打扰时段**：设定开始/结束时间（跨天自动处理），可选择
  - 静默通知：时段内通知按时推送，但没有声音与震动
  - 延迟推送：时段内不推送，结束后汇总为一条通知
- **手动免打扰**：一键进入免打扰，不受时段限制；聊天列表标签栏横幅会显示「已打开免打扰模式」及当前接收逻辑，点击横幅跳回本页
- **消息定时提醒**：开关默认开启；弹出任意消息菜单 →「定时提醒」→ 选日期与时间，到点弹通知，点击通知直接跳转到该消息
- **传输速度显示**：在文件气泡、下载列表、视频播放器日期旁显示当前上传/下载速度
- **Stories 触控增强**：双指缩放释放后保持缩放、视频双击暂停/继续、双击放大
- **显示已读时间**：在已发送消息的气泡时间后显示本机收到已读回执的大致时间（服务端不提供精确阅读时间；仅记录开启后收到的回执，已读勾优先按会话/话题 `read_outbox_max_id` 显示）
- **GIF 视频播放**：GIF 以视频形式播放（~~进度条/拖动/倍速/循环/静音/锁定旋转）~~，默认开
- **按主题自适应**：无文件夹时免打扰横幅加粗；有文件夹时标签栏横幅同步显示免打扰状态
- **按账号独立**：免打扰时段、手动免打扰、白名单、速度显示、Stories 触控等开关按账号保存，多账号互不影响
- **图库方向锁定**：图片查看器菜单新增「锁定屏幕方向」，图标为 `wallet_comment_locked`，锁定状态持久化，下次打开图库自动套用
- **头部封面与简介链接**：资料页/聊天页菜单可把任意图片设为头像或封面；简介里的链接可直接打开
- ~~**简易设置**：设置页新增「简易设置」，可选择默认账号、备份/恢复应用设置~~
- **其他功能入口**：Github 源码入口位于其他功能最底部，可直接打开本仓库 GitHub 页面
- **禁用归档列表滑动取消归档**：开关默认关，开启后归档列表仍支持滑动取消归档

聊天列表右上角菜单中的「代理设置」入口现在**始终显示**（不再依赖当前是否已启用代理）。

## 翻译增强

- **繁体中文可翻译**：ML Kit 识别为 `zh` 时按 OpenCC 字典兜底判断繁简并归一化为 `zh-hant` / `zh-cn`，消息菜单、自动翻译按钮与 `BotHelpCell` 使用同一归一化比较，繁体消息可正常显示翻译按钮并翻译为简体
- **不要翻译的语言**：列表显示 `自身名称 (code)`（如 `简体中文 (zh-hans)`）并支持按语言代码搜索；当前软件语言那一项追加 `· 当前软件语言` 标注
- **手动设置软件语言代码**：「设置 → 其他功能 → 显示 → 软件语言代码」，输入代码后调用 `LocaleController.applyLanguage` 应用并重建界面；支持 `zh_cn` / `zh-cn` / `zh_hans` / `zh-hans` / `zh` 等别名映射到简体中文，未加载的代码提示「未找到语言代码」
- **AI 编辑器翻译**：记住上次选择的翻译目标语言；语言列表显示 `名称 (code)` 并支持按代码搜索
- 翻译限制集合按 `zh` / `zh-cn` / `zh-tw` 归一化匹配，移除繁体中文硬编码豁免，尊重用户手动设置

## 首次登录默认预设

首次有已激活账号时弹出一次性确认对话框「默认预设」，内容：

- 消息圆角大小 10（`bubbleRadius`）
- 显示翻译按钮，且简体中文（`zh`/`zh-cn`/`zh-hans`）不翻译；**繁体中文（`zh-tw`/`zh-hant`/`zh-hk`）允许翻译为简体**
- 语言包 `moecn`（`https://t.me/setlanguage/moecn`）
- 主题 `SepiaBlues`（`https://t.me/addtheme/SepiaBlues`）
- 聊天背景 `gMAQ3fjoYVYKAAAANc8RggKbmkg`（模糊 + 动态，`https://t.me/bg/gMAQ3fjoYVYKAAAANc8RggKbmkg?mode=blur+motion`）

点「应用」执行全部预设；点「取消」仅记录已选择（`default_preset_v1_prompted=true`），不做任何修改，之后不再弹出。两个标记（`prompted`/`applied`）存全局 `mainconfig`，只影响首次登录的账号，后续新增账号不会再次弹窗或应用预设。

## 个人资料简介链接

资料页（用户简介、频道/群组简介）中的任意 `http(s)`、`t.me`、`@username` 等链接均可点击跳转，不再限制为会员或 bot（`ProfileActivity` 中 `AboutLinkCell.setTextAndValue(..., true)`）。链接所有者是否为 Premium、当前登录账号是否为 Premium 都不影响。

## 构建与发布

- 触发方式：push 到 `Personal`，或手动 `workflow_dispatch`（`master` / `main` 的提交不会触发构建）
- Actions 中会同时出现三个独立的编译 job：
  - `An.Messenger (standalone)`
  - `org.telegram.messenger.web (standalone)`
  - `org.telegram.messenger.debug (standalone)`
- 三个 job 全部结束后，`Publish GitHub Release` 会把三个 APK 汇总到同一个 Release
- 编译步骤对网络类错误自动等待重试：仅当日志匹配 `Could not GET/POST/resolve/download`、超时、连接重置/拒绝、`UnknownHostException`、DNS 失败、TLS 失败、429/502/503/504、Maven 元数据加载失败等网络错误时才重试；编译错误等非网络错误立即失败
- 重试策略：最多 5 次重试（初始 + 5 次共 6 次尝试），等待时间按 `30s / 60s / 120s / 240s / 300s` 递增（单次封顶 300s），总等待上限约 12.5 分钟；单 job 总超时仍为 180 分钟
- Release 标题为 `AnMessenger {version} #{run_number}`，正文包含构建形态、上游 commit、包名对照表与上游变更列表

## 版本与产物命名

版本号来自 `gradle.properties` 的 `APP_VERSION_NAME`，产物命名规则：

```
AnMessenger-{version}-build{build}-arm64.apk        # An.Messenger
AnMessenger-{version}-build{build}-arm64-web.apk    # org.telegram.messenger.web
AnMsgDebug-{version}-build{build}-arm64-DEBUG-unsigned.apk   # org.telegram.messenger.debug（未签名）
```

## 签名

- keystore：`TMessagesProj/config/release.keystore`
- 密码、alias 通过 GitHub Secrets 注入：
  - `KEYSTORE_BASE64`
  - `RELEASE_STORE_PASSWORD`
  - `RELEASE_KEY_ALIAS`
  - `RELEASE_KEY_PASSWORD`

## 上游

- 上游仓库：<https://github.com/DrKLO/Telegram>
- 构建分支：`Personal`

## 说明

- 所有临时改动只发生在 CI 的 checkout 工作区，提交历史中不包含 API 注入
- Release 包使用官方 FCM 通道；构建时 CI 会把 `google-services.json` 的包名配置适配为 `An.Messenger`、`org.telegram.messenger.debug`、`org.telegram.messenger.web`
- 若用于自己的 Telegram 应用，请先替换为自己的 `api_id` / `api_hash`、签名与 `google-services.json`
