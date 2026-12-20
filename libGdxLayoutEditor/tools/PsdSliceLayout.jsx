// Photoshop 切图脚本：把每个可见图层单独导出为带 alpha 的 PNG，并直接写出编辑器可打开的布局 JSON。
// 产物：<PSD 所在目录>/<PSD 文件名>.layout.json 与 <PSD 所在目录>/<PSD 文件名>/*.png。
// 即布局 JSON 放外层，PNG 图片目录直接用 PSD 文件名，方便整体拷入 CocosResource。
// 不再产出中间的切图描述 JSON；若发现旧的 <PSD 文件名>.json 会顺手删掉。
// 每个图层的中心坐标与尺寸按左下原点写入 Position / Size，与 Cocos 一致。
// 图层不透明度 / 蒙版已由 Photoshop 烘焙进 PNG，Java 侧不再解析 PSD 二进制。

// 输出目录：布局 JSON 与 PSD 同级，PNG 放在与 PSD 同名的一级目录（不再用 images 子目录）。
// 例如 1_2_3_reset.psd -> 1_2_3_reset.layout.json + 1_2_3_reset/*.png
var imagesDir = "";
var projectDir = "";

var originalDoc;
try {
    originalDoc = app.activeDocument;
} catch (ignored) {
}
showDialog();

function run() {
    // JSON next to the PSD; PNGs directly inside a folder named after the PSD.
    var baseName = psdBaseName();
    projectDir = "./";
    imagesDir = "./" + baseName + "/";

    var absProjectDir = absolutePath(projectDir);
    new Folder(absProjectDir).create();
    var absImagesDir = absolutePath(imagesDir);
    var imagesFolder = new Folder(absImagesDir);
    imagesFolder.create();
    var relImagesDir = imagesFolder.getRelativeURI(absProjectDir);
    relImagesDir = relImagesDir == "." ? "" : (relImagesDir + "/");

    activeDocument.duplicate();

    // Rasterize all layers.
    try {
        executeAction(stringIDToTypeID("rasterizeAll"), undefined, DialogModes.NO);
    } catch (ignored) {
    }

    // Collect and hide layers.
    var layers = [];
    collectLayers(activeDocument, layers);
    var layersCount = layers.length;

    storeHistory();

    // Collect each sprite's Cocos node JSON: center position (bottom-left origin) + size.
    var children = "";
    var childCount = 0;
    var slt = {};

    // Store the slot names and layers for each skin.
    for (var i = layersCount - 1; i >= 0; i--) {
        var layer = layers[i];

        var name = layerName(layer).substr(0, 10);

        var idx = 1;
        var savename = name.toLowerCase();
        while (slt[savename]) {
            savename = name + "_" + idx;
            idx++;
        }
        slt[savename] = true;

        //alert(savename);


        var x = activeDocument.width.as("px");
        var y = activeDocument.height.as("px");

        layer.visible = true;
        if (!layer.isBackgroundLayer) activeDocument.trim(TrimType.TRANSPARENT, false, true, true, false);
        x -= activeDocument.width.as("px");
        y -= activeDocument.height.as("px");
        if (!layer.isBackgroundLayer) activeDocument.trim(TrimType.TRANSPARENT, true, false, false, true);
        var width = activeDocument.width.as("px");
        var height = activeDocument.height.as("px");

        // Save image.
        //activeDocument.saveAs(new File(absImagesDir + savename), new PNGSaveOptions(), true, Extension.LOWERCASE);

		var opts, file;
        opts = new ExportOptionsSaveForWeb();
        opts.format = SaveDocumentType.PNG;
        opts.PNG8 = false;
        opts.quality = 100;

        pngFile = new File(absImagesDir + savename+".png");
        activeDocument.exportDocument(pngFile, ExportType.SAVEFORWEB, opts);
		

        restoreHistory();
        layer.visible = false;

        x += Math.round(width) / 2;
        y += Math.round(height) / 2;

        // Build a Cocos SpriteObjectData node. Path is relative to the layout JSON (which sits next to the PSD).
        var pngPath = relImagesDir + savename + ".png";
        var node = '\t\t\t{"Name":"' + escapeJson(savename) + '","ctype":"SpriteObjectData",'
            + '"FileData":{"Type":"Normal","Path":"' + escapeJson(pngPath) + '","Plist":""},'
            + '"Size":{"X":' + Math.round(width) + ',"Y":' + Math.round(height) + '},'
            + '"AnchorPoint":{"ScaleX":0.5,"ScaleY":0.5},'
            + '"Position":{"X":' + x + ',"Y":' + y + '}}';
        children += (childCount > 0 ? ",\n" : "") + node;
        childCount++;
    }

    activeDocument.close(SaveOptions.DONOTSAVECHANGES);

    // Assemble the editor-native Cocos runtime JSON, matching SlicedImportFormat's output structure.
    var canvasW = Math.round(originalDoc.width.as("px"));
    var canvasH = Math.round(originalDoc.height.as("px"));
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

    // Output the layout JSON file directly; remove any old sliced-description JSON left by earlier scripts.
    var file = new File(absProjectDir + baseName + ".layout.json");
    file.remove();
    file.open("w", "TEXT");
    file.lineFeed = "\n";
    file.write(json);
    file.close();
    var oldDescription = new File(absProjectDir + baseName + ".json");
    if (oldDescription.exists) oldDescription.remove();
}

