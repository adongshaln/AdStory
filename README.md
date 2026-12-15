# AdStory

一个让作者主导场景的 Android 小说编辑器。可以从一句灵感开始讨论，在原文旁试写和修改，最后由作者决定哪些文字进入正文。支持原创和同人作品。

[下载 0.1.0 APK](https://github.com/adongshaln/AdStory/releases/download/v0.1.0/AdStory-v0.1.0.apk) · [查看最新版本](https://github.com/adongshaln/AdStory/releases/latest) · [观看 21 秒操作演示](https://github.com/adongshaln/AdStory/releases/download/v0.1.0/AdStory-motion.mp4)

<p align="center">
  <img src="docs/images/editor.png" width="320" alt="《白虎岭之后》的编辑器界面，段间讨论展开，底部可调整字数和文风">
</p>

## 先试一场

在 Android 8.0 或更高版本上安装 APK。首次打开《白虎岭之后》，选择讨论下方的「按此续写」。核对原作时讨论保持展开，试稿出字后收起。可以点「叫停」补充指令，再点「继续写」。试稿支持手改、换一版和暂存。点「插入正文」才会修改原稿。

点左上角作品名切换到《台风眼》，体验从一句灵感开始原创。两部示例在未配置模型时使用预置回复和资料，适合离线体验。新建作品可以直接手写，AI 共创需先连接模型。

**如果装过 Debug 版**，请先在「作品名 → 导入与导出」逐部备份作品，并将 JSON 保存到应用外。Debug 版与发布版使用不同签名，需要卸载 Debug 版再安装发布版。卸载会删除应用内的作品和设置，安装后可从备份恢复作品并重新配置服务。

## 写作设置

- **写作服务**　在左上角作品菜单打开「设置」，填写包含 `/v1` 的 HTTPS 根地址、模型名和服务所需的 API 密钥。模型需兼容 Chat Completions 流式文本输出。同人资料核对还会用到非流式 JSON 文本回复。
- **同人依据**　从「资料」填写原作的公开检索词，或通过「导入与导出」导入 UTF-8 原文。先查本机原作和已有依据，资料不足时尝试联网。联网服务需要支持 [Responses 的 web_search 工具](https://developers.openai.com/api/docs/guides/tools-web-search)，留空时沿用写作服务。只有查到可读片段并核对出事实和文风，才请求试稿。可在「资料」复查片段和出处，仍需作者判断模型结论是否可靠。
- **正文预设**　全书、本场、仅本次逐项覆盖字数与文风。附加提示词可放在上下文之前、原文附近或指令之后。打开讨论中的「固定要求」可以挑选一句修改后保存。用「预览注入内容」检查规则，试稿上的「本稿要求」显示当时使用的规则。讨论和查证不消耗单次要求。
- **修订与备份**　点历史图标查看当前场景最近 24 份修改前的版本。导出 TXT 只含场景标题与正文。JSON 备份另含讨论、试稿、修订、要求和原作资料，恢复时创建副本。备份为明文，请保存在可信位置。

## 数据与服务

作品由 Room 保存在应用私有目录。API 密钥通过 Android Keystore 管理的 AES-GCM 密钥加密，作品备份不含服务配置。联网搜索只提交原作名、版本与作者指定的公开检索词。资料核对会将候选原文发给写作服务。讨论和写作会发送当前任务需要的文稿、设定及上下文。调用按所配置服务的规则计费，应用重开后不会自动重发中断请求。

## 构建与验证

使用 JDK 17 和 Android SDK 36，最低支持 Android 8.0（API 26）。项目使用 Gradle Wrapper。在 `local.properties` 配置 `sdk.dir` 或设置 `ANDROID_HOME` 后执行以下命令。

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
```

APK 输出在 `app/build/outputs/apk/debug/app-debug.apk`。调试版仅为本机开发允许 `localhost`、`127.0.0.1` 和模拟器宿主地址 `10.0.2.2` 使用 HTTP。自动测试使用 Robolectric、Room 原生 SQLite 和 MockWebServer，无需真实服务密钥。

执行 `./gradlew assembleRelease lintRelease` 可生成未签名的发布包。GitHub Releases 提供签名 APK 和 `SHA256SUMS.txt`。AdStory 发布证书的 SHA-256 指纹为 `a40c48fc763279b9e5c26f19da63fd3c2559e9fe94e1f6e92ba0d958c05ccf29`。

## 0.1.0 的范围

编辑器支持在单个正文块内选择和改写。讨论分隔的多个正文块暂不能一次跨选。前文取当前插入点附近和前两场的部分正文，人物关系与线索由作者维护。预设实现了按位置注入写作要求，尚未支持导入酒馆预设文件。中文输入法组合态、不同真机的动效表现和线上模型兼容性仍需进一步验证。

[产品设计](docs/product-design.md) · [界面和 Aster 动效](docs/frontend-design.md) · [技术选型](docs/tech-stack.md) · [测试代码](app/src/test/java/com/adong/adstory)
