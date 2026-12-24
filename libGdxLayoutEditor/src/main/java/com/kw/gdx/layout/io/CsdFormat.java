package com.kw.gdx.layout.io;


import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutFile;
import com.kw.gdx.layout.asset.AtlasManifest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Cocos Studio .csd (XML) 与编辑器使用的 cocos2d-x 运行时 JSON 之间的双向转换。
 *
 * <p>.csd 与 JSON 的字段一一对应：XML 属性/子元素即 JSON 的键。Cocos Studio 用
 * {@code <AbstractNodeData>} 表示所有节点，根节点 {@code GameNodeObjectData} 在运行时
 * 布局里对应 {@code SingleNodeObjectData}。该项目里的图片都是独立 PNG，{@code Plist}
 * 指向的 .csi 只是打包清单而非真正的合图，因此导入时把 MarkedSubImage 归正为 Normal
 * 单图，让预览与编辑按 Path 直接命中图片。</p>
 */
public final class CsdFormat {
    private CsdFormat() { }

    /** 是否为可转换的 .csd 文件。 */
    public static boolean isCsd(Path file) {
        return file != null && file.getFileName() != null
                && file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".csd");
    }

    // ---------- XML -> JSON ----------

    /** 读取 .csd 文本并转换为 cocos 运行时 JSON（无 base 时只按扩展名归正资源）。 */
    public static JsonValue fromCsd(byte[] bytes) throws IOException {
        return fromCsd(bytes, null);
    }

    /** 读取 .csd 文本并转换为 cocos 运行时 JSON。base 用于判断 plist 是否真实存在。 */
    public static JsonValue fromCsd(byte[] bytes, Path base) throws IOException {
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        Document doc;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            // 关闭外部实体解析，避免 XXE；.csd 是纯数据文件，不需要 DTD / 网络。
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            doc = factory.newDocumentBuilder().parse(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
        } catch (ParserConfigurationException | SAXException e) {
            throw new IOException("无法解析 Cocos Studio XML：" + e.getMessage(), e);
        }
        Element root = doc.getDocumentElement();
        if (!"GameFile".equals(root.getTagName()))
            throw new IOException("不是有效的 .csd 文件（根元素应为 GameFile）");

        JsonValue out = new JsonValue(JsonValue.ValueType.object);
        // 顶层属性：Name / Type / Version / ID 位于 <PropertyGroup> 子元素上
        Element propertyGroup = firstChild(root, "PropertyGroup");
        if (propertyGroup != null) copyAttributes(propertyGroup, out, null);
        copyAttributes(root, out, null);
        JsonValue content = new JsonValue(JsonValue.ValueType.object);
        out.addChild("Content", content);

        Element project = firstChild(root, "Content");
        if (project == null) throw new IOException(".csd 缺少 Content 节点");
        JsonValue inner = new JsonValue(JsonValue.ValueType.object);
        // .csd 的 GameProjectContent 在运行时布局里对应 GameFileData，且 ctype 位于内层 Content 上。
        inner.addChild("ctype", new JsonValue("GameFileData"));
        content.addChild("Content", inner);

        // Content.Content 下的子节点：Animation / AnimationList / ObjectData ...
        for (Element child : children(project)) {
            String tag = child.getTagName();
            if ("Content".equals(tag)) {
                for (Element node : children(child)) addContentChild(inner, node);
            } else {
                addContentChild(inner, child);
            }
        }
        // 运行时格式需要的基础字段
        if (!inner.has("UsedResources")) inner.addChild("UsedResources", new JsonValue(JsonValue.ValueType.array));
        if (!inner.has("AnimationList")) inner.addChild("AnimationList", new JsonValue(JsonValue.ValueType.array));
        if (!inner.has("Animation")) {
            JsonValue anim = new JsonValue(JsonValue.ValueType.object);
            anim.addChild("Duration", new JsonValue(0));
            anim.addChild("Speed", new JsonValue(1));
            anim.addChild("Timelines", new JsonValue(JsonValue.ValueType.array));
            anim.addChild("ctype", new JsonValue("TimelineActionData"));
            inner.addChild("Animation", anim);
        }
        JsonValue object = inner.get("ObjectData");
        if (object == null) throw new IOException(".csd 缺少 ObjectData 根节点");
        // 运行时根用 SingleNodeObjectData，并保留 Name=Root 的语义（编辑器按 ctype 判定 kind）
        if ("GameNodeObjectData".equals(object.getString("ctype", "")))
            object.get("ctype").set("SingleNodeObjectData");
        normalize(object, base);
        return out;
    }

    /** 把 Content.Content 下的一个元素加入父 JSON。 */
    private static void addContentChild(JsonValue parent, Element element) {
        String tag = element.getTagName();
        JsonValue value = elementToJson(element);
        if ("ObjectData".equals(tag)) {
            parent.addChild("ObjectData", value);
        } else if ("Animation".equals(tag)) {
            JsonValue anim = value;
            if (!anim.has("Timelines")) {
                JsonValue t = new JsonValue(JsonValue.ValueType.array);
                for (Element child : children(element)) {
                    if ("Timelines".equals(child.getTagName())) {
                        for (Element tl : children(child)) t.addChild(elementToJson(tl));
                    }
                }
                anim.addChild("Timelines", t);
            }
            if (!anim.has("ctype")) anim.addChild("ctype", new JsonValue("TimelineActionData"));
            parent.addChild("Animation", anim);
        } else if ("AnimationList".equals(tag)) {
            JsonValue list = new JsonValue(JsonValue.ValueType.array);
            for (Element child : children(element)) list.addChild(elementToJson(child));
            parent.addChild("AnimationList", list);
        } else if ("UsedResources".equals(tag)) {
            JsonValue list = new JsonValue(JsonValue.ValueType.array);
            for (Element child : children(element)) {
                String path = child.getAttribute("Path");
                if (!path.isEmpty()) list.addChild(new JsonValue(path));
            }
            parent.addChild("UsedResources", list);
        } else {
            parent.addChild(tag, value);
        }
    }

    /** 一个 XML 元素 -> JsonValue：属性为标量字段，子元素为对象/数组字段。 */
    private static JsonValue elementToJson(Element element) {
        JsonValue obj = new JsonValue(JsonValue.ValueType.object);
        copyAttributes(element, obj, null);
        for (Element child : children(element)) {
            String tag = child.getTagName();
            if ("Children".equals(tag)) {
                JsonValue list = new JsonValue(JsonValue.ValueType.array);
                for (Element node : children(child)) list.addChild(elementToJson(node));
                obj.addChild("Children", list);
            } else if ("PrePosition".equals(tag) || "PreSize".equals(tag)) {
                obj.addChild(tag, pairOrEmpty(child, "X", "Y", 0));
            } else {
                // 其余子元素是对象（Size/AnchorPoint/Position/Scale/CColor/FileData ...）
                NamedNodeMap attrs = child.getAttributes();
                if (attrs == null || attrs.getLength() == 0) {
                    // 空元素：按标签给出合理的零值，避免预览时 NPE
                    if ("AnchorPoint".equals(tag)) {
                        JsonValue p = new JsonValue(JsonValue.ValueType.object);
                        p.addChild("ScaleX", new JsonValue(0));
                        p.addChild("ScaleY", new JsonValue(0));
                        obj.addChild(tag, p);
                    } else if ("Position".equals(tag)) {
                        JsonValue p = new JsonValue(JsonValue.ValueType.object);
                        p.addChild("X", new JsonValue(0));
                        p.addChild("Y", new JsonValue(0));
                        obj.addChild(tag, p);
                    } else {
                        obj.addChild(tag, new JsonValue(JsonValue.ValueType.object));
                    }
                } else {
                    obj.addChild(tag, elementToJson(child));
                }
            }
        }
        return obj;
    }

    private static JsonValue pairOrEmpty(Element e, String a, String b, float fallback) {
        JsonValue p = new JsonValue(JsonValue.ValueType.object);
        p.addChild(a, numberOr(e.getAttribute(a), fallback));
        p.addChild(b, numberOr(e.getAttribute(b), fallback));
        return p;
    }

    private static void copyAttributes(Element element, JsonValue obj, String[] skip) {
        NamedNodeMap attrs = element.getAttributes();
        if (attrs == null) return;
        for (int i = 0; i < attrs.getLength(); i++) {
            Node attr = attrs.item(i);
            String key = attr.getNodeName();
            if (skip != null) {
                boolean found = false;
                for (String s : skip) if (s.equals(key)) { found = true; break; }
                if (found) continue;
            }
            obj.addChild(key, typed(attr.getNodeValue()));
        }
    }

    /** XML 属性值转成合适的 JSON 标量：能解析成数字的用数字，其余用字符串。 */
    private static JsonValue typed(String raw) {
        if (raw == null) return new JsonValue("");
        String v = raw.trim();
        if (v.isEmpty()) return new JsonValue("");
        if (v.equals("True") || v.equals("true")) return new JsonValue(true);
        if (v.equals("False") || v.equals("false")) return new JsonValue(false);
        if (NUMBER.matcher(v).matches()) {
            try {
                double d = Double.parseDouble(v);
                if (d == Math.rint(d) && Math.abs(d) < 9.007199254740992E15) return new JsonValue((long) d);
                return new JsonValue(d);
            } catch (NumberFormatException ignored) { /* 落到字符串 */ }
        }
        return new JsonValue(raw);
    }

    private static JsonValue numberOr(String raw, float fallback) {
        try {
            return new JsonValue(Double.parseDouble(raw.trim()));
        } catch (RuntimeException e) {
            return new JsonValue((double) fallback);
        }
    }

    private static final Pattern NUMBER = Pattern.compile("[+-]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][+-]?\\d+)?");

    /** 递归修正节点：把独立 PNG 从 MarkedSubImage 归正为 Normal，去掉无效的 plist 引用。 */
    private static void normalize(JsonValue node, Path base) {
        // 补齐锚点 / 位置的缺省分量：Cocos 里 <AnchorPoint ScaleY="0.5000" /> 表示 X 默认为 0
        JsonValue anchor = node.get("AnchorPoint");
        if (anchor != null && anchor.isObject()) {
            if (!anchor.has("ScaleX")) anchor.addChild("ScaleX", new JsonValue(0));
            if (!anchor.has("ScaleY")) anchor.addChild("ScaleY", new JsonValue(0));
        }
        JsonValue position = node.get("Position");
        if (position != null && position.isObject()) {
            if (!position.has("X")) position.addChild("X", new JsonValue(0));
            if (!position.has("Y")) position.addChild("Y", new JsonValue(0));
        }
        JsonValue file = node.get("FileData");
        if (file == null) file = node.get("LabelBMFontFile_CNB");
        if (file != null) {
            String plist = file.getString("Plist", "");
            String type = file.getString("Type", "");
            boolean imageType = "MarkedSubImage".equals(type) || "PlistSubImage".equals(type);
            // 只有指向真实合图的引用才保留；.csi 只是打包清单，指向的 .plist 若不存在，
            // 图片就按 Path 独立存在，归正为 Normal 单图让预览按独立 PNG 加载。
            boolean realAtlas = false;
            if (!plist.isEmpty() && base != null) {
                Path resolved = base.resolve(plist).normalize();
                realAtlas = Files.isRegularFile(resolved);
            }
            if (!plist.isEmpty() && !realAtlas) {
                if (file.has("Plist")) file.get("Plist").set("");
                if (imageType && file.has("Type")) file.get("Type").set("Normal");
            }
        }
        JsonValue children = node.get("Children");
        if (children != null) for (JsonValue child : children) normalize(child, base);
    }

    // ---------- JSON -> XML ----------

    /** 把运行时 JSON 转成 .csd XML 文本。 */
    public static byte[] toCsd(JsonValue json) throws IOException {
        if (json == null) throw new IOException("布局为空，无法导出 .csd");
        JsonValue content = json.get("Content");
        JsonValue inner = content == null ? null : content.get("Content");
        JsonValue object = inner == null ? null : inner.get("ObjectData");
        if (object == null) throw new IOException("找不到 Content.Content.ObjectData，无法导出 .csd");
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
        sb.append("<GameFile");
        scalarAttrs(json, sb, "Name", "Type", "Version", "ID");
        sb.append(">\n");
        sb.append("  <Content ctype=\"").append(xml(content == null ? "" : content.getString("ctype", "GameProjectContent"))).append("\">\n");
        sb.append("    <Content>\n");
        // Animation
        JsonValue anim = inner.get("Animation");
        if (anim != null) sb.append(animationXml(anim, 6));
        else sb.append(indent(6)).append("<Animation Duration=\"0\" Speed=\"1.0000\" />\n");
        // AnimationList / UsedResources
        sb.append(listXml(inner.get("AnimationList"), "AnimationList", 6));
        sb.append(listXml(inner.get("UsedResources"), "UsedResources", 6, "Path"));
        // 根节点（强制 ObjectData 标签，Cocos Studio 约定）
        sb.append(nodeXml(object, "ObjectData", 6, true));
        sb.append("    </Content>\n");
        sb.append("  </Content>\n");
        sb.append("</GameFile>\n");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String animationXml(JsonValue anim, int indent) {
        StringBuilder sb = new StringBuilder();
        sb.append(indent(indent)).append("<Animation");
        scalarAttrs(anim, sb, "Duration", "Speed");
        JsonValue timelines = anim.get("Timelines");
        if (timelines == null || timelines.size == 0) {
            sb.append(" />\n");
        } else {
            sb.append(">\n");
            sb.append(indent(indent + 2)).append("<Timelines>\n");
            for (JsonValue tl : timelines) sb.append(nodeXml(tl, "AbstractNodeData", indent + 4));
            sb.append(indent(indent + 2)).append("</Timelines>\n");
            sb.append(indent(indent)).append("</Animation>\n");
        }
        return sb.toString();
    }

    private static String listXml(JsonValue list, String tag, int indent, String... itemAttrs) {
        StringBuilder sb = new StringBuilder();
        if (list == null || list.size == 0) {
            sb.append(indent(indent)).append("<").append(tag).append(" />\n");
            return sb.toString();
        }
        sb.append(indent(indent)).append("<").append(tag).append(">\n");
        for (JsonValue item : list) {
            sb.append(indent(indent + 2)).append("<");
            if (item.isObject()) {
                sb.append(elementName(item, "AbstractNodeData"));
                scalarAttrs(item, sb);
                sb.append(" />\n");
            } else {
                String itemTag = "UsedResources".equals(tag) ? "FilePathData" : "AbstractNodeData";
                String attr = itemAttrs.length > 0 ? itemAttrs[0] : "Path";
                sb.append(itemTag).append(' ').append(attr).append("=\"").append(xml(item.asString())).append("\" />\n");
            }
        }
        sb.append(indent(indent)).append("</").append(tag).append(">\n");
        return sb.toString();
    }

    /** 递归把一个节点 JSON 写成 XML；tag 为外层标签名（ObjectData / AbstractNodeData）。 */
    private static String nodeXml(JsonValue node, String tag, int indent) {
        return nodeXml(node, tag, indent, false);
    }

    /** forceTag 时强制使用传入标签名，忽略 ctype（根节点必须是 ObjectData）。 */
    private static String nodeXml(JsonValue node, String tag, int indent, boolean forceTag) {
        if (node == null) return "";
        StringBuilder sb = new StringBuilder();
        String openTag = forceTag ? tag : elementName(node, tag);
        sb.append(indent(indent)).append("<").append(openTag);
        scalarAttrs(node, sb);
        List<JsonValue> children = new ArrayList<>();
        for (JsonValue child : node) children.add(child);
        boolean hasChildren = children.stream().anyMatch(c ->
                !"Children".equals(c.name) && !isScalar(c) && !(c.name != null && c.name.startsWith("_")));
        if (!hasChildren) {
            sb.append(" />\n");
            return sb.toString();
        }
        sb.append(">\n");
        for (JsonValue child : children) {
            String name = child.name;
            if (name == null) continue;
            if ("Children".equals(name)) {
                if (child.isArray() && child.size > 0) {
                    sb.append(indent(indent + 2)).append("<Children>\n");
                    for (JsonValue c : child) sb.append(nodeXml(c, "AbstractNodeData", indent + 4));
                    sb.append(indent(indent + 2)).append("</Children>\n");
                }
            } else if (isScalar(child)) {
                // 已作为属性输出
            } else if (child.isArray()) {
                sb.append(listXml(child, name, indent + 2));
            } else {
                sb.append(objectXml(child, name, indent + 2));
            }
        }
        sb.append(indent(indent)).append("</").append(openTag).append(">\n");
        return sb.toString();
    }

    private static String objectXml(JsonValue obj, String tag, int indent) {
        NamedNodeMap unused = null; // 仅用于强调这里按元素而非属性输出
        if (unused != null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append(indent(indent)).append("<").append(tag);
        scalarAttrs(obj, sb);
        List<JsonValue> rest = new ArrayList<>();
        for (JsonValue child : obj) if (!isScalar(child)) rest.add(child);
        if (rest.isEmpty()) {
            sb.append(" />\n");
            return sb.toString();
        }
        sb.append(">\n");
        for (JsonValue child : rest) {
            if (child.isArray()) sb.append(listXml(child, child.name, indent + 2));
            else sb.append(objectXml(child, child.name, indent + 2));
        }
        sb.append(indent(indent)).append("</").append(tag).append(">\n");
        return sb.toString();
    }

    private static String elementName(JsonValue node, String fallback) {
        String ctype = node.getString("ctype", "");
        return ctype.isEmpty() ? fallback : "AbstractNodeData";
    }

    /** 写出标量字段为 XML 属性。bool/number 原样，字符串做 XML 转义。 */
    private static void scalarAttrs(JsonValue node, StringBuilder sb, String... only) {
        for (JsonValue v : node) {
            if (v.name == null || !isScalar(v)) continue;
            if (only != null && only.length > 0) {
                boolean found = false;
                for (String key : only) if (key.equals(v.name)) { found = true; break; }
                if (!found) continue;
            }
            sb.append(' ').append(xmlName(v.name)).append("=\"").append(xml(scalarText(v))).append('"');
        }
    }

    private static boolean isScalar(JsonValue v) {
        return v.isBoolean() || v.isNumber() || v.isString() || v.isLong();
    }

    private static String scalarText(JsonValue v) {
        if (v.isBoolean()) return v.asBoolean() ? "True" : "False";
        if (v.isNumber() || v.isLong()) {
            double d = v.asDouble();
            if (d == Math.rint(d) && Math.abs(d) < 9.007199254740992E15) return Long.toString((long) d);
            return Double.toString(d);
        }
        return v.asString();
    }

    private static String xmlName(String name) {
        return name == null ? "" : name;
    }

    private static String xml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }

    private static String indent(int spaces) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < spaces; i++) sb.append(' ');
        return sb.toString();
    }

    // ---------- 文件级辅助 ----------

    /** 从 .csd 生成可直接交给 LayoutDocument.read 的 JSON 字节。 */
    public static byte[] csdToJsonBytes(byte[] csd, Path base) throws IOException {
        JsonValue json = fromCsd(csd, base);
        String text = json.prettyPrint(JsonWriter.OutputType.json, 0) + "\n";
        return text.getBytes(StandardCharsets.UTF_8);
    }

    /** 校验转换结果后再替换目标文件。 */
    public static void exportFile(Path source, Path target, boolean replace) throws IOException {
        writeChecked(jsonFileToCsd(source), source.getParent(), target, replace);
    }

    private static void writeChecked(byte[] bytes, Path base, Path target, boolean replace) throws IOException {
        csdToJsonBytes(bytes, base);
        Files.createDirectories(target.getParent());
        Path tmp = Files.createTempFile(target.getParent(), ".csd-out-", ".tmp");
        try {
            Files.write(tmp, bytes);
            if (!replace) Files.move(tmp, target);
            else {
                try {
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    public static final class ExportResult {
        public int written, skipped, resources, skippedResources;
        public final List<String> errors = new ArrayList<>();
    }

    /** 输入为项目资源索引的相对路径，单个文件失败时继续导出其余布局。 */
    public static ExportResult exportAll(Path root, List<Path> layouts, Path out, boolean replace) {
        root = root.toAbsolutePath().normalize();
        out = out.toAbsolutePath().normalize();
        ExportResult result = new ExportResult();
        List<Path> sources = new ArrayList<>();
        for (Path rel : layouts) {
            if (rel.isAbsolute() || rel.normalize().startsWith("..") ||
                    !rel.toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                result.errors.add("布局路径无效    " + rel);
            else sources.add(root.resolve(rel).normalize());
        }
        FinalExport.Plan plan;
        try {
            plan = FinalExport.dependencies(sources, root, out);
        } catch (IOException ex) {
            result.errors.add(ex.getMessage());
            return result;
        }
        result.errors.addAll(plan.missing);
        for (java.util.Map.Entry<Path, Path> entry : plan.resources.entrySet()) {
            try {
                Path target = plan.target(entry.getValue());
                boolean exists = Files.exists(target);
                if (exists && !replace) {
                    result.skippedResources++;
                    continue;
                }
                Files.createDirectories(target.getParent());
                if (exists) Files.copy(entry.getKey(), target, StandardCopyOption.REPLACE_EXISTING);
                else Files.copy(entry.getKey(), target);
                result.resources++;
            } catch (Exception ex) {
                result.errors.add(entry.getValue() + "    " + ex.getMessage());
            }
        }
        java.util.Set<Path> targets = new java.util.HashSet<>();
        for (Path rel : plan.layouts.values()) {
            try {
                Path target = plan.target(rel.resolveSibling(rel.getFileName().toString().replaceFirst("(?i)[.]json$", ".csd")));
                if (!targets.add(target)) throw new IOException("输出文件重名");
                boolean exists = Files.exists(target);
                if (exists && !replace) {
                    result.skipped++;
                    continue;
                }
                writeChecked(projectCsd(root.resolve(rel), root), root, target, exists);
                result.written++;
            } catch (Exception ex) {
                result.errors.add(rel + "    " + ex.getMessage());
            }
        }
        return result;
    }

    private static byte[] projectCsd(Path source, Path root) throws IOException {
        LayoutDocument doc = LayoutDocument.read(source);
        byte[] encoded = new LayoutFile(doc, doc.resourceBase()).encode(root);
        JsonValue json = new JsonReader().parse(new String(encoded, StandardCharsets.UTF_8));
        JsonValue content = json.get("Content").get("Content");
        // Cocos Studio 使用生成的 plist，子图名保持不变。
        java.util.function.Consumer<JsonValue> convert = item -> {
            Path path = root.resolve(item.asString());
            if (AtlasManifest.isManifest(path))
                item.set(root.relativize(AtlasManifest.atlasPath(path)).toString().replace('\\', '/'));
        };
        LayoutDocument.resourcePaths(content.get("ObjectData"), convert);
        for (JsonValue item : content.get("UsedResources")) convert.accept(item);
        return toCsd(json);
    }

    /** 从布局 JSON 文件生成 .csd 字节。 */
    public static byte[] jsonFileToCsd(Path jsonFile) throws IOException {
        return toCsd(new JsonReader().parse(new String(Files.readAllBytes(jsonFile), StandardCharsets.UTF_8)));
    }

    // ---------- DOM 辅助 ----------

    private static List<Element> children(Element parent) {
        List<Element> result = new ArrayList<>();
        NodeList nodes = parent.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node n = nodes.item(i);
            if (n.getNodeType() == Node.ELEMENT_NODE) result.add((Element) n);
        }
        return result;
    }

    private static Element firstChild(Element parent, String tag) {
        for (Element e : children(parent)) if (tag.equals(e.getTagName())) return e;
        return null;
    }
}
