package com.kw.gdx.layout.codegen;
import com.kw.gdx.layout.core.CodeGenMarks;
import com.kw.gdx.layout.core.LayoutAnim;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;



import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 把一个 Cocos 布局 JSON 生成为 dominoes 项目风格的 Java 加载代码。
 *
 * <p>参照 {@code PlayCountDialog} 这类既有 Dialog：类上标注
 * {@code @ScreenResource(mainCocosPath = "cocos/xxx.json")}，{@code initView()} 里只对
 * <b>被标记</b>的节点 {@code findActor("名字")}——标记由 {@link CodeGenMarks} 存在节点 JSON 中，
 * 通过属性面板的「加动画调用 / 事件绑定」配置。新事件与引用使用 {@link BindingCode}，
 * 只生成标记节点及其事件目标。旧布局仍可使用下列独立模板。</p>
 *
 * <p>旧版标记：</p>
 * <ul>
 *   <li>{@code Listener}：生成 {@code setTouchable} + 空的 {@code DmnOrdinaryButtonListener}
 *       点击回调，业务在 TODO 处补充；</li>
 *   <li>{@code Animation}：生成该节点动画的 {@code addAction(...)} 调用，表达式由外部通过
 *       {@link Options#animations} 提供（复用 {@link LayoutAnim}）；没配动画的节点输出 TODO 占位。</li>
 * </ul>
 *
 * <p>纯字符串处理，不依赖 Swing / GL。使用新事件时还需一同保存 Result.bindingSource。</p>
 */
public final class LayoutCodeGen {
    /** 生成参数；{@link #defaults(LayoutDocument)} 给出与 dominoes 项目一致的默认值。 */
    public static final class Options {
        public String className;
        public String packageName = "com.tony.dominoes.dialog";
        public String baseClass = "DmnBaseDialog";
        public String baseImport = "com.tony.dominoes.dialog.DmnBaseDialog";
        public String listenerClass = "DmnOrdinaryButtonListener";
        public String listenerImport = "com.tony.dominoes.listener.DmnOrdinaryButtonListener";
        public String cocosPath;
        public String subCocosPath = "";
        /** 节点名 → 动画 addAction 表达式（由 LayoutAnim.actionExpr 生成）；null 表示标记了动画但没配置。 */
        public final Map<String, String> animations = new LinkedHashMap<>();
        /** 未标记任何节点时是否仍输出 findActor 全部节点（兼容旧行为，默认 false）。 */
        public boolean includeAllWhenEmpty = false;
    }

    /** 生成结果：完整类 + 可粘贴片段，以及统计信息。 */
    public static final class Result {
        public final String full;
        public final String snippet;
        /** 新版 Dialog 使用的绑定类，旧版独立模板为 null。 */
        public final String bindingSource;
        public final int nodes;
        public final int clicks;
        public final int animations;

        public Result(String full, String snippet, int nodes, int clicks, int animations) {
            this(full, snippet, nodes, clicks, animations, null);
        }

        private Result(String full, String snippet, int nodes, int clicks, int animations, String bindingSource) {
            this.bindingSource = bindingSource;
            this.full = full;
            this.snippet = snippet;
            this.nodes = nodes;
            this.clicks = clicks;
            this.animations = animations;
        }
    }

    private static final Set<String> KEYWORDS = new HashSet<>(Arrays.asList(
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const",
            "continue", "default", "do", "double", "else", "enum", "extends", "final", "finally", "float",
            "for", "goto", "if", "implements", "import", "instanceof", "int", "interface", "long", "native",
            "new", "package", "private", "protected", "public", "return", "short", "static", "strictfp",
            "super", "switch", "synchronized", "this", "throw", "throws", "transient", "try", "void",
            "volatile", "while", "true", "false", "null", "_"));

    private LayoutCodeGen() {
    }

    /** 从布局文件推断默认参数：类名取文件名转驼峰 + Dialog，资源路径取 cocos/文件名.json。 */
    public static Options defaults(LayoutDocument doc) {
        return defaultsForPath(doc == null ? null : doc.file);
    }

    public static Options defaultsForPath(java.nio.file.Path path) {
        Options o = new Options();
        String base = baseName(path == null ? "Layout" : path.getFileName().toString());
        o.className = dialogName(base);
        o.cocosPath = "cocos/" + base + ".json";
        return o;
    }

    public static Result generate(LayoutDocument doc, Options options) {
        if (doc == null) throw new IllegalArgumentException("尚未打开布局");
        Options o = options == null ? defaults(doc) : options;
        if (BindingCode.hasConfiguration(doc)) {
            BindingCode bindings = BindingCode.generate(doc, o);
            bindings.requireValid();
            return new Result(bindings.dialog, bindings.example, bindings.nodes, bindings.clicks,
                    bindings.animations, bindings.source);
        }
        List<Entry> entries = new ArrayList<>();
        Set<String> used = new HashSet<>();
        collect(doc.root, entries, used);

        // 没有任何标记时，可选退回旧行为（全部命名节点），默认不输出任何节点。
        if (entries.isEmpty() && o.includeAllWhenEmpty) collectAll(doc.root, entries, used);

        StringBuilder body = new StringBuilder();
        int clicks = 0, animations = 0;
        for (Entry e : entries) {
            body.append("        Actor ").append(e.id).append(" = findActor(\"").append(escape(e.name)).append("\");\n");
            if (e.listener) {
                clicks++;
                body.append("        ").append(e.id).append(".setTouchable(Touchable.enabled);\n");
                body.append("        ").append(e.id).append(".addListener(new ")
                        .append(o.listenerClass).append("() {\n");
                body.append("            @Override\n");
                body.append("            public void clicked(InputEvent event, float x, float y) {\n");
                body.append("                super.clicked(event, x, y);\n");
                body.append("                // TODO: ").append(comment(e.name)).append(" 点击事件，在这里补充逻辑\n");
                body.append("            }\n");
                body.append("        });\n");
            }
            if (e.animation) {
                String expr = o.animations.get(e.name);
                if (expr != null && !expr.trim().isEmpty()) {
                    animations++;
                    body.append("        ").append(e.id).append(".addAction(").append(expr).append(");\n");
                } else {
                    body.append("        // TODO: ").append(comment(e.name))
                            .append(" 动画调用（尚未配置动画，可先在动画面板设置后重新生成）\n");
                }
            }
            body.append("\n");
        }
        if (entries.isEmpty()) body.append("        // 当前布局没有标记任何节点：在属性面板选中节点，点「加动画调用 / 加点击监听」后再生成\n");
        while (body.length() >= 2 && body.charAt(body.length() - 1) == '\n'
                && body.charAt(body.length() - 2) == '\n') body.setLength(body.length() - 1);

        String head = "// Layout Studio 生成 · " + entries.size() + " 个标记节点"
                + (clicks > 0 ? "，" + clicks + " 个点击监听" : "")
                + (animations > 0 ? "，" + animations + " 个动画调用" : "") + "\n";
        String snippet = head
                + "// 需要的 import：Actor"
                + (clicks > 0 ? "、InputEvent、Touchable、" + o.listenerClass : "")
                + (animations > 0 ? "、Actions、Interpolation" : "") + "\n"
                + "// 粘贴到 initView() 中\n"
                + body;

        StringBuilder full = new StringBuilder();
        String pkg = o.packageName == null ? "" : o.packageName.trim();
        if (!pkg.isEmpty()) full.append("package ").append(pkg).append(";\n\n");
        appendImport(full, "com.badlogic.gdx.scenes.scene2d.Actor");
        if (clicks > 0) {
            appendImport(full, "com.badlogic.gdx.scenes.scene2d.InputEvent");
            appendImport(full, "com.badlogic.gdx.scenes.scene2d.Touchable");
        }
        if (animations > 0) {
            appendImport(full, "com.badlogic.gdx.scenes.scene2d.actions.Actions");
            appendImport(full, "com.badlogic.gdx.math.Interpolation");
        }
        appendImport(full, "com.kw.gdx.resource.annotation.ScreenResource");
        String baseImport = o.baseImport == null ? "" : o.baseImport.trim();
        if (!baseImport.isEmpty() && !baseImport.equals(pkg + "." + simple(o.baseClass)))
            appendImport(full, baseImport);
        if (clicks > 0 && !o.listenerImport.isEmpty()) appendImport(full, o.listenerImport);
        if (full.length() > 0 && full.charAt(full.length() - 1) == '\n') full.append('\n');

        String path = o.cocosPath == null ? "" : o.cocosPath.trim();
        String annotation = "@ScreenResource(mainCocosPath = \"" + escape(path) + "\"";
        String sub = o.subCocosPath == null ? "" : o.subCocosPath.trim();
        if (!sub.isEmpty()) annotation += ", subCocosPath = \"" + escape(sub) + "\"";
        annotation += ")";

        String title = path.isEmpty() ? "布局" : path;
        full.append("/** Layout Studio 生成 · ").append(comment(title)).append(" · ")
                .append(entries.size()).append(" 个标记节点")
                .append(clicks > 0 ? "，" + clicks + " 个点击监听" : "")
                .append(animations > 0 ? "，" + animations + " 个动画调用" : "")
                .append("；业务逻辑请在 TODO 处补充 */\n");
        full.append(annotation).append('\n');
        full.append("public class ").append(identifier(o.className)).append(" extends ")
                .append(simple(o.baseClass)).append(" {\n");
        full.append("    @Override\n");
        full.append("    protected void initView() {\n");
        full.append("        super.initView();\n\n");
        full.append(body);
        full.append("    }\n}\n");

        return new Result(full.toString(), snippet.toString(), entries.size(), clicks, animations);
    }

    private static void appendImport(StringBuilder out, String value) {
        String v = value == null ? "" : value.trim();
        if (!v.isEmpty()) out.append("import ").append(v).append(";\n");
    }

    /** 去掉包名的简单类名，兼容传入全限定名的基类。 */
    private static String simple(String qualified) {
        if (qualified == null) return "DmnBaseDialog";
        int dot = qualified.lastIndexOf('.');
        return dot < 0 ? qualified : qualified.substring(dot + 1);
    }

    private static final class Entry {
        public final String name, id;
        public final boolean listener, animation;

        public Entry(String name, String id, boolean listener, boolean animation) {
            this.name = name;
            this.id = id;
            this.listener = listener;
            this.animation = animation;
        }
    }

    /** 前序遍历整个布局（跳过根节点），只收集带代码生成标记且带名字的节点。 */
    private static void collect(Node node, List<Entry> out, Set<String> used) {
        for (Node child : node.children) {
            String name = child.name == null ? "" : child.name.trim();
            if (!name.isEmpty() && CodeGenMarks.marked(child)) {
                String id = unique(identifier(name), used);
                out.add(new Entry(name, id, CodeGenMarks.listener(child), CodeGenMarks.animation(child)));
            }
            collect(child, out, used);
        }
    }

    /** 兼容模式：收集所有带名字的节点（旧行为，无标记时使用）。 */
    private static void collectAll(Node node, List<Entry> out, Set<String> used) {
        for (Node child : node.children) {
            String name = child.name == null ? "" : child.name.trim();
            if (!name.isEmpty()) {
                String id = unique(identifier(name), used);
                out.add(new Entry(name, id, false, false));
            }
            collectAll(child, out, used);
        }
    }

    private static String unique(String base, Set<String> used) {
        String id = base;
        int n = 2;
        while (!used.add(id)) id = base + (n++);
        return id;
    }

    private static String baseName(String fileName) {
        String name = fileName;
        for (String suffix : new String[]{".layout.json", ".json", ".csd"}) {
            if (name.toLowerCase(Locale.ROOT).endsWith(suffix)) {
                name = name.substring(0, name.length() - suffix.length());
                break;
            }
        }
        return name.isEmpty() ? "Layout" : name;
    }

    /** 文件名 → Dialog 类名：按非字母数字切分转驼峰，数字开头补 Layout，缺 Dialog 后缀则补上。 */
    public static String dialogName(String raw) {
        String base = baseName(raw == null ? "" : raw);
        StringBuilder out = new StringBuilder();
        for (String part : base.split("[^A-Za-z0-9]+")) {
            if (part.isEmpty()) continue;
            out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        String name = out.toString();
        if (name.isEmpty()) name = "Layout";
        if (Character.isDigit(name.charAt(0))) name = "Layout" + name;
        if (!name.endsWith("Dialog")) name += "Dialog";
        return name;
    }

    static boolean validIdentifier(String value) {
        if (value == null || value.isEmpty() || KEYWORDS.contains(value)
                || !Character.isJavaIdentifierStart(value.charAt(0))) return false;
        for (int i = 1; i < value.length(); i++)
            if (!Character.isJavaIdentifierPart(value.charAt(i)) || Character.isIdentifierIgnorable(value.charAt(i))) return false;
        return true;
    }

    /** 名字 → Java 标识符：保留字母/数字/下划线，中文可保留，非法字符折叠为下划线，关键字加前缀。 */
    public static String identifier(String name) {
        StringBuilder b = new StringBuilder();
        if (name != null) for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '_') b.append(c);
            else if (b.length() > 0 && b.charAt(b.length() - 1) != '_') b.append('_');
        }
        while (b.length() > 0 && b.charAt(b.length() - 1) == '_') b.setLength(b.length() - 1);
        String out = b.toString();
        if (out.isEmpty()) return "node";
        if (KEYWORDS.contains(out)) return "_" + out;
        if (!Character.isJavaIdentifierStart(out.charAt(0))) return "_" + out;
        return out;
    }

    /** Java 字符串字面量转义。 */
    public static String escape(String text) {
        if (text == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '\\': b.append("\\\\"); break;
                case '"': b.append("\\\""); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default: b.append(c);
            }
        }
        return b.toString();
    }

    /** 注释里去掉换行并截断，避免节点名里的特殊字符破坏生成的源码结构。 */
    private static String comment(String text) {
        String s = escape(text == null ? "" : text).replace("\\n", " ").replace("\\r", " ").replace("\\t", " ");
        s = s.replace("*/", "* /");
        return s.length() > 48 ? s.substring(0, 48) + "…" : s;
    }
}
