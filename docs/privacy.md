# 本机数据与自托管

## 默认构建

社区版无需账号。应用清单不申请 `INTERNET`，两个服务地址为空。首次**构建**会在开发电脑下载依赖，详情见[构建说明](../BUILDING.md)。安装后的应用使用本机规则、记忆和资料检索。

| 用途 | 何时需要 |
| --- | --- |
| 悬浮窗及前台服务 | 在其他应用上显示桌宠。关闭屏幕桌宠后仍可在应用里编辑记忆。 |
| 麦克风 | 按住说话时采集音频，在设备上识别普通话。文字输入无需麦克风。 |
| 通知和开机事件 | 展示运行状态、发送提醒及恢复已启用的功能。 |
| 桌面图标互动 | 用户自行开启无障碍服务后，读取小米桌面的图标信息用于定位动作。[服务配置](../app/src/main/res/xml/echo_home.xml)限定 `com.miui.home`，不申请截图或模拟手势能力。 |
| 文件 | 使用用户主动分享或选择的文件。图片可在设备上提取文字。 |

交互记录与导入的附件在应用本地加密保存。清空交互历史和管理长期记忆是两个操作。需要删除资料时，也要检查「文件」和「长期记忆」。朗读使用设备上的语音引擎，使用前请确认系统声线和周围环境适合播放。分享屏幕或截图时，桌宠气泡可能包含对话。

## 自托管接口

本节只适用于希望维护自己联网版本的开发者。仓库不提供运行中的服务或访问凭据。连接服务后，部分问题会离开设备，即使「开放模式」关闭，普通角色对话仍可能调用聊天服务。

1. 在自己的分支中编辑 [Community.java](../app/src/main/java/io/github/hughsspec/echo/Community.java)，设置同主机、同端口的两个不同 HTTPS 地址 `CHAT` 和 `SEARCH`。地址不能包含账号、口令、查询串或片段。
2. 在 [AndroidManifest.xml](../app/src/main/AndroidManifest.xml) 的 `<manifest>` 下增加 `<uses-permission android:name="android.permission.INTERNET"/>`。这是对默认离线策略的显式修改，`scripts/check.py` 的离线断言会检测出来。请在自有分支另行验证服务范围。
3. 仅在服务端保存模型供应商的密钥。客户端设置中输入由你的服务签发的 32 位访问码，字符范围为 `A-Z a-z 0-9 _ -`。验证会发送一句固定的测试问候。客户端有每日 100 次计数，服务端仍需独立做身份验证、配额控制和撤销管理。
4. 向使用者说明服务提供方、数据发送范围和保留期限。请勿记录访问码、消息正文或文件片段。

### 协议

两条路径都接收 HTTP POST，内容为 UTF-8 JSON。访问码通过 `X-Echo-Key` 请求头传递。成功返回 HTTP 200，响应上限为 192 KiB。

**CHAT** 接收消息数组。实际请求可能包含角色设定、状态、近期对话和相关本机资料片段。示例省略了上下文。

```json
{"messages":[{"role":"user","content":"今天想去哪里玩？"}]}
```

```json
{"choices":[{"message":{"content":"[开心][挥手]我想去河边找一块圆石头。"}}]}
```

**SEARCH** 只在开放模式按需触发。请求体单独传递角色标识和查询。请勿给此路径补入个人记忆或聊天记录。

```json
{"mode":"open","character":"ripple","query":"水獭喜欢住在哪里？"}
```

响应同样提供 `choices[0].message.content`，并在顶层附上 `sources` 数组。每条来源是一个含 `url` 的对象，应指向实际使用的 HTTPS 页面。客户端最多显示三个不同的来源域名。没有有效来源时，会提示无法核实。

实现入口包括 [Qwen.java](../app/src/main/java/io/github/hughsspec/echo/Qwen.java)、[KnowledgeMode.java](../app/src/main/java/io/github/hughsspec/echo/KnowledgeMode.java) 和 [PetMind.java](../app/src/main/java/io/github/hughsspec/echo/PetMind.java)。
