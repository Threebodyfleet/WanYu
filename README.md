# 腕语 WanYu · 三星手表端 GPT

**抬腕问 GPT，转动表圈读回答，还能把建议变成手表上的操作。**

腕语是一款为三星 Galaxy Watch 独立开发的开源 GPT 客户端，面向 **One UI 8 Watch 及以上**。用现有的 ChatGPT 账号完成套餐授权后，手表就能独立联网，直接向 OpenAI 提问。无需单独配置 API Key，也无需手机或电脑转发。1.3 新增「手表助手」，可以在未登录时使用本机指令。

[下载最新版本](https://github.com/Threebodyfleet/WanYu/releases/latest) · [Windows 安装助手](https://github.com/Threebodyfleet/WanYu/releases/latest/download/WanYu-Setup.exe) · [手表 APK](https://github.com/Threebodyfleet/WanYu/releases/latest/download/WanYu.apk) · [离线图文教程](https://github.com/Threebodyfleet/WanYu/releases/latest/download/WanYu-Guide.html)

<p align="center">
  <img src="docs/home.png" width="29%" alt="点麦克风用中文提问">
  <img src="docs/answer.png" width="29%" alt="在圆屏上阅读关于白天能否看见月亮的示例回答">
  <img src="docs/follow-up.png" width="29%" alt="在回答底部继续追问或朗读">
</p>

白天抬头看见月亮，点一下手表上的麦克风，问「为什么白天也能看见月亮？」转动表圈看回答，或者点朗读。想知道更多，接着问「那什么时候最容易看到？」就行。腕语会带上最近六轮问答的上下文。

首次授权需要 Windows 助手。在线使用取决于[账号和所在地区](#账号与地区)。上图来自模拟测试，展示的是内置问答示例。腕语是第三方应用，与 OpenAI 和三星均无隶属关系。

## 让 GPT 和手表应用一起工作

<p align="center">
  <img src="docs/assistant.png" width="29%" alt="手表助手提供说指令、打字、快捷操作与全部应用">
  <img src="docs/steps.png" width="29%" alt="蓝牙设置和计时 25 分钟分步确认">
  <img src="docs/timer.png" width="29%" alt="单独预览三分半倒计时">
</p>

打开「手表助手 → 说指令」或「打字」，试试 **「打开勿扰设置，然后计时 25 分钟」**。先点第一步，在系统中调整勿扰，再返回腕语点第二步，核对时长并提交给时钟。每组最多四步，按你选择的顺序逐项确认。常用组合可点「存为常用指令」，最多保存六条。下次从「常用指令」打开即可预览。

| 你可以说 | 手表会怎么做 |
| --- | --- |
| 打开三星健康、打开天气 | 在手表上按名称查找，确认后打开。如果没找到，可在「全部应用」里选择。 |
| 查看电量、现在几点了 | 显示时间、日期、电量、充电状态、可用空间和省电状态。 |
| 倒计时三分半、明早七点半的闹钟 | 把时长或下一次响铃时间交给系统时钟，请在时钟里核对。 |
| 打开蓝牙设置、调节亮度 | 跳到相应的设置页。缺少专用入口时尝试打开系统设置。 |
| 暂停音乐、下一首、调小音量 | 向媒体播放器发送按键，或将媒体音量调低一格。 |
| 添加日程明天下午三点读书、地图搜索人民公园 | 打开 30 分钟的日程草稿或地图搜索，之后由你保存或选择目的地。 |
| 打开电话、写短信 | 打开拨号盘或短信编辑页。也可输入号码，最后由你拨出或发送。 |

**让 GPT 规划。** 在助手里说「我想专心复习半小时，怎么安排？」若本机没有识别出指令，可以点「让 GPT 规划」。已有回答可点「交给手表」。核对文字后点「发送并规划」，腕语会检查建议，只展示支持的操作。GPT 无法直接执行指令。规划只使用本次提交的文字，不上传手表应用列表。

**与其他应用分享。** 支持系统分享菜单时，可将纯文本分享给腕语，预览后再决定是否交给 GPT 总结。也可分享单条 GPT 回答或已存入系统图库的 PNG。在「手表状态」里点「请 GPT 给建议」可先查看将发送的状态信息。这两种单独的问答不带入原有对话。

**双击主页键启动。** 在「手表助手 → 按键与启动」选择「启动时进助手」。若当前固件允许，可按[三星按键设置说明](https://www.samsung.com.cn/support/mobile-devices/how-to-customize-the-home-key-settings-on-my-samsung-galaxy-watch/)把主页键双击操作设为腕语。无需常驻监听。部分固件会限制按键映射、系统设置页或跨应用操作。接收应用决定是否响应，看到「已请求」后请在目标应用中确认结果。

## 安装与更新

1. 在 Windows 上打开 `WanYu-Setup.exe`。助手已包含签名 APK。可先用 `Get-FileHash .\WanYu-Setup.exe` 对照同一版本的 `SHA256SUMS.txt`。Windows 程序没有发行商签名。
2. 让电脑和手表连上同一个可信 Wi-Fi。按助手指引在手表开启无线调试，输入配对页的地址和六位码，再填无线调试主页的连接端口。
3. 点「安装到手表」。**从 1.0、1.1 或 1.2 升级时请保留旧版**。「仅登录」会跳过更新。原有登录仍有效时，选「完成安装，断开连接」。
4. 首次授权时，在电脑和手表上核对四位字符，在浏览器中的 OpenAI 官方页面登录。结束后关闭无线调试和 ADB 调试。只想体验界面时，可以直接在手表上选「本地体验」。

已有 ADB 时可用 `adb -s 手表IP:连接端口 install -r WanYu.apk`。首次登录和重新授权仍需要 Windows 助手。请勿向他人提供配对码、登录回调地址或令牌。

## 在手表上使用 GPT

- **切换模型**　点「更多选项 → 选择模型」，从当前 ChatGPT 账号可用的模型中选择。默认使用列表中的第一个模型。
- **语音和键盘**　说完先确认识别结果，再发送给 GPT。回答会逐步显示。中文语音输入和朗读依赖手表的系统服务，也可以直接打字。
- **表圈**　转动实体表圈，或在支持并启用了触控表圈的机型上沿屏幕边缘滑动。点「更多选项 → 表圈速度」选择慢速、标准或快速。也可直接上下滑动阅读。
- **省电**　等待问答、画图或授权时，应用最多主动保持亮屏 30 秒。手表报告息屏或低功耗显示状态时，应用隐藏内容并停止朗读。实际亮屏时间由系统设置决定。

三星 [Watch8 系列](https://news.samsung.com/us/samsung-galaxy-watch8-series-ultra-comfort-from-sleep-to-workout/)使用 One UI 8 Watch 和 Wear OS 6，[Watch9 与 Ultra2](https://news.samsung.com/global/samsung-galaxy-watch-ultra2-and-watch9-your-health-companion-on-the-wrist/)使用 One UI 9 Watch 和 Wear OS 7。应用不限制型号或最高系统版本，不支持 Tizen。已做 Android 16 和 17 模拟测试，尚未在三星实表上逐款验证。具体范围见[兼容性记录](docs/TESTING.md)。

## 账号与地区

应用遵循 [Sign in with ChatGPT 个人和开源工具流程](https://developers.openai.com/siwc/token-sharing-open-source)。使用需要账号具备相应的套餐用量授权，且手表能在[支持的地区](https://help.openai.com/en/articles/7947663)直接连接 OpenAI。中国大陆目前不在服务支持地区名单内，在国行手表上仍可使用手表助手的本机指令和本地示例。无需自行配置 API Key。授权不会导入 ChatGPT 的对话或记忆。可以在 [ChatGPT 设置](https://chatgpt.com/settings/usage)查看用量和限制。

## 在手表上画图

<p align="center">
  <img src="docs/coastview.png" width="32%" alt="内置示例，海边落日插画">
  <img src="docs/foxview.png" width="32%" alt="内置示例，透明小狐狸图标">
</p>

首页点「画图」后说出或输入画面，选择插画或透明图标，再点「开始画图」。也可以直接说「帮我画一只橙色的小狐狸」。按图放大，转动表圈或用双指缩放，放大后可拖动细看。点「保存 PNG」后在「我的画作」查看最近 60 张。本地体验内提供海边落日和小狐狸两份预设绘图数据，供离线验证保存。

根据 [OpenAI 对这类授权的功能说明](https://developers.openai.com/siwc/token-sharing-open-source/preview-limitations)，套餐授权暂不支持原生图像生成工具。本应用向选中的文本模型提交独立的绘图描述，消耗现有套餐的用量。ArtRequest.java 请求 JSON 形状指令。Drawing.java 校验大小、层数、颜色、几何参数和路径后，在手表用 Android Canvas 绘制 1024 × 1024 插画。不能生成写实照片。模型可能返回无效数据，此时会提示用户修改描述，不会自动重试或保存。

本应用只保存用户主动点击保存的图片。Pictures.java 通过 MediaStore 将 PNG 写入 Pictures/WanYu。若系统图库不可用，保存在应用目录下。最近画作按设备显示，清除聊天或退出登录不会移除已保存的作品。卸载应用会删除应用内保存的文件。公开图库内的文件可能在卸载后保留。

## 从源码构建

需要 Windows、JDK 17 或更高版本、Python 3.10 或更高版本、Android SDK Platform 37.2、Build Tools 37.0.0 和 .NET Framework 4.8。设置 `ANDROID_HOME` 或传入 SDK 目录。JDK 的 java、javac、jar 和 keytool 应在 PATH 中。源码已包含图标。

```powershell
python build.py --sdk "C:\Android\Sdk" --desktop
```

生成 `build/WanYu.apk`、`build/WanYu-Setup.exe`。仅编译 APK 时省略 `--desktop`。无需 Gradle 和第三方 Android 运行库。每个新构建目录会在 `build/keys` 创建自己的本地签名密钥和密码文件。请保密并备份该目录，不要将其放入分发包。使用不同密钥的构建无法直接覆盖安装，卸载会删除本机授权。

## 工作方式

- 手机和电脑都不承担聊天转发。安装助手调用 Google ADB，通过配对后的设备通道创建临时反向端口映射。助手仅监听电脑的 IPv4 回环地址。核对码只用来核对当前设备。
- 腕表生成每次授权的新 state、nonce 和 PKCE 验证值。电脑使用系统浏览器打开官方登录页，将一次性回调传回腕表。手表通过 HTTPS 换取令牌，验证签名和身份。助手不接收访问令牌或刷新令牌。
- `Vault.java` 使用 Android Keystore 和 AES-GCM 保存账号记录，按注册 ID 分开。选择退出登录时应用尝试撤销会话并清除本地令牌，保留再次登录用的注册标识和账号标签。彻底移除本机数据请清除应用数据。请在 ChatGPT 设置中管理授权。
- `Plan.java` 和 `Live.java` 按账号读取模型目录，请求公开的 Responses 接口，设定 store=false、stream=true。手表仅在内存保留至多六轮，下一轮提交必要的上下文。没有分析 SDK 或单独聊天服务器。语音识别和朗读由用户的系统服务处理，可能联网。
- `Command.java` 解析中文指令并检查 GPT 返回的操作建议。`Assistant.java` 提供预览和确认，`WatchBridge.java` 通过 Android [公开应用入口](https://developer.android.com/guide/components/intents-common)、[时钟接口](https://developer.android.com/reference/android/provider/AlarmClock)及[系统分享](https://developer.android.com/training/sharing/send)调用接收应用。应用只查询[可从启动器打开的入口](https://developer.android.com/training/package-visibility/declaring)，不读取其他应用界面、通知、通讯录或短信。
- 除联网外，1.3 增加向时钟提交任务和调整媒体音量的权限。收藏仅在本机保存规范化的操作名称和计时时长，不能收藏电话、短信、地点、日程、具体闹钟或带备注的计时。可在「常用指令」里移除。未完成的步骤仅在当前进程内保留。
- Windows 助手从 Google 官方地址获取 Platform-Tools 37.0.4，核对整个 ZIP 和三个执行文件的 SHA-256。若旁边已有同版本、哈希一致的 platform-tools 目录，会直接使用。没有 Windows 代码签名证书，构建过程只签名 APK。工具下载地址和哈希在 desktop/Installer.cs。

## 复测

使用 JDK 21 或更高版本。在源码目录运行以下命令。第一次 UI 测试需从 Maven Central 和 Google Maven 下载约 675 MB 的依赖。脚本会检查依赖的 SHA-256。再次测试时可省略 `--download`。

```powershell
Invoke-WebRequest "https://repo.maven.apache.org/maven2/org/json/json/20250517/json-20250517.jar" -OutFile json-20250517.jar
python tests/run.py json-20250517.jar
python tests/ui.py --download
```

测试覆盖随机生成的 RSA 签名、授权状态、协议错误、凭据轮换、流式回答、模型过滤、上下文边界、地址校验、跨进程登录回调、本机指令、分步确认和跨应用分享。不会连接真实账号。`tests/ui.py` 运行 Robolectric 4.18.1 的 API 36 和 37 界面测试。模拟图在 `build/screens/`。测试用内存对象代替系统密钥库，测试资源与依赖均不打入 APK。Windows 安装界面可用 `tests/Render.cs` 检查。

## 开源许可

腕语采用 [MIT 许可](LICENSE.txt)。Android SDK Platform-Tools、Microsoft .NET、操作系统和第三方服务适用各自的条款。

## 参考

[三星手表无线调试](https://developer.samsung.com/health/sensor/guide/connect-watch.html) · [授权协议](https://developers.openai.com/siwc/token-sharing-open-source/sign-in) · [模型与回答](https://developers.openai.com/siwc/token-sharing-open-source/models-and-inference) · [平台工具](https://developer.android.com/tools/releases/platform-tools)
