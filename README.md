<p align="center">
  <img src="design/icon/oneasmr-c3-nightwave.svg" width="88" height="88" alt="OneAsmr 声波图标">
</p>

<h1 align="center">OneAsmr</h1>

<p align="center">
  Android 本地音声管理与播放器<br>
  翻阅档案架，跟着字幕听，睡前设好定时。
</p>

<p align="center">
  <a href="https://github.com/HentaiMikuy/OneAsmr/releases/latest"><strong>下载 APK</strong></a> ·
  <a href="#快速开始">快速开始</a> ·
  <a href="#播放与字幕">播放</a> ·
  <a href="#收听记录备份与恢复">备份</a> ·
  <a href="#构建说明">构建</a>
</p>

| 作品网格 | 立体档案架 | 逐行字幕 |
| :---: | :---: | :---: |
| [![深色作品库中的九张二次元 ASMR 封面和收听进度标记](docs/screenshots/library.png)](docs/screenshots/library.png) | [![档案架翻到正在播放的《月下狐娘》，底部显示迷你播放器](docs/screenshots/archive.png)](docs/screenshots/archive.png) | [![逐行字幕高亮当前句，底部可快退或快进五秒](docs/screenshots/lyrics.png)](docs/screenshots/lyrics.png) |

支持 **Android 8.0 及以上**，提供简体中文、English 和日本語界面。无需账号或自建服务器。授权本地文件夹后，断网也能扫描、搜索、播放和查看收听统计。补全在线资料和检查更新需要[联网](#数据与联网)。

点击图片可查看原图。两组截图均来自 [v0.2.9](.github/release-notes/0.2.9.md)，使用虚构的作品、字幕和收听记录，示例封面由 AI 生成。

> 本文介绍当前分支。单档排序记忆和 NSFW 启动提醒修复已包含在 [v0.2.10](.github/release-notes/0.2.10.md) 中。

## 快速开始

1. 在 [GitHub Releases](https://github.com/HentaiMikuy/OneAsmr/releases/latest) 的 Assets 中下载并安装 `.apk` 文件。首次打开时选择是否启用 [NSFW 模式](#内容安全)。
2. 在空作品库点击「添加根文件夹」，或进入「设置 → 媒体库 → 根文件夹管理」。选择下表中的类型，再用系统文件选择器授权目录。
3. 点击「扫描作品库」。成套音声会出现在「作品库」，单独存放的音频和视频会出现在「单档」。

| 文件夹类型 | 适合的目录 | 扫描结果 |
| --- | --- | --- |
| 作品库 | 每部作品都有带编号的文件夹 | 一个作品文件夹对应一部作品，内部保留音轨和附件 |
| 单文件库 | 录音、播客、下载的视频 | 逐个收录音视频，跳过带作品编号的文件夹及其子目录 |
| 混合库 | 成套作品和单个文件放在一起 | 同时收录两类内容，作品内的音轨不会重复出现在单档中 |

### 文件夹怎么放

假设手机上有以下目录，授权 **`音声/` 这一层** 并选择「混合库」，就能在作品库看到《月下狐娘》，在单档看到《雨夜打烊·温柔闲聊》。

```text
音声/
├── 月下狐娘 [RJ990005]/
│   ├── cover.jpg
│   ├── 01 月光下的耳畔哄睡.m4a
│   ├── 01 月光下的耳畔哄睡.lrc
│   └── 02 摇曳风铃与狐火摇篮曲.m4a
└── 助眠切片/
    ├── 雨夜打烊·温柔闲聊.m4a
    ├── 雨夜打烊·温柔闲聊.jpg
    └── 雨夜打烊·温柔闲聊.info.json
```

- **作品编号**由 `RJ`、`BJ` 或 `VJ` 加 6 位或 8 位数字组成，前缀不区分大小写。扫描时逐层查找，以文件夹名中首个匹配的编号为准。识别到作品后，内部子目录都归入这部作品。
- **封面和资料**均可省略。作品目录下可放 `cover.jpg`、`folder.jpg` 或以「封面」开头的图片。单档可配同名图片和 yt-dlp 的 `.info.json`，也能读取文件内嵌信息。
- **添加或移动文件后**，在作品库右上角重新扫描，查看新增、更新和失效数量。若文件夹授权失效，先在「根文件夹管理」中重新授权。仅移除授权不会删除磁盘文件。

## 作品库与单档

| 作品详情 | 单档与收藏 | 收听统计 |
| :---: | :---: | :---: |
| [![《雨夜女仆》的封面、年龄分级、星级和已听完标记](docs/screenshots/work.png)](docs/screenshots/work.png) | [![单档列表展示二次元缩略图、时长和已收藏的音频](docs/screenshots/singles.png)](docs/screenshots/singles.png) | [![收听统计中的最近七天柱状图和四个收听时段](docs/screenshots/stats.png)](docs/screenshots/stats.png) |

### 浏览、搜索与排序

- **视图**可在网格、列表和档案架之间切换，应用会记住选择。标题旁显示作品总数。
- **档案架**用封面的主色为立体书脊上色。左右滑动翻找，拖动下方索引快速定位，点展开的封面进入详情。打开档案架或换播另一部作品时，书架会翻到正在播放的作品。手动浏览、从详情返回或当前筛选排除了这部作品时，书架会保留浏览位置。
- **搜索**支持单字和编号片段。点搜索框左侧菜单，可限定声优、标题、作品编号、社团或标签。输入完整编号可直接查找，最近搜索可复用或清除。
- **筛选**支持已评分、收听进度和年龄分级（含未分级）。从作品库右上角菜单还可按社团、标签或声优浏览。

| 页面 | 可选排序 | 重新打开应用后 |
| --- | --- | --- |
| 作品库与搜索页 | 编号、发售日期、评分、销量、评论数、价格、均价、标题、随机 | 两页共用上次选择的字段和升降序，默认编号升序。随机模式会保留，顺序会重新打乱 |
| 单档首页 | 加入时间、标题、时长 | 独立记住字段和升降序，默认最近加入优先。按时长排序时，未知时长始终排在最后 |

再次选择当前排序字段即可反转方向，随机模式除外。单档首页的排序不会改变收藏夹内的顺序。

### 管理作品和收藏

- **作品详情**可在「分组」和「树状」之间切换。分组会按音频格式、视频、图片、文本和特典等整理文件。图片和文字可直接查看，文字编码识别有误时可手动切换。作品标签超过 3 个时，可点「展开全部」查看完整列表。
- **作品标记**可在详情页设置，包括 1～5 星评分、评语和「收听中」「已听完」「重听中」等进度。点「作品库 → 右上角菜单 → 我标记的作品」可集中查看。详情页还可手动设置年龄分级。
- **单档**支持网格和列表。点爱心加入系统「收藏」，长按网格卡片打开操作菜单。一个文件可加入多个自建收藏夹，也可多选文件后批量加入，已有条目会自动跳过。
- **文件失效**时，可在作品详情重新扫描该作品。单档菜单可一次移除所有失效条目。从库中移除条目会清理关联记录，磁盘上的原文件会保留。

### 补全标题、封面和标签

扫描时只读取本地内容。想补全在线资料时，再手动执行以下操作。

| 操作 | 入口与效果 |
| --- | --- |
| 单部作品刮削 | 在作品详情右上角选择「刮削」，从 DLsite 获取标题、社团、声优、标签、封面等。连续选择多部作品会按顺序排队，重复请求会合并 |
| 批量刮削 | 在作品库右上角菜单选择未刮削作品或重试失败作品。可查看进度或取消任务。「设置 → 刮削」显示待处理数量 |
| 单档在线补全 | 从单档菜单选择「在线补全信息」，按 YouTube 视频 ID 获取标题、频道和缩略图。文件名末尾的 `[11位视频ID]` 可自动识别，也可用「关联视频链接」粘贴链接或 ID |

在「设置 → 刮削」可选简体中文或日语。启用 asmr.one 备用源后，DLsite 获取失败的 RJ 作品可尝试从备用源补全，支持自定义镜像地址。

## 播放与字幕

### 作品音频

| 想做什么 | 操作 |
| --- | --- |
| 回听一句 | 点进度条下方的快退或快进按钮，每次跳转 5 秒，可连续点击 |
| 跟着字幕听 | 有字幕时显示上句、当前句和下句。上滑、点击预览或点「字幕」进入逐行视图，点任意一句跳到对应时间 |
| 返回上一页 | 在播放页下滑，或点击左上角返回按钮 |
| 调整播放队列 | 打开队列可跳到指定音轨、移动或移除条目。选「播完列表」「列表循环」「单曲循环」或「播完暂停」，随机播放可单独开关 |
| 调整语速 | 在 0.5×～2.0× 之间按 0.1× 调整，也可直接选择常用倍速 |
| 睡前定时 | 选择 15、30、45、60 分钟或「播完当前曲」，到时音量渐弱并暂停 |

播放器使用 Media3 ExoPlayer，支持后台播放、通知栏和耳机媒体键控制。拔下耳机或失去音频焦点时会自动暂停。点迷你播放器可回到播放页，向左或向右划走会停止播放。

**断点续播**按音轨记录位置。已播放 3%～95% 时从记忆位置继续，不足 3%、超过 95% 或时长未知时从头播放。当前「总是询问」选项仍沿用自动续播逻辑，暂时不会弹出询问框。

### 视频与单档播放

| 手势 | 效果 |
| --- | --- |
| 单击画面 | 显示或隐藏控制栏，可锁定以防误触 |
| 双击左半屏 / 右半屏 | 快退 / 快进 10 秒 |
| 左右滑动 | 预览目标时间，松手跳转 |
| 在左半屏 / 右半屏上下滑动 | 调整亮度 / 音量 |
| 长按画面 | 临时以 3× 播放，松手恢复原倍速 |

- **播放列表**随入口变化。从作品详情打开视频可切换同一作品的视频。从单档首页打开文件可切换同目录条目，从收藏夹打开则按夹内顺序播放。每个文件独立记忆位置。
- **视频播放模式**包括顺序播放、列表循环、单集循环和播完暂停，与作品音频的播放模式分别保存。
- **视频后台续播**默认开启。锁屏或切到后台时，视频会继续播放声音。退出单档视频页也能继续听，退出作品附带的视频页则会结束该视频的播放。关闭此选项后，离开时会暂停视频。纯音频单档仍可在后台播放。

### 文件格式与字幕匹配

| 类型 | 可识别的扩展名 |
| --- | --- |
| 音频 | `mp3`、`wav`、`flac`、`ogg`、`opus`、`aac`、`m4a` |
| 视频 | `mp4`、`webm`、`mkv`、`mov` |
| 文本与字幕 | `lrc`、`vtt`、`srt`、`ass`、`txt` |
| 图片 | `jpg`、`jpeg`、`png`、`webp` |

作品音频会在同一目录中按 **LRC → VTT → SRT → TXT** 的顺序查找字幕。例如，`01.mp3` 可以搭配 `01.lrc` 或 `01.mp3.vtt`。TXT 需要包含 LRC 时间标记才能同步。ASS 可作为文本查看。实际音视频解码能力取决于设备和文件编码。

## 收听记录备份与恢复

「统计」展示累计、今天和最近 7 天的收听时长、播放次数、活跃天数、每日趋势和时段分布，还可查看最常听的 5 部作品和最近 5 条记录。统计按实际播放时间计算，暂停和缓冲不计时，拖动进度条或加快播放不会增加实际收听时长。

**自动备份默认关闭。** 备份仅含收听记录，JSON 文件会以明文保存作品名、曲名、标识、收听时间和时长。请妥善保管。媒体文件、续播位置、评分、评语、收藏夹和设置均不在备份范围内。

1. **开启备份**　进入「统计 → 备份」或「设置 → 存储与数据 → 收听记录备份与恢复」，点击「选择文件夹并开启自动备份」。建议在手机的「文档」下新建专用目录，例如 `Documents/OneAsmr`。
2. **确认已保存**　已有记录会立即备份。没有记录时，首次产生收听记录后才会创建文件。此后在暂停、切换曲目和连续播放每满 5 分钟时自动更新。卸载前请先暂停，点「立即备份」，确认上次备份时间和文件名。
3. **恢复记录**　重装后点「从备份文件恢复」，选择原目录中的 `OneAsmr-listening-*.json`（最大 32 MB），核对时间和记录数后点「合并恢复」。已有统计会保留，同一条记录取收听时长较长的一份。无需先扫描媒体库。
4. **继续备份**　恢复后重新选择文件夹即可。应用会先写入并读回新文件，确认覆盖旧记录后再清理旧备份。关闭自动备份或更换目录时，旧文件会保留。

## 设置与隐私

设置页可按分类筛选。搜索时会查找所有分类，多个关键词用空格隔开，清空搜索后返回之前的分类。

### 界面语言与外观

- 在「设置 → 外观 → 界面语言」切换简体中文、English 或日本語，默认跟随系统。Android 13 及以上也可在系统中单独设置应用语言。界面语言与刮削语言相互独立，切换语言不会改写作品标题、字幕或收藏夹名称。
  - English · Settings → Appearance → App language
  - 日本語 · 設定 → 外観 → アプリの言語
- 主题可跟随系统或固定为浅色、深色。Android 12 及以上可开启动态取色。启动动画默认开启，可在「外观」关闭，下次冷启动生效。切回前台或旋转屏幕不会重播动画。

### 内容安全

首次启动时选择是否启用 NSFW 模式，之后可在「设置 → 媒体库」调整。以下规则适用于作品封面与曲名，也会影响迷你播放器和媒体通知。

| 模式 | 显示规则 |
| --- | --- |
| 安全模式（关闭 NSFW） | 全年龄作品正常显示。未分级、R15、R18 作品的封面模糊显示，曲名替换为编号 |
| NSFW 模式 | 完整显示作品封面和曲名 |
| 绝对限制 | 所有作品都模糊封面并隐藏曲名，NSFW 开关暂时不可用。解除限制后恢复之前的选择 |

完成首次选择后，每次以 NSFW 模式冷启动应用时会提醒一次。可直接选择「关闭 NSFW 模式」「切换为绝对限制」或「保持当前模式」。开启启动动画时在动画结束后提醒，关闭动画时进入主界面就会提醒。**在设置页手动开启 NSFW 或解除绝对限制不会触发启动提醒。**

### 数据与联网

作品索引、评分、收藏夹、播放位置、收听统计和偏好保存在应用本地。应用通过 Android 系统文件选择器（SAF）访问你授权的目录。开启备份后，应用还会在所选目录写入收听记录文件。

在「设置 → 存储与数据」可调整封面缓存上限（默认 500 MB），也可分别清除下载的封面缓存或全部记忆播放位置。清除播放进度后，下次从头播放，评分与评语会保留。

| 何时联网 | 请求内容 |
| --- | --- |
| 手动刮削作品 | 按作品编号向 DLsite 请求资料和封面。启用备用源后，可能向 asmr.one 或你指定的镜像请求 RJ 作品资料 |
| 手动补全单档或关联视频 | 按视频 ID 请求 YouTube oEmbed 信息及缩略图 |
| 应用进程启动或手动检查更新 | 读取 Cloudflare Pages 的版本信息，失败时尝试 GitHub Releases。选择下载后由系统下载 APK |

以上请求无需上传本地媒体文件或收听记录。扫描不会自动刮削。作品资料与封面的抓取仅供个人学习与自用，请遵守来源站点的服务条款，勿再分发。刮削请求间隔至少 1 秒，批量任务最多并行处理 2 部作品。临时网络错误会退避重试，遇到站点访问限制时不会绕过验证。

<details>
<summary>查看 Android 权限及用途</summary>

| 权限 | 用途 |
| --- | --- |
| `INTERNET` | 在线补全、获取封面、检查更新和下载 APK |
| `ACCESS_NETWORK_STATE` | 由依赖库合并声明，用于网络状态判断 |
| `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK` | 后台播放的前台服务 |
| `POST_NOTIFICATIONS` | 播放通知，Android 13 及以上会请求授权，拒绝后仍可播放 |
| `WAKE_LOCK` | 保持锁屏播放稳定 |
| `REQUEST_INSTALL_PACKAGES` | 将更新包交给系统安装器，安装前需由用户授权 |
| `RECEIVE_BOOT_COMPLETED` | 由 WorkManager 引入，重启后重新安排待处理的后台任务 |

AndroidX 还会合并应用私有的签名级权限 `com.oneasmr.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`，用于动态注册广播接收器。应用无需申请全盘存储权限。

</details>

## 构建说明

使用 JDK 17 和 Android SDK 37，在项目根目录的 `local.properties` 中设置 `sdk.dir`。项目使用 [Gradle Wrapper 9.7.0](gradle/wrapper/gradle-wrapper.properties)，[应用构建脚本](app/build.gradle.kts) 中的 `minSdk` 为 26，`compileSdk` 和 `targetSdk` 均为 37。

| 用途 | 命令 | 产物 |
| --- | --- | --- |
| 构建调试版 | `./gradlew :app:assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk` |
| 构建发布版 | `./gradlew :app:assembleRelease` | `app/build/outputs/apk/release/app-release.apk` |
| 运行本地单元测试 | `./gradlew :app:testDebugUnitTest` | `app/build/reports/tests/testDebugUnitTest/` |

本地安装可使用 `adb install -r app/build/outputs/apk/debug/app-debug.apk`。发布版开启 R8 和资源压缩。**未设置 `RELEASE_KEYSTORE_B64` 时，本地发布版使用调试签名**，无法直接覆盖使用正式签名的安装包。

<details>
<summary>应用内页面链接与目录兼容性</summary>

可用 `oneasmr://library`、`oneasmr://singles`、`oneasmr://search`、`oneasmr://stats`、`oneasmr://settings` 打开对应页面。已收录的作品可通过编码后的本地 ID 访问，例如 `oneasmr://work/local%3ARJ990005`。完整路由见 [OneAsmrNavHost](app/src/main/java/com/oneasmr/app/navigation/OneAsmrNavHost.kt)。

作品编号和部分文件命名兼容 kikoeru 生态，便于多个工具共用同一份本地库。OneAsmr 独立运行，不含 kikoeru-express 服务端或客户端代码。

</details>

## 自动更新与发布

日常使用时可打开「设置 → 关于 → 检查更新」。发现新版本或安装包已就绪时，设置页在「全部」且未搜索的状态下会显示横幅。查看更新说明后可选择下载，让系统在后台继续任务，下次打开时可查看进度或继续安装。

更新包必须使用 HTTPS 下载。应用通过系统 `DownloadManager` 保存到应用专属下载目录，安装前检查文件大小，更新源提供摘要时还会核对 SHA-256。通过校验后由系统安装器确认安装。首次安装更新时，可能需要允许 OneAsmr 安装未知来源的应用。

### 维护者发版流程

1. 只在发版时同步递增 [`versionCode` 和 `versionName`](app/build.gradle.kts)。前者单调递增，后者使用 `major.minor.patch` 格式。日常提交不占用新版本号。
2. 建议在 [`.github/release-notes/`](.github/release-notes/) 写好对应版本的 Markdown 说明，文件名不带 `v`，可参考 [0.2.9.md](.github/release-notes/0.2.9.md)。发布时优先使用该文件，缺失时从提交标题生成说明。
3. 提交并推送发版改动，在同一提交上创建并推送与 `versionName` 一致的标签。标签格式为 `vX.Y.Z`，例如 `v0.2.9`。
4. [Release 工作流](.github/workflows/release.yml) 检查签名配置，构建并发布 `OneAsmr-vX.Y.Z.apk`，随后调用[更新源工作流](.github/workflows/update-feed.yml)。发布后核对 GitHub Release 的附件和镜像中的版本号。

如需修订已发布版本的说明，将对应文件的修改推送到 `main` 即可。[同步工作流](.github/workflows/sync-release-notes.yml) 只更新已存在的 Release 并刷新最新更新源，无需重打标签。也可在 Actions 手动运行「Sync release notes」，输入带 `v` 的标签。一次推送改动多个说明文件时，自动任务只处理变更列表中的最后一个文件，其余版本请分别手动同步。

### 签名密钥（重要）

**后续版本必须沿用原发布签名才能覆盖安装。** 已有正式版的项目请保留原密钥及其备份。请勿将密钥库、密码或其 Base64 内容提交到仓库。

<details>
<summary>首次配置发布签名与 GitHub Actions Secrets</summary>

仅在首次创建独立发行渠道时生成新密钥。以下命令会交互式询问密码，建议在仓库外的受保护目录中执行。

```bash
keytool -genkeypair -v -keystore release.keystore \
  -alias oneasmr -keyalg RSA -keysize 2048 -validity 10000

# 在私有终端中生成 RELEASE_KEYSTORE_B64 的值
base64 < release.keystore | tr -d '\n'
```

在 GitHub 仓库的 Settings → Secrets and variables → Actions 中配置四个 Secrets。发布工作流缺少任意一项都会停止。

| Secret | 内容 |
| --- | --- |
| `RELEASE_KEYSTORE_B64` | 密钥库的 Base64 编码内容 |
| `RELEASE_KEYSTORE_PASSWORD` | 密钥库密码 |
| `RELEASE_KEY_ALIAS` | 密钥别名，例如 `oneasmr` |
| `RELEASE_KEY_PASSWORD` | 对应密钥的密码 |

</details>

### Cloudflare 更新源

[更新检查逻辑](app/src/main/java/com/oneasmr/app/data/update/UpdateRepository.kt) 优先读取 [Cloudflare Pages 镜像](https://oneasmr.pages.dev/latest.json)（超时 10 秒），请求或解析失败时尝试 [GitHub Releases API](https://api.github.com/repos/HentaiMikuy/OneAsmr/releases/latest)（超时 30 秒）。应用采用首个有效结果。**如果镜像仍能访问但版本过旧，应用不会再向 GitHub 核对。**

<details>
<summary>部署镜像与排查版本不同步</summary>

1. 在 Actions Secrets 中配置 `CLOUDFLARE_ACCOUNT_ID` 和 `CLOUDFLARE_API_TOKEN`，令牌需要目标账户的 Cloudflare Pages 编辑权限。未配置时工作流会跳过部署。
2. 在 Actions 运行「Publish update feed」。工作流会创建或复用 Pages 项目，默认项目名为 `oneasmr`。如使用其他项目或域名，请同步修改仓库变量 `CLOUDFLARE_PAGES_PROJECT`、`UPDATE_FEED_BASE_URL` 和 [`UpdateRepository.kt`](app/src/main/java/com/oneasmr/app/data/update/UpdateRepository.kt) 中的 `FEED_URL`。已安装版本仍使用打包时的地址。
3. [生成脚本](.github/scripts/build-update-feed.sh) 从最新 Release 下载 APK，计算 SHA-256，并在 GitHub 提供摘要时比对。脚本生成 `latest.json`，将不超过 25 MiB 的 APK 一同部署到 `apk/`，更大的安装包沿用 GitHub 下载链接。
4. 工作流会检查线上 `latest.json` 的 `tag_name`。如果版本仍然滞后，核对部署域名和最新 Release，重新运行「Publish update feed」即可，无需重新发布 APK。

</details>

## 许可证

OneAsmr 采用 MIT License。第三方依赖各自遵循其许可证，详见应用内「设置 → 关于」中的开源许可。

```
MIT License

Copyright (c) 2026 OneAsmr contributors

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
