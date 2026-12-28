<h1 align="center">EasyInput（任易输入法）</h1>

<p align="center">
  基于开源项目 <a href="https://github.com/Cyletix/CyIME">CyIME</a>（GPL-3.0）深度优化，重点增加对 <b>实体全键盘手机（Unihertz Titan 2）</b> 与 <b>14 键 / 合并键触屏双拼（华为 Mate X 等）</b> 的全面支持（自用极好），支持火山引擎流式语音转写 API、中英文混输与 <code>EN</code> 逐字母拼词自学习、夜间气声转写等功能。
</p>

> **开源致谢与分支声明（GPL-3.0）**
> 本项目 Fork 自 **[Cyletix/CyIME](https://github.com/Cyletix/CyIME)**（基于 [Rime](https://rime.im/) 与 Xime），完整遵循 **GPL-3.0** 协议开源回馈社区。
> 按照上游作者要求，本修改版使用独立应用名（**EasyInput / 任易输入法**）、独立包名（`com.renyi.personalime`）与独立版本号（`0.2.x-personal`），与 CyIME 官方包完全隔离、可共存；任何定制问题请在本仓库提交，勿打扰上游作者。

## EasyInput 核心增强特性

### 1. 14 键 / 自建合并键中英混输与 `EN` 逐字母拼词自学习（触屏主力）
- **标准英语词库 + 第 5 键前缀联想补全**：在 C++ 引擎层（`librime_jni/mixed_input.cc`）直接接入内置 2.3 万词标准英语词表与词频权重，14 键中文双拼下可直接打出 `tennis`、`keyboard`、`WireGuard`、`SSH`、`GitHub` 等英文词；从第 5 个键起支持前缀联想补全（如 `wireg` → `WireGuard`、`tenni` → `tennis`），排在首屏第 2 位，不抢占中文首选。
- **`EN` 逐字母拼词 + 热重载个人英文词库**：遇到词库未收录的新词或 Linux 命令（如 `tmux`、`rsync`、`systemctl`、`wg` 等），可下拉展开候选页点击左栏（拼音选择同列）的 **`EN`** 按钮逐位点选精确字母（收起态单行候选条不占空间，单字母键 `L`/`M` 自动跳过，中间实时给出个人词库+标准词库建议）；确认上屏后永久写入 `cyime_en_memory.txt`，C++ 引擎热重载，下次打 14 键立刻命中（4 键起自动补全）。
- **高频半角命令角标与 `;` 键放开**：14 键 / 自建合并键默认角标针对中英混输与命令行场景重排（上滑 `1–0`，下滑 `，。-~/*>！？`，第三排上滑 `"@#%`、下滑 `_【】……`，分号键 `;` 默认上滑半角 `:`、下滑半角 `|`），中文双拼下所有半角符号原样半角上屏，并已在「按键符号」设置页完整放开 `;` 键自定义。
- **大写键帽与划笔画筛选**：默认大写字母键帽，自动恢复合并键打拼音时划笔画筛选，默认主题模式为 **跟随系统（浅色 / 深色）**。

### 2. 实体全键盘深度适配（Unihertz Titan 2 等）
- **固定底部零跳动候选栏**：固定高度单行候选栏 + 底栏（数字行 `1 2 3 4 5 6 7 8 9 0 . /` 与逐字首笔笔画条同高切换），隐藏宽屏冗余拼音注释，宿主应用输入框全程零上下跳动。
- **单行常驻符号选择器**：按 `Fn` / `SYM` / `Alt+Space` 原地单行弹出，默认首项高亮，支持数字键 `1–9` 选符、`Tab`/`Shift+Tab`/`u`/`i` 翻页、**个人使用频次自动排序**，以及弹出后轻按 `Shift` 在 **「混（中英默认）→ 英（纯半角）→ 中（纯中文全角）」** 间循环切换。
- **实体键听写与英文直输**：支持侧键（Func2）与可选 Media 键触发听写（带麦克风权限门控与状态提示），轻按 `Shift` 切换纯英文直输模式，完整保留系统 `SYM → Ctrl` 映射。

### 3. 夜间气声（耳语）语音增强 DSP 与火山引擎流式语音（全机型通用）
- **夜间气声增强与无遮挡信号灯**：专为夜间低声耳语口述优化，优先选用 `UNPROCESSED` 原始麦克风采集，内置 110 Hz 高通防喷麦、高频辅音增强、自适应底噪门限 + 最高 `+24 dB` 自动增益与软限幅，支持 Titan 底栏与触屏语音键盘一键切换「气声」模式；语音转写状态以右上角极简红/黄/绿信号灯呈现，不遮挡候选词条。
- **语音转写配置建议（重要）**：本开源仓库**不包含**任何内置 API Key 或私有凭证。应用支持本地离线语音识别，但**若想获得最高准确率与最佳的夜间气声 / 中英混说转写体验，强烈建议自行在火山引擎开通「豆包流式语音识别（双向流式 API）」并填入你自己的 Key**：
  1. 在火山引擎控制台开通语音识别（BigModel 双向流式 ASR），获取你自己的 `App ID` 与 `Access Token`；
  2. 打开输入法 **设置 → 语音转文本 → 在线语音识别**，选择火山引擎流式语音并填入你的凭证（所有凭证仅保存在本机加密存储中）；
  3. 可在同一页面按需自定义个人热词（默认示例为 `WireGuard`、`key`、`SSH`，可自由增删）。

### 4. 跨设备端到端加密云端词库同步（WebDAV，BYO 服务）
- **三合一双向合并**：打开 **设置 → 备份与恢复 → WebDAV 同步与备份**，一键加密双向同步 **中文个人选词词库（2–6 字及词频）** + **`EN` 自学习英文词库** + **火山个人热词**（并自动将 `EN` 新学英文词喂给火山热词，口述与手打同步提准）。
- **零内置服务器，人人可用**：支持任意标准 WebDAV 服务（需返回强 `ETag`）：
  - **公网网盘（推荐零折腾）**：直接填 **坚果云**（`https://dav.jianguoyun.com/dav/`）、**Nextcloud**、**群晖 NAS WebDAV** 等 HTTPS 地址，配好账号、应用密码和 ≥12 位个人加密口令即可在多台手机/平板间同步（数据在本地经 `PBKDF2-HMAC-SHA256 (600k) + AES-256-GCM` 端到端加密后上传，网盘服务商看不到明文）。
  - **局域网 / WireGuard 自建**：也支持私有网段（`10.x` / `192.168.x` / `172.16–31.x` / `127.0.0.1`）上的 HTTP WebDAV 服务；不配云同步时全部功能完全离线可用。

### 5. 编译方式
```bash
./gradlew :app:assembleRelease
```
详细功能与使用说明另见 [docs/任易输入法.md](docs/任易输入法.md)。

---

<h1 align="center">CyIME（上游原版说明）</h1>

<p align="center">
  <a href="README.en.md">English</a> · <a href="README.zh-TW.md">繁體中文</a>
</p>

**CyIME** 是 Cyletix 开发的 Android 输入法，基于 [Rime](https://rime.im/) 引擎，fork自Xime。中文拼音九键双拼五笔笔画仓颉注音英日西俄法德意越，离线语音手写拍照OCR识别，另有给听障人士用的实时字幕。

## 目标

我想做出世界上最好用的开源输入法：最好的词库、最好的算法、最好的性能优化、最全面的多模态辅助输入、最好看的主题、音效、震动，最合理的排布，最全面的输入法，以及离线语音手写拍照识别。

- **全功能离线服务**：词库、手写、语音识别、拍照识字、实时字幕都在手机上运行，完整版装上就能离线用。
- **个人算法模型**：九键、14 键、26 键、双拼都用 CyIME 自己训练的整句模型，长句一口气打完，逐键选词。
- **多语言布局方案**：全拼 26 键、九键、14 键；六种内置双拼，还能自建方案；五笔、笔画、仓颉、注音；英语、日语、韩语、西班牙语、俄语、法语、德语、意大利语、越南语、马来语。
- **手写**：中文、英文、日语连写，LaTeX公式识别，支持 S Pen。
- **自定义外观**：固定、悬浮、分体三种放法，悬浮键盘能拖动、缩放、旋转；多套配色、玻璃效果、自己的图片做背景。
- **无障碍服务**：听障 言语障碍人士， 把周围的话转成字幕，自动区分说话人，通话时也能用，有人叫你名字时振动。将来会支持肢体残疾障碍人士的输入方式。

## 下载与安装

要求 Android 9.0（API 28）及以上，安装包只有 ARM64。如有32位要求可以另提，不会为每个版本都打包32位安装包。

1. 在 此GitHub页面的[Releases](https://github.com/Cyletix/CyIME/releases) 或[魔搭社区](https://www.modelscope.cn/models/Cyletix/cyime-model/files)（国内，`app/<版本>/` 文件夹）下载安装包，两个包源码相同，区别只是带不带离线模型：
   - **轻量版** `CyIME-<版本>-arm64-v8a.apk`：不带语音、手写、联想等模型，需要时在「扩展 › 模型」下载。
   - **完整版** `CyIME-<版本>-full-arm64-v8a.apk`：内置 SenseVoice 语音、手写、声纹、联想模型和整句模型，装上就能离线用。边说边出字的 Paraformer 不内置，需要时在应用里下载。
2. 安装后在系统设置里启用 **CyIME**，并把它设为当前输入法。
3. 以后在「设置 › 关于 › 检查更新」更新，会下载和现在同一种（轻量／完整）的安装包交给系统安装，国内先从魔搭下载。

**怎么认官方安装包**：作者只在本页 [Releases](https://github.com/Cyletix/CyIME/releases) 和[魔搭社区 Cyletix/cyime-model](https://www.modelscope.cn/models/Cyletix/cyime-model/files) 发布，包名 `com.cyletix.cyime`，签名证书 SHA-256：

`E0:D4:19:CB:FC:77:15:E0:BE:5B:D9:8E:7E:5A:26:AB:7D:14:7A:67:B1:5D:09:61:79:71:97:E6:C7:6C:05:E2`

GitHub 上有很多 fork 在发自己改过的安装包，有的也叫 CyIME、用和官方一样的版本号，还删掉了「非官方安装包」提示。别处下载的包，签名不是上面这一把就不是作者发布的，出了问题请找它的发布者。查签名可以用 MT 管理器之类的工具看安装包的「签名信息」。

**发布 fork 的请注意**：欢迎 fork 和修改（GPL-3.0）。对外发布安装包时请换成自己的应用名和包名，版本号不要用官方版本号，并在说明里写明是基于 CyIME 的修改版、改了什么，免得用户把问题算到 CyIME 头上。

<details>
<summary>安装失败、谷歌开发者验证、从旧版迁移</summary>

**安装失败时，先看系统安装器弹窗的原文。**

- **「安装包缺乏开发者证书」或「未包含任何证书」**　华为、三星、vivo 上都有人遇到过。安装包本身签名没问题，原因还在查。用户试过管用的办法有两个：删掉已下载的安装包，重新下载再装，可能要多试一两次；或者用 MT 管理器打开安装包安装。[官方发布文件](https://github.com/Cyletix/CyIME/releases/latest)
- **「不允许此来源安装应用」**　在手机设置里搜索「安装未知应用」，只给实际打开官方 APK 的浏览器或文件管理器开启安装权限。[vivo 安装说明](https://kefu.vivo.com.cn/robot/imgmsgData/e61815a2c963482ebbaf71a4adebb160/index_1.html)
- **「与已安装应用签名不一致」**　保留旧版和词库，先核对旧版的下载渠道。覆盖更新要求签名兼容，卸载会清除应用数据。[Android 应用签名说明](https://developer.android.com/studio/publish/app-signing)

如果官方包仍被拦截，请附上**系统安装失败弹窗**、机型和系统版本、APK 文件名和下载来源，并注明是首次安装还是覆盖更新。[反馈安装问题](https://github.com/Cyletix/CyIME/issues)

> 带谷歌服务的手机（三星、海外版机型等）从 2027 年起安装未在谷歌登记的应用要先开一次「高级安装」，国行手机和 adb 安装不受影响，见 [谷歌开发者验证与安装](docs/android-developer-verification.md)。

> 从旧版 `com.kingzcheung.xime` 迁移：安装身份已独立为 `com.cyletix.cyime`，系统当作新应用，可以并存，旧版数据不会自动继承。

</details>

## 功能

下面写「默认关」的功能要在设置里自己打开。

**中文**

- 全拼 26 键、九键、14 键，词库用雾凇拼音；可下载整句模型（九键、14 键、26 键、双拼都用），长句逐键选词。
- 双拼：内置小鹤、首道、自然码、智能ABC、拼音加加、微软双拼，可以复制修改或新建自己的方案；每个双拼方案都有 14 键版本，小鹤、首道和自建方案另有九键版本（默认关）。
- 笔画、仓颉五代、仓颉速成、注音大千键盘随包，五笔 86、五笔 98 在「扩展 › 方案」下载（约 2 MB），都在「语言与方案」里启用。
- 繁体输出（按台湾用字，默认关）、模糊音（默认关）、生僻字（默认关）、中英混输（默认关）、中文滑行输入（默认关）。
- 候选可显示拼音或中英释义；26 键能纠正多打、少打的字母，纠错候选不抢第一位。
- 词库页：自己的短语、导入 TXT／搜狗／QQ／Rime 词库、删掉的候选、查词；带动漫、游戏、编程、数学等分类词库（默认关）。
- 选词用固定测试集检查：题目主要取自公开的短信和对话语料，只用来打分，不参与训练和调参。
- 改词库、解码或排序时，首选率和每键耗时都和上一版对比，任一项超出允许范围就不合入。

**多语言**

- 英文：整词补全、滑行输入。
- 日语：罗马字 26 键和假名键盘，词库来自 rime-jaroomaji。
- 西班牙语：带 ñ、长按出重音字母、词表补全（默认关）。
- 德语、法语、意大利语、俄语、韩语、越南语、马来语：各有自己的键盘（默认关），在「语言与方案」里打开。

**手写、语音、文本表格识别**

- 手写：中文、英文、日语（假名和汉字）、数学公式（识别成 LaTeX）；中文、英文、日语一次可以写好几个字，支持 S Pen。
- 语音：本地离线识别，新装默认 SenseVoice（带标点、整句定稿）；下载 Paraformer 后边说边出字；另可下载 Zipformer、X-ASR、日语模型。长按空格按住说话。也可以填自己的在线识别接口，测试通过才会用。
- 拍照识字：在剪贴板里拍照或选图，离线识别出文字。

**实时字幕与无障碍**

- 把周围的话实时转成字幕，支持中文、英文、日语；自动分说话人，可以给说话人起名字。
- 后台浮窗、通话字幕、字幕记录（可搜索、分享，默认保留 3 天）、有人叫你名字时振动。桌面有单独的「字幕」图标。

**键盘与外观**

- 固定、悬浮、分体三种放法；悬浮键盘可以拖动、缩放、旋转；平板固定键盘可以从顶边把手拉成悬浮。
- 字母排列：QWERTY、Colemak、QWJRTK、Cyletix10、Typewise 风格蜂窝六边形，也可以自己排。
- 多套配色主题、玻璃效果、自己的图片做背景，按键形状可选圆角、方形、直角。
- 工具栏和菜单可以拖动排列；按键音、振动、滑动手势可调。
- 实体键盘：浮动候选栏、快捷键切换语言。

**剪贴板与同步**

- 剪贴板历史、固定、搜索、自定义分组，导出 TXT／Markdown／JSON；短信验证码在候选栏提示。
- 和 Windows 版 CyIME（还没公开）扫码配对后，两边剪贴板互相同步。
- Android 换机用手机 ZIP（包含自定义按键、符号预设、自建布局及其他设置）；只导出或迁移上下角标、滑动动作、固定符号栏和符号预设时，在「备份与恢复」用「自定义按键备份」（`.cyime-keys.json`）；和其他平台交换数据时，选择[跨端 JSON](docs/portable-backup.schema.json)，可以分别合并输入偏好、外观和个人数据。导出词库、短语、联想和选词记录前需开启「包含词库和学习记录」。
- 跨端 JSON 也可通过 WebDAV 手动上传和合并。文件未加密，不含账号、剪贴板和本机布局。导入新增的拼音词库后，到词库管理应用更改。

**扩展与设置**

- 设置搜索（认同义词、错别字、繁体字）、按设备推荐配置、性能档位。
- 扩展页可以下载输入方案和模型，也可以在插件市场按需安装 AI 翻译、帮写、智能回复和输入统计，或从文件导入 Lua 插件（`.xipk`）。

## 更多

- [使用说明](docs/usage.md)：各项功能在哪里设置、怎么用。
- [贡献](CONTRIBUTING.md)：先提 Issue，再提最小修改的 PR。
- 作者自己的前作：[Cyletix-Keyboard](https://github.com/Cyletix/Cyletix-Keyboard)（2024 年的键盘布局研究，Cyletix10 布局出自这里）、ASRInput（PC语音字幕软件，语音参数和矫正逻辑沿用此项目）。
- 社区 Linux 版：[tuxKOH/CyIME 的 linux-desktop-preview 分支](https://github.com/tuxKOH/CyIME/tree/feat/linux-desktop-preview)（IBus 拼音 + 电脑剪贴板，tuxKOH 维护）。欢迎 Linux 版本的魔改，但由于本人精力有限，暂时不会维护 Linux 版本。

<details>
<summary>构建</summary>

```bash
# 克隆项目（含子模块）
git clone --recursive https://github.com/Cyletix/CyIME.git

# 已克隆过则初始化子模块
git submodule update --init --recursive

# 调试包 / 发布包
./gradlew assembleDebug
./gradlew assembleRelease

# 离线包（高敏感环境）：同发布包，但移除 INTERNET 权限，系统层面禁止联网
./gradlew assembleOffline
```

需要 JDK 17 和 NDK `29.0.14206865`。构建时会联网下载雾凇拼音、日语词库、笔画、仓颉码表和 sherpa-onnx 运行库，按记录的 SHA-256 校验后打进安装包。日常出包用仓库根目录的 `packager.cmd`（双击打开图形界面，带参数是命令行），预设见 `scripts/packager/config.json`；版本规则见 [打包与版本规则](docs/packaging.md)。

离线包 `assembleOffline` 在发布包基础上经 `app/src/offline/AndroidManifest.xml` 移除 `INTERNET` 权限，安装后由系统禁止一切联网：模型/词库下载、扩展商店、检查更新、在线语音、样本贡献、剪贴板同步均不可用，请配合完整版离线模型内置包使用，适合高敏感环境。

技术栈：Kotlin · Jetpack Compose · Material 3 · librime（JNI / C++）· ONNX Runtime · sherpa-onnx · OpenCV

源码包名 `com.kingzcheung.xime`、插件标识、`xime.yaml` / `xime.custom.yaml` 和扩展商店协议沿用早期命名，安装身份是 `com.cyletix.cyime`。取舍见 [命名与身份记录](docs/cyime-identity.md)。

</details>

## 鸣谢

CyIME 用到了下面这些项目、数据和模型，感谢作者们的工作。许可证全文和版权声明见 `app/src/main/assets/NOTICE.txt`、`app/src/main/assets/licenses/` 和各方案目录下的 NOTICE 文件；应用里在「设置 › 关于 › 鸣谢」和「开源许可证」。

| 项目 | 作者 | 用途 | 许可证 |
| --- | --- | --- | --- |
| [Xime](https://github.com/ximeiorg/Xime) | Kingz Cheung | CyIME 基于 Xime 2.8.5 版本开发 | GPL-3.0 |

核心依赖：[librime](https://github.com/rime/librime)、[雾凇拼音](https://github.com/iDvel/rime-ice)、[sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx)、[SenseVoice](https://github.com/FunAudioLLM/SenseVoice)、[Paraformer](https://github.com/modelscope/FunASR)、[ochwpro](https://www.modelscope.cn/models/bikeand/ochwpro)、[PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR)、[ONNX Runtime](https://github.com/microsoft/onnxruntime)、[LCCC](https://github.com/thu-coai/CDial-GPT)。

<details>
<summary>完整清单（含作者、用途和许可证）</summary>

### 输入引擎

| 项目 | 作者 | 用途 | 许可证 |
| --- | --- | --- | --- |
| [librime](https://github.com/rime/librime)（经 [ximeiorg/librime](https://github.com/ximeiorg/librime)） | 佛振（lotem）及 Rime 社区 | 输入引擎 | BSD-3-Clause |
| [librime-lua](https://github.com/hchunhui/librime-lua) | hchunhui | 方案里的 Lua 脚本 | BSD-3-Clause |
| [librime-octagram](https://github.com/lotem/librime-octagram) | 佛振（lotem） | 九键语法模型 | GPL-3.0 |
| [librime-predict](https://github.com/rime/librime-predict) | Rime | 联想 | BSD-3-Clause |
| [OpenCC](https://github.com/BYVoid/OpenCC) | BYVoid（Carbo Kuo） | 简繁转换 | Apache-2.0 |
| [Boost](https://www.boost.org) | Boost 社区 | librime 依赖 | BSL-1.0 |
| [glog](https://github.com/google/glog) | Google | librime 依赖 | BSD-3-Clause |
| [yaml-cpp](https://github.com/jbeder/yaml-cpp) | Jesse Beder | librime 依赖 | MIT |
| [LevelDB](https://github.com/google/leveldb) | Google | librime 依赖 | BSD-3-Clause |
| [marisa-trie](https://github.com/s-yata/marisa-trie) | Susumu Yata | librime 依赖 | BSD-2-Clause 或 LGPL-2.1 |
| [Snappy](https://github.com/google/snappy) | Google | librime 依赖 | BSD-3-Clause |

### 词库与方案

| 项目 | 作者 | 用途 | 许可证 |
| --- | --- | --- | --- |
| [雾凇拼音](https://github.com/iDvel/rime-ice) | iDvel（Dvel） | 全拼、小鹤双拼、九键、14 键的词库和方案 | GPL-3.0 |
| [万象语言模型](https://github.com/amzxyz/RIME-LMDG) | amzxyz | 九键语法增强（可下载） | CC BY 4.0 |
| [rime-wubi](https://github.com/kingzcheung/rime-wubi)（fork 自 [rime-wubi86-jidian](https://github.com/KyleBing/rime-wubi86-jidian)） | kingzcheung；KyleBing | 五笔 86 方案、手写的五笔反查 | Apache-2.0 |
| [rime-wubi98](https://github.com/cz-archive/rime-wubi98) | cz-archive | 五笔 98（可下载） | GPL-3.0 |
| [ChaiPUA 字体](https://github.com/tansongchen/input) | 谭淞宸（tansongchen） | 显示五笔字根等扩展区字符 | 未标明 |
| [遍黑体 Plangothic](https://github.com/Fitzgerald-Porthmouth-Koenigsegg/Plangothic-Project) | Plangothic Project | 补字字体（改名 CyIME Han Ext）：手机字体没有的扩展区字（𰻝 biang 等）在候选里正常显示 | SIL OFL 1.1 |
| [rime-stroke](https://github.com/rime/rime-stroke) | 四季的風、雪齋、Kunki Chou、宋天 | 笔画方案 | LGPL-3.0 |
| [Cangjie5](https://github.com/Jackchows/Cangjie5) | Jackchows；倉頡之友·馬來西亞 | 仓颉五代码表 | MIT |
| [rime-cangjie](https://github.com/rime/rime-cangjie)、[rime-bopomofo](https://github.com/rime/rime-bopomofo) | Rime | 仓颉、注音方案的写法参照 | LGPL-3.0 |
| [小麦注音](https://github.com/openvanilla/McBopomofo) | OpenVanilla | 台湾词、读音和词频 | MIT |
| [rime-jaroomaji](https://github.com/lazyfoxchan/rime-jaroomaji) | lazy fox chan | 日语方案和词库 | Apache-2.0（词库另附 Mozc、JMdict 许可） |
| [FrequencyWords](https://github.com/hermitdave/FrequencyWords) | Hermit Dave | 西班牙语补全词表 | MIT；词表 CC BY-SA 4.0 |
| [搜狗细胞词库](https://pinyin.sogou.com/dict/) | 搜狗及词库作者 | 分类词库（应用内从搜狗下载） | 版权归原作者 |

### 候选释义

| 项目 | 作者 | 用途 | 许可证 |
| --- | --- | --- | --- |
| [ECDICT](https://github.com/skywind3000/ECDICT) | skywind3000（Linwei） | 英→中释义 | MIT |
| [CC-CEDICT](https://www.mdbg.net/chinese/dictionary?page=cc-cedict) | MDBG | 中→英释义 | CC BY-SA 4.0 |
| [opus-mt-zh-en](https://huggingface.co/Helsinki-NLP/opus-mt-zh-en) | Helsinki-NLP | 常见短语的参考译文（电脑上离线生成） | CC BY 4.0 |

### 语料（训练 CyIME 自己的模型）

| 语料 | 作者 | 用途 | 许可证 |
| --- | --- | --- | --- |
| [LCCC](https://github.com/thu-coai/CDial-GPT) | 清华大学 CoAI 小组 | 整句模型、联想底表、26 键词频 | MIT |
| [OpenSubtitles](https://opus.nlpl.eu/OpenSubtitles/corpus/version/OpenSubtitles) | opensubtitles.org；OPUS | 整句模型、联想底表的口语部分 | 未标明 |
| [Tatoeba](https://tatoeba.org/) | Tatoeba 贡献者 | 英文滑行和下一词的词频、词对（只存统计） | CC BY 2.0 FR |
| [Taskmaster-1](https://github.com/google-research-datasets/Taskmaster) | Google | 英文滑行和下一词的口语词对（只存统计） | CC BY 4.0 |
| [MathWriting](https://github.com/google-research/google-research/tree/master/mathwriting) | Google | 公式手写模型 | CC BY-NC-SA 4.0 |

### 语音

| 项目 | 作者 | 用途 | 许可证 |
| --- | --- | --- | --- |
| [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) | k2-fsa（新一代 Kaldi） | 语音识别、断句、声纹运行库和模型导出 | Apache-2.0 |
| [Silero VAD](https://github.com/snakers4/silero-vad) | Silero | 语音断句 | MIT |
| [SenseVoice](https://github.com/FunAudioLLM/SenseVoice) | 阿里巴巴 FunAudioLLM | 多语言识别、整句定稿 | FunASR 模型许可（需署名） |
| [Paraformer](https://github.com/modelscope/FunASR) | 阿里巴巴达摩院 FunASR | 中英流式识别 | Apache-2.0 |
| [Zipformer 中文](https://github.com/k2-fsa/sherpa-onnx) | k2-fsa | 中文流式识别 | Apache-2.0 |
| [X-ASR zh-en](https://huggingface.co/GilgameshWind/X-ASR-zh-en) | GilgameshWind | 中文整句定稿（可下载） | Apache-2.0 |
| [ReazonSpeech k2 v2](https://huggingface.co/reazon-research/reazonspeech-k2-v2) | Reazon Research | 日语识别 | Apache-2.0 |
| [3D-Speaker CAM++](https://github.com/modelscope/3D-Speaker) | 阿里巴巴 3D-Speaker | 字幕区分说话人 | Apache-2.0 |

### 手写与识字

| 项目 | 作者 | 用途 | 许可证 |
| --- | --- | --- | --- |
| [ochwpro](https://www.modelscope.cn/models/bikeand/ochwpro) | bikeand | 中文手写识别 | MIT |
| [Make Me a Hanzi](https://github.com/skishore/makemeahanzi) | Shaunak Kishore | 生僻字模板的笔顺、部件（电脑上离线生成） | Arphic；字典 LGPL-3.0 |
| [AnimCJK](https://github.com/parsimonhi/animCJK) | parsimonhi | 生僻字模板的笔顺（电脑上离线生成） | Arphic |
| [cjkvi-ids](https://github.com/cjkvi/cjkvi-ids) | CJKVI（数据源自 CHISE） | 生僻字按部件拼笔顺（电脑上离线生成） | GPL-2.0 |
| [KaTeX](https://github.com/KaTeX/KaTeX) | KaTeX 作者 | 显示手写公式 | MIT |
| [PaddleOCR PP-OCRv5](https://github.com/PaddlePaddle/PaddleOCR) | PaddlePaddle | 拍照识字模型 | Apache-2.0 |
| [RapidOCR](https://github.com/RapidAI/RapidOCR) | RapidAI | 识字模型的 ONNX 版本 | Apache-2.0 |
| [OpenCV](https://github.com/opencv/opencv) | OpenCV | 拍照识字的图像处理 | Apache-2.0 |

### 翻译与推理

| 项目 | 作者 | 用途 | 许可证 |
| --- | --- | --- | --- |
| [ONNX Runtime](https://github.com/microsoft/onnxruntime) | Microsoft | 手写、联想、识字等模型推理 | MIT |
| [slimt](https://github.com/jerinphilip/slimt) | Jerin Philip；David Ventura | 离线翻译引擎 | GPL-2.0 |
| [Firefox 翻译模型](https://github.com/mozilla/translations) | Mozilla | 中英、英日离线翻译，中日互译在本机经英语中转（可下载） | MPL-2.0 |
| [UER-py](https://github.com/dbiir/UER-py) 中文 RoBERTa | UER 团队 | 九键整句打分（已停用，词表仍在包里） | Apache-2.0 |

### Android 库

| 项目 | 作者 | 用途 | 许可证 |
| --- | --- | --- | --- |
| [Kotlin](https://kotlinlang.org)、[kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization) | JetBrains | 开发语言、数据读写 | Apache-2.0 |
| [Jetpack Compose 与 AndroidX](https://developer.android.com/jetpack/androidx)（含 CameraX、Room） | Google | 界面、相机、数据库 | Apache-2.0 |
| [Material Components](https://github.com/material-components/material-components-android) | Google | 界面控件 | Apache-2.0 |
| [OkHttp](https://github.com/square/okhttp) | Square | 下载 | Apache-2.0 |
| [Coil](https://github.com/coil-kt/coil) | Coil 作者 | 图片加载 | Apache-2.0 |
| [kaml](https://github.com/charleskorn/kaml) | Charles Korn | 读写 YAML | Apache-2.0 |
| [ZXing](https://github.com/zxing/zxing) | ZXing 作者 | 配对二维码 | Apache-2.0 |
| [exp4j](https://github.com/fasseg/exp4j) | Frank Asseg | 计算器 | Apache-2.0 |
| [Apache Commons Compress](https://commons.apache.org/proper/commons-compress/) | Apache 软件基金会 | 解压 | Apache-2.0 |
| [LuaJ](https://github.com/luaj/luaj) | LuaJ 作者 | 插件运行时 | MIT |
| [sora-editor](https://github.com/Rosemoe/sora-editor) | Rosemoe | 方案文件编辑器 | LGPL-2.1 |

### 设计参考

| 产品 | 参考内容 |
| --- | --- |
| [三星键盘](https://www.samsung.com/) | 键盘整体的交互和外观 |
| [Gboard](https://play.google.com/store/apps/details?id=com.google.android.inputmethod.latin) | 键盘交互和外观，如大屏工具栏 |
| [首道双拼](https://sspai.com/post/108949) | 内置双拼方案 |
| [小鹤双拼/音形](https://flypy.cc/) | 内置双拼方案 |
| 自然码 | 内置双拼方案 |
| 微软双拼 | 内置双拼方案 |
| 智能ABC | 内置双拼方案 |
| 拼音加加 | 内置双拼方案 |
| [Colemak](https://colemak.com/) | Colemak 字母布局 |
| [Typewise](https://www.typewise.app/) | 蜂窝六边形布局 |

</details>

## 许可证

[GPLv3](LICENSE)。CyIME 自 2026-09-21 起基于 [Xime](https://github.com/ximeiorg/Xime)（GPL-3.0）独立开发，源文件中原有的版权声明照常保留。第三方组件、数据和模型按各自的许可证分发，见上面的鸣谢和 `app/src/main/assets/NOTICE.txt`。注意公式手写模型的训练数据 MathWriting 为 CC BY-NC-SA 4.0，不能用于商业用途。

## 支持作者

CyIME 输入法是我空闲时间制作的一款输入法, 遵循GPL协议, 所以此项目永久免费开源, 并且此项目的任何fork项目也同样必须开源.

如果它帮到了你, 愿意的话可以请我喝杯咖啡, 用来支付agent开销 模型训练和个人测试的时间开销, 感谢支持, 不打赏也完全没关系, 欢迎反馈问题, 同样是很大的支持

我的[爱发电](https://afdian.com/a/cyletix)账号已通过认证。你可以在爱发电支持我，也可以用支付宝扫个人收款码，或用微信扫赞赏码。

支付宝

<img src="docs/images/alipay.jpg" alt="作者的支付宝个人收款码" width="240">

微信赞赏

<img src="docs/images/wechat-zanshang.png" alt="作者的微信赞赏码" width="240">

海外也可以通过 [Ko-fi](https://ko-fi.com/cyletix) 支持我。
