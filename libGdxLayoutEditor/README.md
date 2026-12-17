# Scene2D Layout Studio

独立的桌面布局工具，依赖本仓库的 `libGdx`、`libGdxLib` 和 LWJGL 2。可直接编辑 Cocos Studio 导出的 JSON，游戏工程无需依赖编辑器，也无需启动游戏或挂载 Agent。

## 启动

在 LibGdxTool 根目录运行。可不传参数，也可传项目目录、assets 目录或布局文件。

```powershell
.\gradlew.bat :libGdxLayoutEditor:run
.\gradlew.bat :libGdxLayoutEditor:run --args="D:/libgdz/dominoes/dominoes"
.\gradlew.bat :libGdxLayoutEditor:run --args="D:/libgdz/dominoes/dominoes/assets/cocos/GameScence.json"
```

IDEA 入口为 `com.kw.gdx.layout.LayoutStudio`，使用 `libGdxLayoutEditor.main` 的类路径。程序参数填上面的目录或 JSON 路径即可。也可解压 `build/distributions` 中的 zip，在安装了 Java 的机器上运行 `bin/libGdxLayoutEditor.bat`。

## 打开布局和放置资源

- 左上角选择项目或 JSON。项目下有 assets 时会自动进入该目录，有 cocos 目录时只列出其中的布局候选文件。左上搜索框可按文件名或路径筛选，输入 `lv/` 可查看副版本。
- 左下场景树与画布可以互相选中。青色边框表示范围，黄色圆点表示原点。右侧属性使用预览 Actor 的父级局部坐标。鼠标滚轮围绕光标缩放，按住右键或中键拖动画布。「适应画布」恢复居中，「1 : 1」按渲染像素显示。
- 在空白画布或已有布局中选中容器，点击「+ Group」添加组。选择图片节点时，会向上寻找最近的 Group。容器外的落点可能对应负坐标。
- 在右侧筛选 PNG、JPG、PLIST 或 ATLAS。双击合图进入子图列表，「返回」回到文件列表。拖动图片到画布指定位置，或双击将它放到当前容器中心。资源来自项目目录，文件留在原位。
- 预览会加载 JSON 中的 BitmapFont 和九宫格。资源路径相对当前 JSON 所在目录解析，缺失图片或字体时可点击底部「资源提示」。画布不执行游戏初始化、换肤、运行时布局或动画，和游戏画面可能有差异。仅打开可信项目的布局。

## 第二阶段编辑

| 操作 | 方法 |
| --- | --- |
| 移动 | 在画布中用左键拖动节点。先在场景树选中容器，按住 Ctrl 在容器内部拖动，可连同子节点一起移动 |
| 改尺寸 | 拖动青色边框上的八个控制点。对侧边或角保持原位 |
| 缩放 | 按住 Shift 再拖动控制点。保留原宽高，可越过对侧翻转图片。BitmapFont 使用字体缩放 |
| 旋转 | 拖动框外的圆环，以黄色锚点为中心旋转。按住 Shift 可吸附到 15° 的倍数 |
| 锚点 | 按住 Alt 在画布拖动，或用右侧九点预设、锚点比例。左下角为 0 / 0，中心为 0.5 / 0.5，切换锚点会补偿位置 |
| 属性 | 修改名称、位置、宽高、缩放、锚点比例、旋转角度、颜色、可见性和触摸。BitmapFont 还可修改文字。按 Enter 或「应用」提交，切换节点和保存前也会尝试提交 |
| 取消 | 拖动途中按 Esc 还原当前手势。在输入框内按 Esc 放弃未提交的输入 |
| 撤销 / 重做 | Ctrl + Z / Ctrl + Y，或使用工具栏。一次拖动只记一步。每份已打开的布局最多保留 200 步，切换布局后清空 |
| 保存 / 另存为 | Ctrl + S / Ctrl + Shift + S。标题的星号表示仍有未保存的操作。新画布首次保存需选择位置 |

保存沿用 Cocos JSON。位置面板使用 Actor 的局部左下角，写入时加上原点偏移。旋转写入时转换为顺时针角度。保留原始扩展字段与动画，文本排版可能改变。另存时会调整图片、图集、字体以及 UsedResources 的相对路径，资源文件不会被复制。建议先将布局另存到原目录，保持游戏现有的资源目录约定。

保存先写同目录临时文件并解析验证，再替换目标。原文件在编辑器外发生变化或另存目标已存在时会询问。切换布局和关闭前可选择保存、放弃或取消。改名不会同步修改 Java 里的 findActor 调用。

### 当前边界

- 根画布只读，编辑针对子节点。颜色支持 RRGGBB 和 RRGGBBAA。框架的 NUtils 会把零 Alpha 当作默认不透明，完全隐藏请关闭「可见」。
- 新建组写为 SingleNodeObjectData。原有 PanelObjectData 使用 Table，游戏加载器可能忽略没有子节点且未裁剪的 Panel 的缩放和旋转。编辑器会提示。实际界面建议用 Group 包裹图片后对组应用变换。
- 当前保留已有九宫格参数，不包含切片编辑、字体资源替换和代码生成。

## 后续扩展

`LayoutDocument.read(Path)` 可以在没有 Swing 和 OpenGL 上下文的 JVM 中读取布局。根节点与各级子节点保留源顺序、父子关系、原始类型、资源路径和原始 JSON 字段。后续可以遍历 `root.children` 生成 Java 控件绑定，生成时需校验重名、Java 标识符及运行时控件类型。预览使用 `PreviewScene` 把节点按对象身份关联到实际 Actor，避免同名节点互相覆盖。

`Board` 负责 LibGDX 渲染和坐标转换。`Library` 使用项目桌面原生库的 Pixmap 创建缩略图，支持扩展名为 PNG 的 WebP 数据。勿随意用不含 WebP 支持的标准 natives 包替换。

## 验证

```powershell
.\gradlew.bat :libGdxLayoutEditor:build
.\gradlew.bat :libGdxLayoutEditor:checkLayouts --args="D:/libgdz/dominoes/dominoes/assets"
```

第一条执行单元测试并打包。第二条需要桌面 OpenGL 环境，先验证新布局的变换、插图、撤销、重做和保存回读，再把每份布局另存到临时目录，加载副本并绘制，检查场景树与源节点总数，输出缺失资源和异常。此检查不进行像素级比对。
