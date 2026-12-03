# 客厅影院 · Android TV

基于 LocalVideo 的本地播放能力和 TVBox Android 宿主开发的独立电视应用。源码和电视版安装包由本仓库维护。不需要账号；片源目录沿用 LocalVideo。

## 电视上怎么用

1. 从 [GitHub Releases](https://github.com/zaiming11/tv-app/releases/latest) 下载并安装 `LivingRoomCinema-TV.apk`，在桌面打开「客厅影院」。
2. 首页直接打开上次用过的资源和站点；没有记录时，从原项目的公开资源选默认项。有多个仓库时优先打开上次仓库，否则打开第一仓库。也可点「资源」切换，或在「配置片源」输入地址、从 U 盘导入 JSON / JSON5 / TXT / M3U。配置使用同目录文件时，选「导入配置文件夹」。
3. 主菜单横排。首页从上到下为资源/站点、横向观看记录、分类和海报网格；可在分类上方直接输入片名搜索当前站点，片名最多显示三行，片单和搜索结果都可用方向键浏览。打开影片后，可看海报、片名、站点和简介；当前播放线路高亮，下方为遥控器可选的剧集网格。切换顶部菜单后再回来，会保留原页面、焦点和滚动位置。「重置首页」会清除首页搜索词并回到当前站点的推荐，不清除配置和观看记录。
4. **「观看记录」固定在主菜单第二位**，按最近观看时间合并 TVBox 和本机视频。首页的横向记录和独立记录页都显示封面和进度；老记录缺少封面时会显示占位，重新播放时可补录封面。可在「观看记录」一键清空，或进入「批量删除」勾选后删除；需要确认，只删除记录和续播进度，不删除视频文件。点播进度保存在机顶盒本地；从记录续播时会重新请求当前播放地址。
5. 遥控器左右切换顶部菜单、浏览观看记录和海报，上下切换内容区，确定打开，返回退到上一级。播放中确定暂停/播放，左右快退/快进约 10 秒；有后续剧集时，播完可选「下一集」。直播不显示快进和续播。用手机打开同一 APK 时，轻点画面可显示触屏控件：暂停/播放、前后跳 10 秒、拖动进度和返回。

「电视直播」直接在当前页切换直播源、填写 TXT / M3U 地址、刷新和按分组选频道。首次打开直接加载原项目的「综合直播源（IPv4 TXT）」，之后记住选中的直播源，和点播片源互不影响。

「本机视频」仍可扫描系统影库、浏览机顶盒或 U 盘，以及打开单个视频。应用不会复制、移动或删除用户的视频。

## 兼容范围

| 能力 | 范围 |
| --- | --- |
| 安装和基础导航 | APK 的最低安装版本为 Android 4.4（API 19），不要求触屏、GMS 或专用电视桌面。提供 Android TV 和普通机顶盒桌面入口。 |
| TVBox HTTP | JSON / 常见 JSON5、影视 RSS XML、Type 4、HTTP 解析接口（Type 1）、多仓库，M3U / TXT 直播。跨站搜索查找最多 12 个可搜索的 HTTP 站点；插件站点可以单独搜索。 |
| CSP/JAR | Android 6.0 起；只有手动确认信任该片源，才会下载并运行其第三方插件。插件自身的最低系统要求、原生库架构和上游接口可能更严格。 |
| JS / Python | 使用 LocalVideo 基于 Android System WebView 的 JS Spider 执行器（需要支持 import maps 的较新 WebView）；Python 需要 Android 7.0+ 的 ARM64/ARMv7 进程，首次按需下载校验过的运行库。 |
| 存储与播放 | 分区权限和系统文件选择器取决于固件；打不开老盒子的 HTTPS 源不代表 APK 无法安装。播放依赖系统媒体解码，旧设备建议优先使用 H.264 + AAC 的 MP4。未实现网页嗅探、DRM、专用加密配置及所有第三方扩展解析。 |

包内没有按单一 CPU 架构限制安装的 `lib/`。第三方 Spider 的兼容性不等于基础功能兼容性。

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

参考 FongMi/TV 和 takagen99/Box 的站点切换、分类、搜索、选线路/剧集、直播分组等电视端交互结构，没有把它们的应用或片源打进 APK。电视版省略手机手势、下载管理和其他不适合遥控器的操作。

## 片源目录与应用更新

- 片源读取原项目同一目录，默认只显示公开资源；如要看更多资源，使用原项目的资源访问密码。手动「更新资源」失败会保留原有目录。第三方 CSP/JAR、JS、Python 执行仍需单独确认信任。
- 默认优先读取 LocalVideo 的 Netlify 更新清单，找不到可用的电视版时使用本仓库的 GitHub Releases；也可选择优先使用 GitHub，并配置自动镜像、直连或自定义 HTTPS 镜像。可打开或关闭启动检查；下载和安装必须手动选择。
- 版本清单沿用 `schemaVersion: 1`，但电视版只识别 `platforms.androidTv`；条目包含 `packageName`（`cn.localvideo.tv`）、`version`、`versionCode`、`file`、`size`、`sha256`，可附 `downloadUrl` 和 `notes`。手机的 `platforms.android` 不会用于电视更新。安装前检查大小、SHA-256、包名、版本与签名，再交给系统确认安装。
- TV 版不会下载或安装手机版。资源口令验证文件仅由发行者在本地提供，不随 Git 仓库分发。
