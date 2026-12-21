// Photoshop 切图脚本：把每个可见图层单独导出为带 alpha 的 PNG，并直接写出编辑器可打开的布局 JSON。
// 产物：<PSD 所在目录>/<PSD 文件名>.layout.json 与 <PSD 所在目录>/<PSD 文件名>/*.png。
//
// 两种运行方式：
//   1) 手动：在 PS 里运行本脚本，对当前打开的文档切图。
//   2) 批处理（编辑器后台调用，无需打开 PS 界面）：把本脚本与 psd_batch_config.txt
//      放在同一目录，执行 Photoshop.exe <本脚本路径>。config 行格式：
//        DONE=<完成标记路径>  LOG=<日志路径>  PSD=<psd 绝对路径>
//      值用 URI 编码以支持中文路径。完成后写 done 标记并退出 PS。
//
// 效果烘焙：图层样式（投影 / 内阴影 / 发光 / 描边）不会被 getImage 或 rasterizeAll
// 正确烘焙。本脚本对每个图层：隔离 -> mergeVisible（让 PS 把样式渲染进像素）-> crop
// 到 layer.bounds -> 导出。layer.bounds 本身包含效果扩散的边距，因此切图带完整效果。
// 坐标按左下原点写入 Position / Size，与 Cocos 一致。

var CONFIG_NAME = "psd_batch_config.txt";
var batchConfig = null;
var logFile = null;
var originalDoc = null;
try { originalDoc = app.activeDocument; } catch (ignored) { }

var configFile = scriptSibling(CONFIG_NAME);
if (configFile != null && configFile.exists) runBatch(configFile);
else showDialog();

// ------------------------------------------------------------------ 批处理

function runBatch(cfgFile) {
    batchConfig = readConfig(cfgFile);
    if (batchConfig.log) {
        logFile = new File(batchConfig.log);
        logFile.open("w");
        logFile.lineFeed = "\n";
    }
    log("BATCH_START PS=" + app.version + " psds=" + batchConfig.psds.length);
    var ok = 0, failed = 0, images = 0, nodes = 0;
    try {
        for (var i = 0; i < batchConfig.psds.length; i++) {
            try {
                var psdFile = new File(batchConfig.psds[i]);
                if (!psdFile.exists) throw new Error("PSD 不存在：" + psdFile.fsName);
                originalDoc = app.open(psdFile);
                var r = convertCurrentDoc();
                ok++; images += r.images; nodes += r.nodes;
                log("PSD_OK " + psdFile.fsName + " images=" + r.images + " nodes=" + r.nodes);
            } catch (e) {
                failed++;
                log("PSD_FAIL " + batchConfig.psds[i] + " :: " + e);
            }
        }
    } catch (e) { log("FATAL " + e); failed++; }
    log("BATCH_END ok=" + ok + " failed=" + failed + " images=" + images + " nodes=" + nodes);
    if (logFile != null) logFile.close();
    writeDone((failed == 0 ? "OK" : "ERROR") + "|" + ok + "|" + failed + "|" + images + "|" + nodes);
    try { closeAllDocuments(); } catch (ignored) { }
    try { app.quit(); } catch (ignored) { }
}

function readConfig(file) {
    var cfg = { psds: [], done: "", log: "" };
    file.open("r");
    file.lineFeed = "\n";
    while (!file.eof) {
        var line = file.readln();
        if (line == null) break;
        var eq = line.indexOf("=");
        if (eq < 0) continue;
        var k = line.substring(0, eq);
        var v = safeDecode(line.substring(eq + 1));
        if (k == "PSD") cfg.psds.push(v);
        else if (k == "DONE") cfg.done = v;
        else if (k == "LOG") cfg.log = v;
    }
    file.close();
    return cfg;
}

function writeDone(text) {
    if (!batchConfig.done) return;
    try {
        var f = new File(batchConfig.done);
        if (f.parent != null) f.parent.create();
        f.open("w"); f.lineFeed = "\n"; f.write(text); f.close();
    } catch (e) { log("WRITE_DONE_ERR " + e); }
}

function log(msg) {
    if (logFile == null) return;
    try { logFile.write(msg + "\n"); } catch (ignored) { }
}

