# LibGdxTool

[![Build Status](https://img.shields.io/github/actions/workflow/status/wangGame/LibGdxTool/gradle.yml?branch=master)](https://github.com/wangGame/LibGdxTool/actions)

[![](https://jitpack.io/v/wangGame/LibGdxTool.svg)](https://jitpack.io/#wangGame/LibGdxTool)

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
