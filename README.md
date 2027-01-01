<div align="center">
  <img src="docs/ripple-bubbles.png" width="138" alt="披着蓝色斗篷的小水獭泡泡正在吹泡泡">
  <h1>Echo Android · Flip5 外屏版</h1>
  <p>一只住在手机屏幕上、会记住你喜好的小水獭。</p>
  <p>Offline-first Android companion with local memory, touch interaction and a reusable animation rig.</p>
  <p><a href="BUILDING.md">构建安装</a> · <a href="docs/characters.md">制作角色</a> · <a href="docs/privacy.md">隐私与自托管</a> · <a href="LICENSE">MIT</a></p>
</div>

## 在 Flip5 外屏上使用泡泡

**[下载 7.2-community-flip5.1 安装包和校验文件](https://github.com/hughs-spec/Echo-Android/releases/tag/v7.2-community-flip5.1)** · [通用社区版](https://github.com/hughs-spec/Echo-Android/tree/main)

这个版本面向 Galaxy Z Flip5 美版 **SM-F731U** 的 748 × 720 外屏，适合主要在合盖状态使用的手机。悬浮窗固定在匹配的外屏，不会随展开自动转到内屏。其他型号或未检测到该外屏时保留系统默认显示行为。

1. 安装 ARM64 APK，在支持外屏启动应用的桌面中打开 **Echo Community · Flip5**。
2. 进入右上角设置，开启悬浮桌宠并允许「显示在其他应用上层」。触摸和拖动无需麦克风或无障碍权限。三星系统仍可能限制某些应用或权限页面在外屏打开。
3. 回到桌面，轻触泡泡或把它拖到边缘。想把它拉回来，从露出的身体向内拖。输入文字时，键盘会盖在桌宠上方，Echo 内剩余空间过小时会收起悬浮麦克风。

外屏版与通用社区版、正式版分别保存数据。建议一次只打开一只悬浮桌宠。这个预览版完成了构建、签名和包内容检查。相同的外屏适配已在另一角色版本上实测，泡泡安装包尚未单独上机。

## 和泡泡一起找海

在「记忆」里说 **记住我喜欢海边**。下次问 **你还记得我喜欢什么吗？**，泡泡会从本机记忆里找答案。等它摊开藏宝图，说 **带我一个**，再选 **沿着河走** 或 **飞过去**，看看故事会怎么继续。

<p align="center">
  <img src="docs/together.png" width="295" alt="记忆页里，泡泡回忆起用户喜欢海边，邀请用户选路">
  &nbsp;
  <img src="docs/settings-lower.png" width="295" alt="角色设置页，展示泡泡的介绍、互动提示和本机记忆选项">
</p>

以上为 Android API 35 的 Robolectric 模拟画面，使用示例对话。

- **桌面互动**　轻触、拖动、靠边停留。泡泡会自己看书、翻地图、折纸飞机、喝茶或吹泡泡。
- **记忆与文件**　用文字管理喜好和长期记忆，回看聊天，导入资料，搜索文件内容。图片文字识别支持简体中文和英文。
- **语音**　长按麦克风输入普通话。朗读依赖设备可用的离线语音。应用支持中文和日语界面。
- **可选扩展**　自定义骨骼、动作、角色和对话。开发者也可以接入自己管理的对话与搜索服务。

## 跑起来

需要 JDK 17、Python 3.9+、Android SDK 35 和一台 Android 8.0 以上的 ARM64 设备。首次构建会从上游下载依赖和模型。详见[环境与依赖说明](BUILDING.md)。

```sh
git clone --branch flip5-cover https://github.com/hughs-spec/Echo-Android.git
cd Echo-Android
python3 scripts/prepare.py
python3 scripts/check.py
./gradlew :app:assembleDebug
```

Windows PowerShell 下使用 `python` 和 `.\gradlew.bat`。生成的调试包位于 `app/build/outputs/apk/debug/app-debug.apk`。安装后打开 **Echo Community**，在设置中开启屏幕桌宠，按系统提示允许悬浮窗。只想试记忆问答时，直接在首页输入即可。

## 社区版的范围

这里发布的是 **7.2-community-flip5.1** 安卓客户端。默认构建没有申请联网权限，无需激活码。离线回复依靠本地规则和资料检索，未内置通用大语言模型。

社区版提供原创角色泡泡及其[绘制源码](art/Ripple.java)。正式版的角色原画、私有后台、管理功能、签名密钥和分发渠道均未打包。想扩展对话能力可阅读[自托管接口约定](docs/privacy.md#自托管接口)。

## 参与开发

修改后运行 `python3 scripts/check.py` 和 `./gradlew :app:assembleDebug :app:lintDebug`。提交动作变更时，欢迎附上触发步骤及效果预览。报告问题时请先删去真实对话、文件内容、账号和访问凭据。

本项目原创代码和泡泡素材使用 [MIT 许可证](LICENSE)。Gradle Wrapper 和第三方依赖、模型沿用各自的许可证，详见[依赖清单](BUILDING.md#依赖和校验)与[第三方声明](app/src/main/assets/licenses/NOTICE.txt)。