function closeAllDocuments() {
    while (app.documents.length > 0) app.documents[0].close(SaveOptions.DONOTSAVECHANGES);
}

// ------------------------------------------------------------------ 转换核心

function convertCurrentDoc() {
    var savedUnits = app.preferences.rulerUnits;
    app.preferences.rulerUnits = Units.PIXELS;

    var baseName = stripSuffix(decodeURI(originalDoc.name), ".psd");
    var projectDir = originalDoc.path;
    var imagesFolder = new Folder(projectDir.fsName + "/" + baseName);
    imagesFolder.create();
    var relImagesDir = imagesFolder.getRelativeURI(projectDir);
    relImagesDir = relImagesDir == "." ? "" : (relImagesDir + "/");

    var canvasW = Math.round(originalDoc.width.as("px"));
    var canvasH = Math.round(originalDoc.height.as("px"));

    // 先读出每个图层的名字与真实边界（后面副本会被 crop，图层引用会失效）
    var layers = [];
    collectLeaves(originalDoc, layers);
    var infos = [];
    for (var i = 0; i < layers.length; i++) {
        var b = layers[i].bounds;
        infos.push({
            name: layerName(layers[i]),
            left: Math.round(b[0].as("px")),
            top: Math.round(b[1].as("px")),
            right: Math.round(b[2].as("px")),
            bottom: Math.round(b[3].as("px"))
        });
    }
    originalDoc.close(SaveOptions.DONOTSAVECHANGES);

    var children = "";
    var childCount = 0;
    var used = {};

    for (var n = 0; n < infos.length; n++) {
        var info = infos[n];
        var w = info.right - info.left;
        var h = info.bottom - info.top;
        if (w <= 0 || h <= 0) continue;

        // 每次从原 PSD 重新打开，避免上一次 crop / merge 污染状态
        var work = app.open(new File(projectDir.fsName + "/" + baseName + ".psd"));
        app.activeDocument = work;

        var leaves = [];
        collectLeaves(work, leaves);
        var target = null;
        // 按原顺序找同名图层（重名取第一个未用的；uniqueName 已保证导出名唯一）
        for (var k = 0; k < leaves.length; k++) {
            if (layerName(leaves[k]) == info.name) { target = leaves[k]; break; }
        }
        if (target == null) { work.close(SaveOptions.DONOTSAVECHANGES); continue; }

        // 隔离目标图层
        for (var m = 0; m < leaves.length; m++) leaves[m].visible = false;
        target.visible = true;
        showChain(target, work);
        work.activeLayer = target;

        // 让 Photoshop 把图层样式烘焙进像素
        try {
            executeAction(stringIDToTypeID("mergeVisible"), new ActionDescriptor(), DialogModes.NO);
        } catch (e) { log("MERGE_ERR " + info.name + " :: " + e); }

        // 裁剪到图层真实边界（含效果扩散），导出
        try {
            var rect = [
                new UnitValue(info.left, "px"), new UnitValue(info.top, "px"),
                new UnitValue(info.right, "px"), new UnitValue(info.bottom, "px")
            ];
            work.crop(rect);
        } catch (e) { log("CROP_ERR " + info.name + " :: " + e); }

        var savename = uniqueName(info.name, used);
        var opts = new ExportOptionsSaveForWeb();
        opts.format = SaveDocumentType.PNG;
        opts.PNG8 = false;
        opts.quality = 100;
        work.exportDocument(new File(imagesFolder.fsName + "/" + savename + ".png"),
            ExportType.SAVEFORWEB, opts);
        work.close(SaveOptions.DONOTSAVECHANGES);

        var cx = info.left + w / 2;
        var cy = canvasH - info.top - h / 2;   // PSD 左上原点 -> Cocos 左下原点
        var pngPath = relImagesDir + savename + ".png";
        var node = '\t\t\t{"Name":"' + escapeJson(savename) + '","ctype":"SpriteObjectData",'
            + '"FileData":{"Type":"Normal","Path":"' + escapeJson(pngPath) + '","Plist":""},'
            + '"Size":{"X":' + w + ',"Y":' + h + '},'
            + '"AnchorPoint":{"ScaleX":0.5,"ScaleY":0.5},'
            + '"Position":{"X":' + cx + ',"Y":' + cy + '}}';
        children += (childCount > 0 ? ",\n" : "") + node;
        childCount++;
        log("SLICE " + info.name + " -> " + savename + ".png " + w + "x" + h);
    }

    var json = '{\n'
        + '  "Name": "' + escapeJson(baseName) + '",\n'
        + '  "Type": "Scene",\n'
        + '  "Version": "3.10.0.0",\n'
        + '  "Content": {\n'
        + '    "Content": {\n'
        + '      "ctype": "GameFileData",\n'
        + '      "UsedResources": [],\n'
        + '      "AnimationList": [],\n'
        + '      "Animation": {"Duration": 0, "Speed": 1, "Timelines": [], "ctype": "TimelineActionData"},\n'
        + '      "ObjectData": {\n'
        + '        "Name": "Root",\n'
        + '        "ctype": "SingleNodeObjectData",\n'
        + '        "Size": {"X": ' + canvasW + ', "Y": ' + canvasH + '},\n'
        + (childCount > 0 ? '        "Children": [\n' + children + '\n        ]\n' : '')
        + '      }\n'
        + '    }\n'
        + '  }\n'
        + '}';

    var layoutFile = new File(projectDir.fsName + "/" + baseName + ".layout.json");
    layoutFile.open("w");
    layoutFile.lineFeed = "\n";
    layoutFile.write(json);
    layoutFile.close();

    app.preferences.rulerUnits = savedUnits;
    return { images: childCount, nodes: childCount };
}

