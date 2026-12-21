# LibGdxTool

> [!IMPORTANT]
> **本项目全部使用 Codex 和 WorkBuddy 完成。**
> **使用「Scene2D Layout Studio」编辑器必须使用本仓库（clone 本仓库并在仓库目录下运行）；脱离本仓库单独拿 exe / jar 运行，不支持全部功能。**

[![Build Status](https://img.shields.io/github/actions/workflow/status/wangGame/LibGdxTool/gradle.yml?branch=master)](https://github.com/wangGame/LibGdxTool/actions)

[![](https://jitpack.io/v/wangGame/LibGdxTool.svg)](https://jitpack.io/#wangGame/LibGdxTool)

![Layout Studio 图标](libGdxLayoutEditor/icons/layout-studio.png)

## Scene2D Layout Studio 编辑说明

> **事先说明：编辑器是本仓库的一部分，依赖仓库内的 `assets/`、`libGdxLayoutEditor/`、`libGdx/` 等模块以及仓库相对路径约定。必须 clone 本仓库并在本仓库中使用；脱离本仓库运行不支持全部功能。**

### 启动

```bash
# 在仓库根目录执行（推荐 JDK 21）
JAVA_HOME=<JDK21 目录> ./gradlew :libGdxLayoutEditor:run

# JDK 21 jpackage 打包免安装运行目录 + zip（不需要 WiX）
JAVA_HOME=<JDK21 目录> ./gradlew :libGdxLayoutEditor:zipJpackage
# 产物：libGdxLayoutEditor/build/jpackage/dist/LibGdxLayoutEditor-3.0.0-windows-x64.zip
# 解压后运行 LibGdxLayoutEditor/LibGdxLayoutEditor.exe
```

运行目录解压后有三种指定仓库的方式（优先级从高到低）：

1. 启动参数：`LibGdxLayoutEditor.exe D:/java/LibGdxTool`
2. 环境变量：`LAYOUT_STUDIO_REPO=D:/java/LibGdxTool`
3. 从仓库根目录启动，程序会自动向上识别含 `assets/`、`libGdxLayoutEditor/`、`settings.gradle` 的目录

三者都没有时只显示空白首页，不会自动扫描磁盘；首页可以「打开已有项目」再选目录。

### 首页与布局编辑

- 「创建项目」在指定位置新建项目目录；「打开 JSON」打开单个布局；「空白画布」新建布局；首页也列出最近打开的项目。
- 顶部工具栏保留常用按钮；只有「导入 CSD / 导出 CSD / 导入 PSD / PS 切图（烘焙效果）」收在「导入导出 ▾」二级菜单里，其余按钮直接可见。
- 布局文件名以 `.layout.json` 结尾；左侧「布局」面板支持 + 目录 / + 场景、移动、重命名，只显示布局文件。
- 从右侧资源面板拖图片到画布是**新增节点**，不会替换已有节点；要换图请在属性面板的纹理行选择或拖入。
- 画布中可点选、Shift 多选、拖动；右键或中键平移，滚轮缩放。场景树可锁定节点（点击穿透到子节点），支持 Group / 取消 Group、包裹（wrap）、对齐、参考线与分辨率设置。
- 改尺寸 / 缩放 / 锚点时锚点位置保持不变，只有显式修改位置框才会重新定位。
- Ctrl+S 保存，Ctrl+Shift+S 另存为，Ctrl+Z / Ctrl+Y 撤销重做，F5 刷新目录（会感知外部新增 / 删除的文件）。
- 「检查」检查布局问题，「资源提示」列出找不到的资源；「完成导出」只复制布局实际用到的资源，不会带出未使用图片。

### 资源、合图与九宫格

- 资源面板支持多级目录：新建文件夹、F2 或右键重命名目录（会同步改写所有布局引用和合图 `Images[].Source`）、删除文件 / 空目录。
- 新建合图：把单图、整个目录或多选图片拖到合图文件上，可导出 `.atlas.json` / `.plist` / `.png`；合图子图可以定位、移除。
- 属性面板纹理行的「定位」按钮会在资源面板展开并选中对应图片或合图子图。
- 节点九宫格：选中节点点「九宫格」调整边距并实时预览；资源图片右键「九宫格压缩导出」可把大图四角拼成小 PNG，同时导出同名参数 JSON（`Scale9Enable / OriginX / OriginY / Width / Height`）。

### PSD 与切图（含图层效果烘焙）

编辑器提供三种 PSD 入口，按效果保真度从高到低：

1. **「PS 切图（烘焙效果）」【推荐】**：在「导入导出 ▾」菜单里。选择含 `.psd` 的目录后，编辑器**后台自动调用本机 Photoshop** 执行切图脚本，**无需手动打开 PS**，进程跑完自动退出。图层样式（投影 / 内阴影 / 外发光 / 描边 / 斜面浮雕）由 Photoshop 原生烘焙进 PNG，与设计稿一致；图层蒙版、不透明度也一并烘焙。需要本机安装 Photoshop（支持 CS6～2026，非标准路径可用环境变量 `LAYOUT_STUDIO_PS` 指向 `Photoshop.exe`）。
2. **手动 PS 脚本**：在 Photoshop 中打开 PSD，执行 `libGdxLayoutEditor/tools/PsdSliceLayout.jsx`（文件 → 脚本 → 浏览）。效果烘焙逻辑与上面完全相同，适合想手动挑图层的情况。
3. **「导入 PSD」**：纯 Java 转换（`java-psd-library`），**不渲染图层样式**，只适合没有蒙版 / 透明度和复杂效果的简单设计稿；有投影 / 描边的按钮、带透明蒙版的图请用前两种。

脚本产物：**布局 JSON 与 PSD 同级**（`<名>.layout.json`），**图片放在与 PSD 同名的一级目录**（`<名>/*.png`）。切完点编辑器「刷新目录」即可扫描到；旧的切图描述 JSON 仍可由「导入切图」兼容转换。脚本对每个图层用的是 `layer.bounds` 定位 + 隔离后 `mergeVisible` 烘焙样式 + 裁剪到边界，所以 PNG 尺寸精确包含效果扩散的边距，坐标按左下原点写入，与 Cocos 一致。

### 动画与代码生成

- 「动画…」给选中节点配置 Action；「动画预览…」可预览 Spine / 粒子效果（共用编辑器唯一 GL 上下文）。
- 属性面板底部「加动画调用」「加点击监听」用于手动标记节点；只有被标记的节点才会出现在「生成代码」结果里。点击监听生成空的 `DmnOrdinaryButtonListener.clicked(...)` 回调（`// TODO` 处补业务），动画标记生成对应的 `addAction(...)`。
- 「生成代码」弹窗有两个标签页：「完整 Dialog 类」和「initView 片段」，可复制或保存为 `.java`。生成格式参照 dominoes 的 `findActor` 加载方式。
- 「导出 CSD / 导入 CSD」与 Cocos Studio 布局互转，原 JSON 布局不受影响。

### 二次开发

源码在 `libGdxLayoutEditor/src/main/java/com/kw/gdx/layout/`，**按功能分成 9 个包**，测试在 `src/test/java/com/kw/gdx/layout/` 下按同样的包组织，看一个类就能在同包目录找到它的测试。每个包的 `package-info.java` 有一句话职责说明，建议从这个文件开始读。

| 包 | 职责 | 建议阅读顺序 |
| --- | --- | --- |
| `core` | 数据模型：布局文档 `LayoutDocument.Node`、坐标 `Pose`、撤销 `History`、预制体、动画数据 `LayoutAnim`、代码生成标记 | ① 从这里入门 |
| `canvas` | 画布与渲染：唯一 LWJGL 画布 `Board`、离屏场景 `PreviewScene`、外观工厂 `Artwork`、标尺、场景树 | ② 看布局怎么显示 |
| `asset` | 资源与合图：资源索引 `AssetIndex`、目录/文件增删改名、合图 `AtlasManifest`、图片导入 | ③ 看资源怎么管理 |
| `edit` | 编辑操作：对齐 `Arrange`、层级 `LayerOrder`、重挂载 `Reparent`、静态检查 `LayoutAudit` | ④ 看节点怎么改 |
| `ui` | Swing 面板与样式：属性面板 `PropertiesPanel`、资源面板 `Library`、布局树、弹窗 `Dialogs`、配色 `Style` | ⑤ 看界面怎么拼 |
| `animation` | 动画配置面板 `AnimationEditor`、Spine/粒子离屏预览 `AnimationPreview(Dialog)` | ⑥ |
| `io` | 格式转换：CSD / PSD / 后台 PS 切图 `PsBatch`、九宫格、完成导出 `FinalExport` | ⑦ |
| `codegen` | 生成 dominoes 风格 Java：`LayoutCodeGen`、`CodeDialog` | ⑧ |
| `util` | 输入法防护、系统文件管理器、最近项目、自动保存 / 草稿恢复 | ⑨ |

根包 `com.kw.gdx.layout` 只保留入口 `LayoutStudio`（用 `// ════ 一、… ════` 按职责分成 8 个区：入口工具 / 场景树 / 项目首页 / 布局树 / 属性状态 / 资源合图 / 导入导出 / 动画代码）。`PreviewCheck` 也在根包，由 `checkLayouts` 任务调用。

- `./gradlew :libGdxLayoutEditor:test` 跑单元测试（222 项）；`:libGdxLayoutEditor:checkLayouts` 用桌面 OpenGL 渲染检查布局。
- 图标源文件由 `libGdxLayoutEditor/tools/GenerateIcon.java` 生成（JDK 21 直接 `java GenerateIcon.java <输出目录>`），产物在 `libGdxLayoutEditor/icons/` 与 `src/main/resources/com/kw/gdx/layout/`。

## 发布状态 (GitHub Packages)

- 状态: 已发布
- 仓库: `wangGame/LibGdxTool`
- Maven 地址: `https://maven.pkg.github.com/wangGame/LibGdxTool`
- 最新 Release: [![Release](https://img.shields.io/github/v/release/wangGame/LibGdxTool?display_name=tag)](https://github.com/wangGame/LibGdxTool/releases)

## 目前推荐使用的方式

BaseGame+BaseScreen的方式，目前存在的问题是适配问题。

对于折叠屏的适配，目前认为最优解。

## 桌面 Scene2D 调试面板

在项目根目录执行 `./gradlew :desktop:inspect`，Java Agent 会随原有的 `GameTestApp` 启动，并自动打开独立的调试进程。Windows 上可以将 LWJGL 2 游戏窗口嵌入调试面板，从场景树选择 Actor，查看实时属性、锚点、动作和监听器。画面中的轮廓和锚点可独立开关。右侧还可追踪动作和监听器的生命周期、源码行号及点击事件传播路径。支持在画面中点选和拖动 Actor、实时编辑属性、暂停、单帧和 0.1× 至 4× 倍速。顶部「诊断」可查看资源和纹理、内存与帧耗时趋势，设置基线对比场景变化，并观察离场对象是否被回收。普通启动不加载调试器。

运行 `./gradlew :desktop:inspect --args=demo` 可体验轨道示例。其他游戏可直接配置 `-javaagent`，详见 [libGdxInspector 接入指南](libGdxInspector/README.md)。

## 使用本地gradle

```xml
file:///D:/xxxxx
```


### Android APK 自动更新

Android 应用启动时会检查 `wangGame/LibGdxTool` 的最新 GitHub Release。只有当 Release 的版本号高于 `android/build.gradle` 中的 `versionName`，且 Release 附带 `.apk` 文件时，才会提示下载；用户可以选择稍后或取消下载。下载完成后由 Android 系统安装器安装。

发布时请同步更新 `versionCode`、`versionName`，使用 `release2.0.3`、`v2.0.3` 或 `2.0.3` 格式的 tag，并将与当前应用相同 `applicationId`、相同签名的 APK 上传为 Release asset。仅创建 GitHub Release、没有上传 APK，不会触发更新提示。
- 当前版本: `3.0.0` [auto-sync]
- groupId: `com.github.wanggame`
- artifactId 规则: 模块名全小写

### 已发布模块

- Java/JAR: `core`, `desktop`, `fontgenerator`, `libcommon`, `libgdx`, `libgdxbox2d`, `libgdxevent`, `libgdxjnigenloader`, `libgdxlib`, `libgdxlib3d`, `libgdxlibtool3d`, `libgdxmultdown`
- Android/AAR: `mylibrary`

### 使用方式 (Gradle)

```groovy
repositories {
    maven {
        url = uri("https://maven.pkg.github.com/wangGame/LibGdxTool")
    }
    mavenCentral()
}

dependencies {
    implementation "com.github.wanggame:libcommon:2.0.5"
}
```


### 发布说明

- `publish`: 发布到 `mavenLocal` + GitHub Packages
- `publishToMavenLocal`: 只发布到本地仓库
- 如果远程返回 `409 Conflict`，通常表示相同坐标版本已存在，需要升级版本号后重发

## 修改完版本号

执行下面的命令

```
gradlew publish
```

## 升级sdk 36

```text
变更
对于以 Android 16（API 级别 36）为目标平台且在大屏设备上运行的应用，系统会忽略以下清单属性和 API：

属性或 API	忽略的值
screenOrientation	portrait，landscape，reversePortrait，reverseLandscape，sensorPortrait，sensorLandscape，userPortrait，userLandscape
resizeableActivity	全部
minAspectRatio	全部
maxAspectRatio	全部
setRequestedOrientation()

getRequestedOrientation()	portrait，landscape，reversePortrait，reverseLandscape，sensorPortrait，sensorLandscape，userPortrait，userLandscape
例外情况
Android 16 变更的例外情况包括：

显示屏尺寸小于 sw600dp（大多数手机、可翻转设备和大屏可折叠设备的外屏）

基于 android:appCategory 标志的游戏

使用 Android App Bundle 和 Play 应用签名发布游戏，让 Google Play 管理该标志并自动提供 app bundle 的优势。另请参阅应用清单概览。

用户在宽高比设置中选择启用应用的默认行为

选择停用
如需选择停用 API 级别 36 行为，请声明 PROPERTY_COMPAT_ALLOW_RESTRICTED_RESIZABILITY 清单属性。

如需为特定 activity 选择停用，请在 <activity> 元素中设置该属性：


<activity ...>
<property
android:name="android.window.PROPERTY_COMPAT_ALLOW_RESTRICTED_RESIZABILITY"
android:value="true" />
...
</activity>
如需为整个应用选择停用，请在 <application> 元素中设置该属性：


<application ...>
<property
android:name="android.window.PROPERTY_COMPAT_ALLOW_RESTRICTED_RESIZABILITY"
android:value="true" />
...
</application>
如果您的应用以 Android 16（API 级别 36）或更高版本为目标平台，则此 属性 不会锁定显示屏屏幕方向或阻止在大显示屏上旋转屏幕。

警告 ：Android 框架将在 API 级别 37 中取消选择停用功能。对于以目标 API 级别 37 或更高版本为目标平台的应用，在至少为 sw600dp 的显示屏上，系统将始终忽略屏幕方向、宽高比和可调整大小性限制。
测试
```


## 1.13.1

已经更新1.13.1版本，切换分支


## 最近计划

写一个解析动画的工具

## 添加忽略

```
.gradle/
.idea/
android/build/
core/build/
desktop/build/
libGdxLib/build/
libGdxLib/libGdxLib.iml
local.properties
desktop/desktop.iml
core/core.iml
```

git rm -r -f --cached .

git add .

git commit -m "xx"

## 3d部分已经拆出去了

[3D部分](https://github.com/wangGame/LibgdxTool3D)

## 仓库使用方法

```
maven { url 'https://jitpack.io' }
   
//如果全都要
implementation 'com.github.wangGame:LibGdxTool:pre-release1.0.0'
//只是要部分
// libGdx源码   
implementation 'com.github.wangGame.LibGdxTool:libGdx:pre-release1.0.0'
//自己的工具包
implementation 'com.github.wangGame.LibGdxTool:libGdxLib:pre-release1.0.0'
//desktop快速启动
implementation 'com.github.wangGame.LibGdxTool:desktop:pre-release1.0.0'
```

## Desktop 案例文档

- [Desktop 案例完整文档](doc/DESKTOP_CASES_DOC.md)
- [Desktop 案例运行说明](doc/DESKTOP_CASES_RUNBOOK.md)

## spine插入任意类型的显示

1.修改部分源代码

2.替换掉data中的region，自定义region

```java
SpineActor actor = new SpineActor("assets/actorspine/quan_tb");
actor.setAnimation("zhuanpan_ck", true);
addActor(actor);
actor.setPosition(450, 400);

Group group = new Group();

Image img = new Image(Asset.getAsset().getTexture("assets/7.png"));
group.addActor(img);
img.setPosition(0, 0, Align.center);


Image image = new Image(Asset.getAsset().getTexture("assets/ad_progress.png"));
group.addActor(image);
image.setPosition(0, 0, Align.center);

ActorAttachment actorAttachment = new ActorAttachment("img");
actorAttachment.setActor(group);


SkeletonData data = actor.getSkeleton().getData();
Skin defaultSkin = data.getDefaultSkin();
for (Skin.SkinEntry attachment : defaultSkin.getAttachments()) {
        if (attachment.getName().equals("xuanq2_00")) {
        attachment.setAttachment(actorAttachment);
    }
            }
```

## group tranfrom

- SpriteBatch

```
@Override
public void setTransformMatrix (Matrix4 transform) {
    if (drawing) flush();
    transformMatrix.set(transform);
    if (drawing) setupMatrices();
}
```

- CpuPolygonSpriteBatch

```
@Override
public void setTransformMatrix (Matrix4 transform) {
    Matrix4 realMatrix = super.getTransformMatrix();

    if (checkEqual(realMatrix, transform)) {
        adjustNeeded = false;
    } else {
        if (isDrawing()) {
            virtualMatrix.setAsAffine(transform);
            adjustNeeded = true;

            // adjust = inverse(real) x virtual
            // real x adjust x vertex = virtual x vertex

            if (haveIdentityRealMatrix) {
                adjustAffine.set(transform);
            } else {
                tmpAffine.set(transform);
                adjustAffine.set(realMatrix).inv().mul(tmpAffine);
            }
        } else {
            realMatrix.setAsAffine(transform);
            haveIdentityRealMatrix = checkIdt(realMatrix);
        }
    }
}
```

原来的比较简单，直接绘制一次，变换完成在绘制一次。

## 图片解密

图片可能使用的格式png webp。
找一张正常和png webp，读取前几个字节，需要解密和正常的图片进行二进制对比，确定那几位发生变化

图片随机位（我自己知道那几位就行）变化，可以解决上面异解密的问题

## 加密比较

与加密

47 43 42 41 36 31 30 28 33 28 35

原始数据

46 41 40 40 37 31 29 28 31 28 35

ESA
788 660 646 633 633 641 633 639 633 632 653

## 加密使用异或运算

简单的异或容易被破解，所以本次使用ESA加密字段

目前暂定加密数值
- 异或值7
- 异或范围，不全部使用异或，从图片的第20位开始异或，异或长度10

好处：
- 不会花费时间去求异或值 ，取几位让图片无法正常显示就可以了

## 弹窗使用说明

弹窗如果有点击非弹窗区域关闭的操作，建议布局刚好包括布局区域。

## 版本说明

- alpha：内部版本
- beta：测试版
- demo：演示版
- enhance：增强版
- free：自由版
- full version：完整版，即正式版
- lts：长期维护版本
- release：发行版
- rc：即将作为正式版发布
- standard：标准版
- ultimate：旗舰版
- upgrade：升级版


## 适配

ExtendViewPort

写最大尺寸和最小尺寸的，可以在范围内不拉伸，大于范围会拉伸
