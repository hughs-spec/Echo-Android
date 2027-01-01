# 构建 Echo Android 社区版

社区版使用包名 `io.github.hughsspec.echo`，版本名 `7.2-community`，版本码 41。它可以和原版并排安装，两者各自保存数据。这个工程面向 Android 8.0（API 26）或以上的 **arm64-v8a** 设备。纯 x86 模拟器没有匹配的离线识别库。

## 准备环境

- 安装 JDK 17，设置 `JAVA_HOME`。构建使用 [Android Gradle Plugin 8.7.3](https://developer.android.com/build/releases/agp-8-7-0-release-notes) 和 Gradle 8.9。仓库自带 Gradle Wrapper。
- 安装 Python 3.9 或更高版本。依赖准备脚本只使用标准库。
- 在 Android Studio 的 SDK Manager 中安装 Android SDK Platform 35 和 Build Tools 35.0.0。命令行也可以使用 [sdkmanager](https://developer.android.com/tools/sdkmanager)。

  ```sh
  sdkmanager "platforms;android-35" "build-tools;35.0.0"
  ```

- 把 `ANDROID_HOME` 指向 SDK 目录，或在本地的 `local.properties` 设置 `sdk.dir`。Windows 路径可使用正斜杠。首次构建需要联网，模型、Android 构建插件和 Gradle 会分别下载。

## 生成调试包

在仓库根目录运行以下命令。使用 Android Studio 时，先执行第一行准备好依赖，再打开根目录同步项目。

**Windows PowerShell**

```powershell
python scripts/prepare.py
.\gradlew.bat :app:assembleDebug
```

**macOS 或 Linux**

```sh
python3 scripts/prepare.py
./gradlew :app:assembleDebug
```

[Android 调试构建](https://developer.android.com/build/building-cmdline)会使用本机调试签名。生成的文件是 `app/build/outputs/apk/debug/app-debug.apk`。无需原版签名密钥。仓库没有配置生产签名或应用分发。

## 依赖和校验

[scripts/dependencies.json](scripts/dependencies.json) 固定了下载地址和 SHA-256。准备脚本从上游获取六份文件，约 134 MB。它只从语音模型归档读取指定的四个成员，并再次检查每个文件。Gradle 在 `preBuild` 时独立检查九项构建输入，缺失或变更会中断构建。

| 本地文件 | 来源与用途 |
|---|---|
| `.echo-deps/sherpa.aar` | [sherpa-onnx 1.13.8](https://github.com/k2-fsa/sherpa-onnx/releases/tag/v1.13.8)，静态链接 ONNX Runtime 的 Android 库 |
| `.echo-deps/tess.aar` | [Tesseract4Android 4.9.0](https://github.com/adaptech-cz/Tesseract4Android)，通过上游指定的 JitPack 仓库获取 |
| `.echo-deps/kotlin.jar` | [Kotlin 标准库 1.9.25](https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/1.9.25/) |
| `.echo-deps/assets/tessdata/` | [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast) 的简体中文和英文识别模型 |
| `.echo-deps/zipformer.tar.bz2` | [Zipformer 中文流式模型](https://k2-fsa.github.io/sherpa/onnx/pretrained_models/online-transducer/zipformer-transducer-models.html) 原始缓存，来自 2023-02-23 的 14M 版本 |
| `.echo-deps/assets/asr/` | 归档中的三个 INT8 模型和 `tokens.txt`。热词表来自仓库的 `app/src/main/assets/asr/words.txt` |

Gradle 8.9 的 [官方校验值](https://gradle.org/release-checksums/)也可手工比对。分发包哈希存放在 [gradle-wrapper.properties](gradle/wrapper/gradle-wrapper.properties)，Wrapper JAR 的 SHA-256 是 `498495120a03b9a6ab5d155f5de3c8f0d986a449153702fb80fc80e134484f17`。

## 重复构建和故障处理

缓存齐全后可离线检查和构建。

```sh
python3 scripts/prepare.py --check
./gradlew --offline :app:assembleDebug
```

- 遇到丢失或损坏的输入，重新运行 `scripts/prepare.py`。若上游文件更新导致校验值变化，应先核对来源、版本和授权，保留完整性检查。
- 模型缓存位于 `.echo-deps/`。只有它下面的 `assets/` 会作为附加资源目录，原归档不会进入 APK。不要手动往该目录里放其它文件。
- `.gradle/`、`.echo-deps/`、`app/build/`、`build/`、`local.properties`、签名文件和本地 IDE 配置都不应提交。第三方依赖及模型沿用各自的许可。
