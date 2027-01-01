# 从泡泡开始制作角色

<p align="center">
  <img src="../app/src/main/assets/ripple-idle.png" alt="泡泡的默认造型" width="145">
  <img src="ripple-bubbles.png" alt="吹泡泡时右爪抬起，拿着吹泡泡的道具" width="145">
</p>

角色的外观、动作和行为分别配置。可以先只改一句台词，观察一次互动，再动骨骼。以下资源均在 [app/src/main/assets](../app/src/main/assets) 中。

| 文件 | 修改内容 |
| --- | --- |
| [roles.json](../app/src/main/assets/roles.json) | 角色名、别名、人设、图鉴简介、默认角色、动作许可与替代动作 |
| [motives.json](../app/src/main/assets/motives.json) | 角色自己在做什么、用户如何加入、两个选择及各自的结尾 |
| [actions.json](../app/src/main/assets/actions.json) | 共用的动作名称、轨迹、各类角色使用的动作和道具 |
| [bones.json](../app/src/main/assets/bones.json) | 骨骼关节和动画关键帧 |
| [binding-ripple.json](../app/src/main/assets/binding-ripple.json) | 泡泡的图集、切片、支点、关节位置、前后层次和动作幅度 |

## 改一段互动

在 `motives.json` 的 `_join.ripple` 中找到 `start` 第一项为 `map` 的节点。先改 `left` 和 `leftEnd` 的中文及日文台词，保留触发词和动作名。运行后，等泡泡打开地图，说「带我一个」，选择「沿着河走」，再说「戳」。另一次选择「飞过去」，说「起飞」，检查两条路线没有串台词。

## 改造型或增加角色

1. [art/Ripple.java](../art/Ripple.java) 用 Java2D 绘制泡泡。使用 JDK 17 在仓库根目录运行下方命令，会重新写入 `ripple-parts.png`、`ripple-idle.png` 和 `binding-ripple.json`。修改原角色绑定时记得同步修改生成器。
2. 新角色使用自己的图集、绑定文件和缩略图文件名。切片坐标依次为左、上、右、下、支点 X、支点 Y、比例。检查每个 `sockets` 关节及 `layers` 遮挡顺序。缩略图放在 assets 根目录。
3. 在 `roles.json` 中增加新条目，使用唯一的整数 `id` 和 `style`。编号 2 保留给个人照片。填写 `art.thumbnail`、`art.profile`、`sheet.binding` 和 `skin`。同体型可沿用旧动作。保留 `idle`，用 `allow` 和 `replace` 处理不适合该角色的姿势。
4. 为新 `style` 填写 `_solo` 和 `_join`，检查角色自言自语时和用户加入后的台词能接上。不同体型可能需要额外的绑定或逐帧动画。
5. 重新构建，切换角色后观察待机、拖动、左右靠边、拿道具和说话。重点看手和道具是否接触、脚底是否滑动、头身是否分离。仅提交自己拥有再分发权利的资源。

```sh
java -Djava.awt.headless=true art/Ripple.java
python3 scripts/check.py
./gradlew :app:assembleDebug
```

配置加载入口是 [Roles.java](../app/src/main/java/io/github/hughsspec/echo/Roles.java)，渲染可从 [Skeleton.java](../app/src/main/java/io/github/hughsspec/echo/Skeleton.java) 和 [Sprite.java](../app/src/main/java/io/github/hughsspec/echo/Sprite.java) 开始阅读。
