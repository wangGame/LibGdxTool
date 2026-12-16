# Scene2D Inspector

适用范围为 LibGDX 桌面端 LWJGL 2，已在 Windows、JDK 17、LibGDX 1.13.1 和 LWJGL 2.9.3 上验证。游戏与调试面板分别运行在独立 JVM。游戏继续使用自己的启动类、OpenGL 上下文、输入处理器和资源目录。

## 从本仓库启动

在仓库根目录打开 PowerShell。

```powershell
# 运行原来的 GameTestApp.main，自动附加 Inspector
.\gradlew.bat :desktop:inspect

# 运行带旋转、缩放和点击效果的轨道示例
.\gradlew.bat :desktop:inspect --args=demo
```

普通启动仍然运行原来的游戏入口。Inspector 没有加入 desktop 主源集的运行依赖，桌面发行包也不需要携带它。

## 接入其他游戏或 IDEA 运行配置

1. 执行 `.\gradlew.bat :libGdxInspectorAgent:jar` 构建单个工具包。输出文件是 `libGdxInspectorAgent/build/libs/libGdxInspectorAgent.jar`，已包含调试器、通信协议、ASM 和 JNA。
2. 复制原游戏的 Application 运行配置，保留 Main class、工作目录和原有依赖。在新配置的 **VM options** 中加入下面这一项，路径改成实际的绝对路径。包含空格时给整个参数加双引号。

   ```text
   -javaagent:D:\java\LibGdxTool\libGdxInspectorAgent\build\libs\libGdxInspectorAgent.jar
   ```

3. 运行该配置。Agent 会自动启动另一个 Java 进程来显示面板，无需手动双击 JAR、编写启动包装类或在 Screen 中注册 Stage。切回原配置即可恢复普通启动。

## 使用面板

- **场景树** 按当帧的绘制顺序显示 Stage、root 和子节点，支持多个 Stage。按名称、类名或 `#编号` 搜索，优先定位名称完全匹配的节点，再按 Enter 可依次查找其他匹配项。隐藏节点会标灰。节点右侧的三角形和对话框分别表示当前动作数和监听器数。
- **锚点** 选中 Actor 后，右上角的九宫格会标出锚点。左下角为 `(0, 0)`，右上角为 `(1, 1)`。面板使用运行时的 `originX / width` 和 `originY / height` 计算比例。如果布局或代码改变了尺寸或原点，结果可能和资源文件中的初始值不同。尺寸为 0 的轴显示 `—`，超出 0 到 1 的比例保留实际值。
- **原点和舞台坐标** 「原点」是 Actor 局部坐标系中的旋转和缩放中心。「锚点」下的「舞台」是该点经过各级变换后的舞台坐标。「变换」下的「舞台 (0, 0)」则是局部左下角的舞台坐标。比如尺寸为 `102 × 90`、原点为 `(51, 45)` 的按钮，锚点是 `(0.5, 0.5)`，位于中心。
- **画面标记** 顶部的「轮廓」和「锚点」可独立开关。青色轮廓表示选中节点的局部矩形，金色准星表示锚点。锚点投影到游戏窗口之外时，右侧会提示「画面外」。Stage 根节点不绘制标记。自定义绘制的像素范围可能超出 Actor 的矩形。
- **变换与交互** 可查看相对父节点的位置、尺寸、缩放、旋转、Z 顺序、RGBA、可见性和触摸状态。父级隐藏或禁用触摸时会给出提示。
- **当前动作和监听器** 可以查看当前挂载的动作、组合动作的子项、可读的时间进度，以及普通和捕获监听器。试着选中示例中的「太阳」再点击它，或选择「外轨道」观察角度变化。
- **分离窗口** 可将游戏恢复为独立窗口，属性继续刷新。重新嵌入时保持初始宽高比。面板调整大小会引发游戏的正常 resize 回调。关闭调试面板会请求游戏退出，关闭游戏时面板也会退出。

## 第二阶段追踪

保留原来的 `-javaagent` 路径，更新 JAR 后重启游戏即可。右栏提供四个页签。