// Dialog and settings:

function showDialog() {
    if (!originalDoc) {
        alert("Please open a document before running the LayersToPNG script.");
        return;
    }
    if (!hasFilePath()) {
        alert("Please save the document before running the LayersToPNG script.");
        return;
    }

    var dialog = new Window("dialog", "Spine LayersToPNG");
    dialog.alignChildren = "fill";

    var group = dialog.add("group");
    group.alignment = "center";
    var runButton = group.add("button", undefined, "OK");
    var cancelButton = group.add("button", undefined, "Cancel");
    cancelButton.onClick = function () {
        dialog.close(0);
        return;
    };

    dialog.onClose = function () {
    };

    runButton.onClick = function () {
        dialog.close(0);

        var rulerUnits = app.preferences.rulerUnits;
        app.preferences.rulerUnits = Units.PIXELS;
        try {
            run();
        } catch (e) {
            alert("An unexpected error has occurred.\n\nTo debug, run the LayersToPNG script using Adobe ExtendScript "
                + "with \"Debug > Do not break on guarded exceptions\" unchecked.");
            debugger;
        } finally {
            if (activeDocument != originalDoc) activeDocument.close(SaveOptions.DONOTSAVECHANGES);
            app.preferences.rulerUnits = rulerUnits;
        }
    };

    dialog.center();
    dialog.show();
}

// Photoshop utility:

var historyIndex;
function storeHistory() {
    historyIndex = activeDocument.historyStates.length - 1;
}
function restoreHistory() {
    activeDocument.activeHistoryState = activeDocument.historyStates[historyIndex];
}

function collectLayers(layer, collect) {
    for (var i = 0, n = layer.layers.length; i < n; i++) {
        var child = layer.layers[i];
        if (!child.visible)
            continue;
        if (child.bounds[2] == 0 && child.bounds[3] == 0) continue;
        if (child.layers && child.layers.length > 0)
            collectLayers(child, collect);
        else if (child.kind == LayerKind.NORMAL) {
            collect.push(child);
            child.visible = false;
        }
    }
}

function psdBaseName() {
    var name = decodeURI(originalDoc.name);
    var dot = name.lastIndexOf(".");
    return dot > 0 ? name.substring(0, dot) : name;
}

function hasFilePath() {
    var ref = new ActionReference();
    ref.putEnumerated(charIDToTypeID("Dcmn"), charIDToTypeID("Ordn"), charIDToTypeID("Trgt"));
    return executeActionGet(ref).hasKey(stringIDToTypeID("fileReference"));
}

function absolutePath(path) {
    path = trim(path);
    if (path.length == 0)
        path = activeDocument.path.toString();
    else if (imagesDir.indexOf("./") == 0)
        path = activeDocument.path + path.substring(1);
    path = path.replace(/\\/g, "/");
    if (path.substring(path.length - 1) != "/") path += "/";
    return path;
}

// JavaScript utility:

function trim(value) {
    return value.replace(/^\s+|\s+$/g, "");
    // return value.replace(/[\s\\/:\*\?\.\"<>\|]/g, "_");
}

function escapeJson(value) {
    return String(value).replace(/\\/g, "\\\\").replace(/"/g, '\\"')
        .replace(/\n/g, "\\n").replace(/\r/g, "\\r").replace(/\t/g, "\\t");
}

function endsWith(str, suffix) {
    return str.indexOf(suffix, str.length - suffix.length) !== -1;
}

function stripSuffix(str, suffix) {
    if (endsWith(str.toLowerCase(), suffix.toLowerCase())) str = str.substring(0, str.length - suffix.length);
    return str;
}

function layerName(layer) {
    var reg=new RegExp(" ","g");

    return stripSuffix(trim(layer.name), ".png").replace(/[:\/\\*\?\"\<\>\|\.\%\$]/g, "_").replace(reg,"_");
}
