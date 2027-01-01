<div align="center">
  <img src="docs/ripple-bubbles.png" width="138" alt="披着蓝色斗篷的小水獭泡泡正在吹泡泡">
  <h1>Echo Android</h1>
  <p>一只住在手机屏幕上、会记住你喜好的小水獭。</p>
  <p>Offline-first Android companion with local memory, touch interaction and a reusable animation rig.</p>
  <p><a href="BUILDING.md">构建安装</a> · <a href="docs/characters.md">制作角色</a> · <a href="docs/privacy.md">隐私与自托管</a> · <a href="LICENSE">MIT</a></p>
</div>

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

## 小屏适配

**Echo 完整版从 7.4 起内置 Galaxy Z Flip5 外屏适配。** 按正常渠道更新即可，无需另装外屏包或手动切换。

- 在设置里开启「屏幕桌宠」，按系统提示允许悬浮窗。合盖并唤醒、解锁外屏后，桌宠会出现在外屏。展开并点亮内屏后，桌宠会跟着回来。两块屏幕分别记住拖动位置。
- 轻点互动，拖动换位置，长按角色说话。松开发送，上滑取消。切换屏幕时，桌宠会取消正在录制的语音。
- 小屏将「历史」「文件」「记忆」与搜索、设置排在同一行。适配以 Galaxy Z Flip5（SM-F731U，748 × 720 外屏）为基准。未识别到匹配外屏时使用主屏。外屏启动应用仍受系统和桌面限制。

此说明适用于完整版。此前使用原包名的 7.2 外屏版可直接覆盖升级。旧的 **Echo Community · Flip5** 预览版已停止单独分发，和完整版使用不同包名，本地数据不会自动迁移。本仓库主分支仍为 7.2 社区版。

## 跑起来

需要 JDK 17、Python 3.9+、Android SDK 35 和一台 Android 8.0 以上的 ARM64 设备。首次构建会从上游下载依赖和模型。详见[环境与依赖说明](BUILDING.md)。

```sh
git clone https://github.com/hughs-spec/Echo-Android.git
cd Echo-Android
python3 scripts/prepare.py
python3 scripts/check.py
./gradlew :app:assembleDebug
```

Windows PowerShell 下使用 `python` 和 `.\gradlew.bat`。生成的调试包位于 `app/build/outputs/apk/debug/app-debug.apk`。安装后打开 **Echo Community**，在设置中开启屏幕桌宠，按系统提示允许悬浮窗。只想试记忆问答时，直接在首页输入即可。

## 社区版的范围

这里发布的是 **7.2-community** 安卓客户端。它有独立包名和数据空间，能与正式版共存。默认构建没有申请联网权限，无需激活码。离线回复依靠本地规则和资料检索，未内置通用大语言模型。

社区版提供原创角色泡泡及其[绘制源码](art/Ripple.java)。正式版的角色原画、私有后台、管理功能、签名密钥和分发渠道均未打包。想扩展对话能力可阅读[自托管接口约定](docs/privacy.md#自托管接口)。

## 参与开发

修改后运行 `python3 scripts/check.py` 和 `./gradlew :app:assembleDebug :app:lintDebug`。提交动作变更时，欢迎附上触发步骤及效果预览。报告问题时请先删去真实对话、文件内容、账号和访问凭据。

本项目原创代码和泡泡素材使用 [MIT 许可证](LICENSE)。Gradle Wrapper 和第三方依赖、模型沿用各自的许可证，详见[依赖清单](BUILDING.md#依赖和校验)与[第三方声明](app/src/main/assets/licenses/NOTICE.txt)。