// ------------------------------------------------------------------ 手动模式

function showDialog() {
    if (!originalDoc) { alert("请先打开一个文档再运行切图脚本。"); return; }
    var dialog = new Window("dialog", "LayersToPNG");
    dialog.alignChildren = "fill";
    var group = dialog.add("group");
    group.alignment = "center";
    var runButton = group.add("button", undefined, "OK");
    var cancelButton = group.add("button", undefined, "Cancel");
    cancelButton.onClick = function () { dialog.close(0); };
    runButton.onClick = function () {
        dialog.close(0);
        try { convertCurrentDoc(); alert("切图完成。"); }
        catch (e) { alert("切图失败：" + e); }
    };
    dialog.center();
    dialog.show();
}

// ------------------------------------------------------------------ 工具

function collectLeaves(container, out) {
    for (var i = 0, n = container.layers.length; i < n; i++) {
        var child = container.layers[i];
        if (!child.visible) continue;
        if (child.layers && child.layers.length > 0) collectLeaves(child, out);
        else out.push(child);
    }
}

function showChain(layer, doc) {
    layer.visible = true;
    var p = layer.parent;
    while (p != null && p !== doc) { p.visible = true; p = p.parent; }
}

function uniqueName(raw, used) {
    var base = raw.substr(0, 10).toLowerCase();
    if (base.length == 0) base = "layer";
    var name = base, n = 1;
    while (used[name]) { name = base + "_" + (n++); }
    used[name] = true;
    return name;
}

function layerName(layer) {
    var name = "";
    try { name = String(layer.name); } catch (ignored) { }
    return stripSuffix(name, ".png").replace(/[:\/\\*\?\"\<\>\|\.\%\$\s]/g, "_").replace(/^_+|_+$/g, "");
}

function stripSuffix(str, suffix) {
    if (str.length >= suffix.length
        && str.substring(str.length - suffix.length).toLowerCase() == suffix.toLowerCase())
        return str.substring(0, str.length - suffix.length);
    return str;
}

function escapeJson(value) {
    return String(value).replace(/\\/g, "\\\\").replace(/"/g, '\\"')
        .replace(/\n/g, "\\n").replace(/\r/g, "\\r").replace(/\t/g, "\\t");
}

function safeDecode(value) {
    try { return decodeURI(value); } catch (ignored) { return value; }
}

function scriptSibling(name) {
    try {
        var self = new File($.fileName);
        return new File(self.parent.fsName + "/" + name);
    } catch (ignored) { return null; }
}
