# 客厅影院 · Android TV

基于 LocalVideo 的本地播放能力和 TVBox Android 宿主开发的独立电视应用。源码和电视版安装包由本仓库维护。不需要账号；点播目录沿用 LocalVideo，并加入 Z影视的 6 个公开配置地址。

## 电视上怎么用

1. 从 [GitHub Releases](https://github.com/zaiming11/tv-app/releases/latest) 下载并安装 `LivingRoomCinema-TV.apk`，在桌面打开「客厅影院」。
2. 首页直接打开上次用过的资源和站点；没有记录时，从原项目的公开资源选默认项。有多个仓库时优先打开上次仓库，否则打开第一仓库。也可点「资源」切换，或在「配置片源」输入地址、从 U 盘导入 JSON / JSON5 / TXT / M3U。配置使用同目录文件时，选「导入配置文件夹」。
3. 主菜单横排。首页从上到下为资源/站点、横向观看记录、分类和海报网格；可在分类上方直接输入片名搜索当前站点，片名最多显示三行，片单和搜索结果都可用方向键浏览。打开影片后，可看海报、片名、站点和简介；当前播放线路高亮，下方为遥控器可选的剧集网格。切换顶部菜单后再回来，会保留原页面、焦点和滚动位置。「重置首页」会清除首页搜索词并回到当前站点的推荐，不清除配置和观看记录。
4. **「观看记录」固定在主菜单第二位**，按最近观看时间合并 TVBox 和本机视频。首页的横向记录和独立记录页都显示封面和进度；老记录缺少封面时会显示占位，重新播放时可补录封面。可在「观看记录」一键清空，或进入「批量删除」勾选后删除；需要确认，只删除记录和续播进度，不删除视频文件。点播进度保存在机顶盒本地；从记录续播时会重新请求当前播放地址。
5. 首页左边上下选分类，右边显示资源、站点、观看记录、搜索和海报。分类栏按右进入内容；卡片行最左边再按左回到当前分类。确定打开，返回退到上一级。播放中确定暂停/播放，左右快退/快进约 10 秒；有后续剧集时，播完可选「下一集」。直播不显示快进和续播。用手机打开同一 APK 时，轻点画面可显示触屏控件：暂停/播放、前后跳 10 秒、拖动进度和返回。手机看点播或本机视频时，在画面左侧上下滑调亮度（仅当前播放器），右侧上下滑调媒体音量，左右滑预览进度，松手后跳转。

「搜索片名」左侧可选当前站点或多个站点，右侧直接输入片名，结果在同一栏显示。「配置片源」左侧选择点播、直播、导入或应用更新，右侧处理对应操作。「本机视频」左侧显示分类和当前文件夹的上级目录，右侧浏览文件和视频。

打开「电视直播」后直接播放上次成功播放的频道；没有记录时从第一个频道开始。全屏播放时，上下换台、左右换线路，确定键打开左侧分组与频道，菜单键打开右侧线路与换台设置。也可输入频道号换台。手机上轻点选台、长按开设置、上下滑换台、左右滑换线路。返回键先关面板，全屏连按两次退出直播。

在「配置片源 → 直播源管理」添加、编辑、启停、排序或删除 TXT / M3U / TVBox JSON 地址。安装包内置参考 Z影视的直播源；同名频道按源顺序合并线路。升级时保留原来选择的非默认直播源。若启用的直播源都没有返回频道，尝试当前点播配置自带的直播列表。第三方源在本应用内仅保存地址，频道能否打开取决于源站、网络和机顶盒。

「本机视频」仍可扫描系统影库、浏览机顶盒或 U 盘，以及打开单个视频。应用不会复制、移动或删除用户的视频。

## 兼容范围

| 能力 | 范围 |
| --- | --- |
| 安装和基础导航 | APK 的最低安装版本为 Android 4.4（API 19），不要求触屏、GMS 或专用电视桌面。提供 Android TV 和普通机顶盒桌面入口。 |
| TVBox HTTP | JSON / 常见 JSON5、影视 RSS XML、Type 4、多条 HTTP JSON 解析接口（Type 1，按配置顺序尝试）、多仓库，M3U / TXT 直播。跨站搜索查找最多 12 个可搜索的 HTTP 站点；插件站点可以单独搜索。 |
| CSP/JAR | Android 6.0 起；直接选择插件站点即可打开，无需二次确认；导入或刷新配置不会自动运行陌生插件。插件自身的最低系统要求、原生库架构和上游接口可能更严格。 |
| JS / Python | 使用 LocalVideo 基于 Android System WebView 的 JS Spider 执行器（需要支持 import maps 的较新 WebView）；Python 需要 Android 7.0+ 的 ARM64/ARMv7 进程，首次按需下载校验过的运行库。 |
| 存储与播放 | 分区权限和系统文件选择器取决于固件；打不开老盒子的 HTTPS 源不代表 APK 无法安装。播放依赖系统媒体解码，旧设备建议优先使用 H.264 + AAC 的 MP4。未接入 DRM 播放和专用加密配置，第三方扩展按协议逐步兼容。 |

点播优先用直链；需要解析时按配置顺序尝试最多三个 Type 1 接口。接口均不可用时，Android 5.0 起可由系统 WebView 尝试识别网页里的 HLS、MP4、M4V 或 WebM 请求，最多等待 12 秒。嗅探不复制 Cookie 或 Authorization，不支持仅有 blob 地址、设备无法加载的网页、登录和 DRM 线路。Android 4.4 仍可使用基础播放和 HTTP 解析。此解析流程参考 Z影视（TVBox-fashion-UI）的播放器设计，未复用其播放器源码。

包内没有按单一 CPU 架构限制安装的 `lib/`。第三方 Spider 的兼容性不等于基础功能兼容性。

## 网盘登录

在「配置片源 → 网盘登录」查找当前 CSP/JAR 站点提供的夸克或百度授权入口。支持时可扫码，或打开官方页面登录，再回到应用确认；账号密码只在官方页面输入，应用不读取或保存。旧插件的登录状态由插件管理；应用不读取系统浏览器的 Cookie。如果当前站点没有授权入口，或只返回第三方页面、无法验证的二维码图片，应用不会代替它登录。已测试过的「花卷┃4K」尚未发现可接入的授权入口。

配合应用会话协议的插件可以返回带过期时间的会话，应用通过 Android Keystore 加密保存。同一网盘、同一经过校验的插件代码、相同初始化参数和登录操作可跨站点复用，站点名称、配置目录和镜像地址不同也不影响。仅有同一个网盘名称的独立插件不能收到这份会话。过期或插件拒绝授权时需要重新登录。可在设置清除本机保存的会话，不会代替网盘注销，也不清除插件自管状态。仅使用你信任的插件；插件代码不完全隔离。

### 插件适配约定

- 原生 CSP 可在 `homeContent` 提供 `vod_tag: "action"`、名称和 `action` / `vod_id`；应用只发现明确标为夸克或百度的登录操作，不自动执行。通过 `Spider.action(String)` 获取 `{loginUrl, actionId, expiresIn}`（`expiresIn` 是秒，可省略）。扫码后发 `{actionId}`；扫码未完成可返回 `{status:"pending"}`。应用不显示原始插件错误或凭据。
- 如需应用保存会话，在站点加入 `cloudJarSha256`（插件 JAR 的 SHA-256）和 `cloudLogin`（如 `[{"provider":"quark","action":"begin-login"}]`）。确认成功后返回 `{ok:true,cloudSession:{token,expiresAt,restoreActionId}}`，`expiresAt` 为 Unix 毫秒。下次播放兼容站点的同一网盘线路前，应用发送 `{actionId:restoreActionId,token}`，插件须确认 `{ok:true}`。已失效返回 `{status:"expired"}` 或 `code:401`。只返回短期授权令牌，不得返回账号密码。
- 原生桥适配源码生成器是 `tools/build-cloud-bridge.cjs`，以同版 LocalVideo 原生桥和本地 SDK 依赖构建。生成产物和 `TvEngine.BRIDGE_SHA` 需一同更新；不需要修改或发布 LocalVideo。

## 在 Windows 本机构建

需要 PowerShell、JDK 17+、Android SDK 33+ 和与平台资源兼容的 Android Build Tools。构建脚本不上传产物，不要求 Gradle 或 HBuilderX。

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk'
$env:ANDROID_HOME = 'C:\path\to\Android\Sdk'
.\tools\build.ps1
```

如本机工具分散存放，可以传 `-PlatformJar`、`-BuildTools`、`-D8Jar`、`-Aapt2`。脚本使用当前 Windows 用户的 `.android\localvideo-tv-debug.p12` 本地测试签名，签名通过后才覆盖输出。后续覆盖安装需要沿用同一签名。构建工具不包含发布者的签名文件；从源码自行构建的安装包通常不能覆盖官方包。

- `app/src/main/java`：原生 TV 界面、TVBox 数据与本地播放器。
- `app/src/main/assets/tvbox-*`：来自 LocalVideo 的 Android Spider 宿主及 JS/Python 运行资源；所附 NOTICE/许可文件保留。TVBox 界面、导航和 HTTP 数据适配为本电视版实现。
- `tests/fixture.mjs`、`tests/LivingRoomTest.java`：离线验证时使用的片源、直播和 JAR 插件测试样例，不随 APK 安装。

### TVBox 参考

点播参考 FongMi/TV 和 takagen99/Box 的站点切换、分类、搜索与选集结构；直播交互参考 TVBox-fashion-UI，采用本项目自己的实现。电视版不提供下载管理等不适合遥控器的操作。

## 片源目录与应用更新

- 「配置片源 → 选择片源资源 → 从 Netlify 更新片源」同步与映序（LocalVideo）共用的点播资源，不再要求资源访问密码。更新目录不会切换当前片源。
- 「配置片源 → 直播源管理 → 从 Netlify 更新直播源」同步同一份 Netlify 清单里的直播资源，保留手动添加的源，也保留仍在目录内的源的启停和排序。已从服务器下架的目录源会被移除；不常用的目录源建议停用，手动删除的目录源可能在下次刷新时重新出现。编辑目录源的名称或地址后，该项作为自定义源保留。
- 清单无效或连接失败时保留旧数据。目录免密码不代表第三方播放地址免授权。CSP/JAR、JS、Python 站点仍需用户主动选中后才会运行；这些代码未被完整沙箱隔离，请只使用可信来源。
- 默认优先读取 LocalVideo 的 Netlify 更新清单，找不到可用的电视版时使用本仓库的 GitHub Releases；也可选择优先使用 GitHub，并配置自动镜像、直连或自定义 HTTPS 镜像。可打开或关闭启动检查；下载和安装必须手动选择。
- 版本清单沿用 `schemaVersion: 1`，但电视版只识别 `platforms.androidTv`；条目包含 `packageName`（`cn.localvideo.tv`）、`version`、`versionCode`、`file`、`size`、`sha256`，可附 `downloadUrl` 和 `notes`。手机的 `platforms.android` 不会用于电视更新。安装前检查大小、SHA-256、包名、版本与签名，再交给系统确认安装。
- TV 版不会下载或安装手机版。

### 在 Netlify 维护源目录

两套应用共用 LocalVideo Netlify 站点的 `/tvbox/resources.json`。维护时只改 LocalVideo 项目下的 `netlify/tvbox-resources.json`，再用该项目的 `tools/publish-tvbox-resources.mjs` 上传。点播需要 `name` 和 `url`；直播名称用 `直播 · ` 开头，同一直播源换地址时保留原来的名称。`public: true` 用于兼容旧版映序。共用目录与 APK 无关，不需要重新打包或发布应用。