| 页签 | 适合排查的问题 |
| --- | --- |
| 属性 | 当前挂载的动作从哪里添加？哪个方法注册了监听器？ |
| 节点追踪 | 选中 Actor 后，查看最近 48 条记录。包括顶层 Action 的添加、自然完成、主动移除、清空，以及监听器注册、移除、触发和返回值。动作耗时按实际经过的毫秒数计算。 |
| 全局追踪 | 按时间倒序查看最近 96 条记录，切换 Screen 后仍可查看。打开「仅监听」使用独立的 96 条监听历史，避免循环动画挤掉事件。 |
| 点击路径 | 最近 16 组按下和焦点派发。每组内部按实际发生顺序显示，记录目标、指针、按键、舞台坐标、捕获和冒泡经过的节点，以及焦点抬起、取消和实际触发的 `clicked`。 |

例如，排查按钮没反应时，先打开「点击路径」再操作游戏。检查「目标」是不是预期的 Actor，也可以用路径里的 `#编号` 回到左侧搜索。若只看到捕获，检查最后一个节点是否调用了 `stop()` 或 `cancel()`。若目标收到了按下，继续看 `touchUp` 发给了哪些焦点监听器，以及是否出现了金色的 `clicked`。

- 箭头后的布尔值是该监听器的返回值。方括号里的 `handled` 是整次事件到此时的累计状态，后续监听器仍可返回 false。停止传播仍允许当前节点的其他监听器继续处理。
- 蓝色位置显示动作添加、监听器注册等调用点。点击回调位置使用实际覆盖的 `clicked` 方法的第一条源码行。没有行号表时只显示可获取的文件、类或方法名。可以冻结列表后复制文本到 IDE 搜索。
- 「冻结」只固定当前追踪视图，游戏和后台记录继续运行，切换页签会恢复刷新。「清空」清除所有追踪历史，保留仍在使用的注册位置。时间从追踪模块初始化开始计算，历史仅保存在内存中。
- 覆盖标准 Actor API 和 Stage 触摸焦点派发。直接修改内部列表或绕开标准派发方法可能不会留下记录。组合动作的子项可在「属性」中查看其层次，历史跟踪挂在 Actor 上的顶层动作。为减少高频输入噪声，鼠标移动、拖动和移入移出不逐次写入监听历史。`clicked` 标记覆盖 LibGDX 的 ClickListener 和框架的 MClickListener。

## 实现和边界

| 模块 | 职责 |
| --- | --- |
| [libGdxInspectorAgent](../libGdxInspectorAgent/src/main/java/com/kw/gdx/inspector/agent) | 在加载时观察 LWJGL 渲染循环、Stage、Actor、ClickListener 和 MClickListener，采集场景快照和事件记录 |
| [libGdxInspectorProtocol](../libGdxInspectorProtocol/src/main/java/com/kw/gdx/inspector/protocol) | 定义版本、快照格式、节点选择和窗口控制指令 |
| [libGdxInspector](src/main/java/com/kw/gdx/inspector) | 运行独立 Swing 面板，管理场景树、属性及 Windows 原生窗口嵌入 |

每次启动使用回环地址上的临时端口和独立会话密钥。密钥经子进程标准输入传递。游戏渲染时约每 100 毫秒采集一次，发送线程只保留最新待发快照。每份快照最多包含 100,000 个节点，长文本超过 20,000 个字符会截断。

原生嵌入要求 Windows 上的独立、非全屏 LWJGL 2 游戏窗口。调试器会校验窗口所属的游戏进程，若无法嵌入则保留独立窗口。LWJGL 3 使用另一套渲染循环，当前版本不支持。没有调用标准 `Stage.draw()` 的自定义渲染内容不会自动出现在场景树中。

检查器只读。动作和监听器在调用时记录，短动作即使在两次快照之间结束也能留下历史。画面点选、属性编辑和暂停单帧尚未接入。

## 构建与测试

```powershell
.\gradlew.bat :libGdxInspectorProtocol:build :libGdxInspectorAgent:build :libGdxInspector:build :desktop:inspectorClasses
```
