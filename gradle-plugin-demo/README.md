# Gradle 自定义插件入门

这个案例包含两个部分：`gradle-plugin-demo` 实现插件，`plugin-demo` 使用插件。
使用 Java 编写，运行需要 JDK 17（项目的 Gradle 8.11.1 要求），源码兼容 Java 8。
不需要安装 Android SDK，也不需要发布插件到服务器。

## 1. 先运行案例

在仓库根目录打开 PowerShell：

```powershell
.\gradlew.bat -p plugin-demo learningGreeting
Get-Content plugin-demo\build\learning\greeting.txt
```

首次执行会编译插件，然后打印并写入：

```text
Hello from my first Gradle plugin, LibGdxTool learner!
```

再次执行同一个命令，任务应显示 `UP-TO-DATE`：输入和输出没有变化，无需再生成文件。
更改配置后再执行，任务会重新运行：

```powershell
.\gradlew.bat -p plugin-demo learningGreeting -PgreetingRecipient=Alice
```

输出变成 `Hello from my first Gradle plugin, Alice!`。
也可以在主工程中执行 `./gradlew.bat :plugin-demo:learningGreeting`，这会配置其他工程模块，
因此需要主工程现有的构建依赖和平台环境。入门时推荐上面的 `-p plugin-demo` 命令。

## 2. 按这个顺序阅读

1. `../plugin-demo/build.gradle`：使用者通过插件 ID 应用插件，并配置 `learning {}`。
2. `build.gradle`：`java-gradle-plugin` 自动提供 Gradle API，生成插件描述文件，绑定 ID 和入口类。
3. `src/main/java/com/github/wanggame/learning/LearningPlugin.java`：`apply()` 创建扩展并注册任务。
4. `LearningExtension.java`：两个 `Property<String>` 对应 DSL 的 `recipient` 和 `message`。
5. `GreetingTask.java`：`@Input` 声明输入，`@OutputFile` 声明输出，`@TaskAction` 定义实际工作。
6. `../plugin-demo/settings.gradle`：`includeBuild` 让 Gradle 从本地插件工程解析插件 ID。

执行关系：应用插件 → 注册配置对象和任务 → 使用者设置配置 → 执行任务 → 生成文件。

主工程的 `settings.gradle` 同样通过 `pluginManagement.includeBuild` 引入插件工程，
并把 `plugin-demo` 注册为子模块。插件工程是独立的 included build，不是普通子模块；
这样消费者的 `plugins {}` 可以直接解析插件 ID，不必先手动打 JAR 或发布。

## 3. 理解两个阶段

- 配置阶段：Gradle 读取脚本，调用 `apply()`，建立配置对象和任务关系。
- 执行阶段：Gradle 执行选中的任务，此时 `@TaskAction` 才会读取配置并写文件。

不要在 `apply()` 中直接写输出文件，也不要过早调用扩展 Property 的 `get()`。
案例用 `convention(extension.getMessage())` 保留延迟取值，并允许任务自身覆盖默认配置。
`tasks.register` 同样让任务按需创建。

## 4. 动手练习

1. 修改使用方的 `message`，重新运行，观察生成文件。
2. 取消使用方的 `learning {}` 配置，观察插件默认值。
3. 取消 `tasks.named` 示例的注释，观察任务配置优先于扩展默认值。
4. 在扩展和任务中增加一个 `Property<String> prefix`，在入口类中连接它，再用于生成问候语。
5. 删除生成的 `greeting.txt` 后执行，观察即使配置未变，任务也会重新生成缺失输出。

可验证配置缓存：连续执行两次
`./gradlew.bat -p plugin-demo learningGreeting --configuration-cache`，第二次应复用缓存。

这个插件用于构建期间的自动化任务；它不会在 LibGDX 游戏运行时加载。
