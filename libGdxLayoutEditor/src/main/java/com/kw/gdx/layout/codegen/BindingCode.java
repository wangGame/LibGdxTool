package com.kw.gdx.layout.codegen;

import com.kw.gdx.layout.core.CodeGenMarks;
import com.kw.gdx.layout.core.CodeGenMarks.Action;
import com.kw.gdx.layout.core.CodeGenMarks.Event;
import com.kw.gdx.layout.core.CodeGenMarks.Settings;
import com.kw.gdx.layout.core.CodeGenMarks.Trigger;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Prefab;
import java.util.*;

import static com.kw.gdx.layout.codegen.LayoutCodeGen.escape;
import static com.kw.gdx.layout.codegen.LayoutCodeGen.identifier;

/** 可重复生成的绑定类只管理自己的监听器，业务回调由调用方覆写。 */
public final class BindingCode {
    public final List<String> errors = new ArrayList<>();
    public final List<String> summary = new ArrayList<>();
    public String className, source, example, dialog;
    public int nodes, events, clicks, animations;
    private final String dialogName;
    private final Map<String, Integer> counts = new HashMap<>();
    private final Map<String, Settings> bindings = new LinkedHashMap<>();
    private final Map<String, String> fields = new LinkedHashMap<>();
    private final Set<String> methods = new LinkedHashSet<>();
    private final LayoutCodeGen.Options options;

    private BindingCode(LayoutCodeGen.Options options) {
        this.options = options;
        dialogName = validIdentifier(options.className) ? options.className : identifier(options.className);
        className = dialogName.replaceFirst("Dialog$", "") + "Bindings";
    }

    public static boolean hasConfiguration(LayoutDocument doc) {
        return configured(doc.root);
    }

    private static boolean configured(Node node) {
        com.badlogic.gdx.utils.JsonValue marks = node.data.get(CodeGenMarks.KEY);
        if (marks != null && (marks.has(CodeGenMarks.EVENTS) || marks.getBoolean(CodeGenMarks.FIELD, false))) return true;
        for (Node child : node.children) if (configured(child)) return true;
        return false;
    }

    public static String defaultMethod(String name, Trigger trigger) {
        String id = identifier(name);
        return "on" + Character.toUpperCase(id.charAt(0)) + id.substring(1) + trigger.suffix;
    }

    public static boolean validIdentifier(String value) {
        return LayoutCodeGen.validIdentifier(value);
    }

    public static BindingCode generate(LayoutDocument doc, LayoutCodeGen.Options options) {
        BindingCode result = inspect(doc, options);
        if (result.errors.isEmpty()) result.render();
        return result;
    }

    /** 交互预览复用相同的重名、目标和动画检查，不生成或执行 Java。 */
    public static BindingCode inspect(LayoutDocument doc, LayoutCodeGen.Options options) {
        BindingCode result = new BindingCode(options);
        result.collect(doc);
        return result;
    }

    public void requireValid() {
        if (!errors.isEmpty()) throw new IllegalArgumentException(String.join("\n", errors));
    }

    private void collect(LayoutDocument doc) {
        Prefab.walk(doc.root, n -> {
            if (n.parent != null) counts.merge(n.name, 1, Integer::sum);
        });
        Prefab.walk(doc.root, n -> {
            if (n.parent == null || !CodeGenMarks.marked(n)) return;
            if (n.name == null || n.name.trim().isEmpty()) {
                errors.add(n.parent + " 下有未命名的 " + n.kind() + "，请先命名");
                return;
            }
            if (bindings.containsKey(n.name)) return;
            try {
                Settings config = CodeGenMarks.read(n);
                bindings.put(n.name, config);
                reference(n.name, n.name);
                if (config.animation) checkAnimation(n.name, n.name);
                for (Map.Entry<Trigger, Event> entry : config.events.entrySet()) {
                    Trigger trigger = entry.getKey();
                    Event event = entry.getValue();
                    events++;
                    if (trigger == Trigger.CLICK) clicks++;
                    String value = event.value;
                    if (event.action == Action.CALLBACK) {
                        value = method(n.name, trigger, event);
                        if (!validIdentifier(value)) errors.add(n.name + " 的回调方法名无效    " + value);
                        methods.add(value);
                    } else {
                        reference(n.name, value);
                        if (event.action == Action.PLAY) checkAnimation(n.name, value);
                    }
                    summary.add(n.name + "    ·    " + trigger.label + " → " + event.action.label + "    " + value);
                }
                if (config.animation) summary.add(n.name + "    ·    初始化时播放动画");
                if (config.field && !config.animation && config.events.isEmpty()) summary.add(n.name + "    ·    仅引用");
            } catch (IllegalArgumentException ex) {
                errors.add(n.name + " 的事件配置无法识别    " + ex.getMessage());
            }
        });
        nodes = fields.size();
        Set<String> used = new HashSet<>(Arrays.asList("root", "Actions", "Interpolation", "Touchable", className));
        for (Map.Entry<String, String> entry : fields.entrySet()) {
            String stem = identifier(entry.getKey()), id = stem;
            for (int i = 2; !used.add(id); i++) id = stem + i;
            entry.setValue(id);
        }
    }

    private void reference(String from, String target) {
        int count = counts.getOrDefault(target, 0);
        if (count == 0) errors.add(from + " 引用的目标不存在    " + target);
        else if (count > 1) errors.add("存在 " + count + " 个同名节点    " + target + "，请先改名");
        fields.putIfAbsent(target, "");
    }

    private void checkAnimation(String from, String target) {
        String expression = options.animations.get(target);
        if (expression == null || expression.trim().isEmpty()) errors.add(from + " 需要先为 " + target + " 配置动画");
        else animations++;
    }

    private static String method(String name, Trigger trigger, Event event) {
        return event.value.isEmpty() ? defaultMethod(name, trigger) : event.value;
    }

    private String command(String name, Trigger trigger, Event event) {
        String owner = className + ".this.";
        if (event.action == Action.CALLBACK)
            return owner + method(name, trigger, event) + "(event.getListenerActor(), event, x, y);";
        String target = owner + fields.get(event.value);
        if (event.action == Action.PLAY) return target + ".addAction(" + options.animations.get(event.value) + ");";
        String visible = event.action == Action.TOGGLE ? "!" + target + ".isVisible()" : String.valueOf(event.action == Action.SHOW);
        return target + ".setVisible(" + visible + ");";
    }

    private String listener(String name, Settings config, String handle) {
        StringBuilder out = new StringBuilder();
        out.append("        ").append(handle).append(" = new ").append(options.listenerClass).append("() {\n");
        for (Map.Entry<Trigger, Event> entry : config.events.entrySet()) {
            Trigger trigger = entry.getKey();
            String call = command(name, trigger, entry.getValue());
            String guard = className + ".this." + handle + " == this";
            switch (trigger) {
                case CLICK:
                    out.append("            @Override public void clicked(InputEvent event, float x, float y) {\n")
                       .append("                if (!(").append(guard).append(") || event.isTouchFocusCancel()) return;\n")
                       .append("                super.clicked(event, x, y);\n")
                       .append("                ").append(call).append("\n");
                    break;
                case DOWN:
                    out.append("            @Override public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {\n")
                       .append("                if (!(").append(guard).append(") || !super.touchDown(event, x, y, pointer, button)) return false;\n")
                       .append("                ").append(call).append("\n                return true;\n");
                    break;
                case UP:
                    out.append("            @Override public void touchUp(InputEvent event, float x, float y, int pointer, int button) {\n")
                       .append("                super.touchUp(event, x, y, pointer, button);\n")
                       .append("                if (!(").append(guard).append(") || event.isTouchFocusCancel()) return;\n")
                       .append("                ").append(call).append("\n");
                    break;
            }
            out.append("            }\n");
        }
        return out.append("        };\n").toString();
    }

    private void render() {
        String pkg = options.packageName == null || options.packageName.trim().isEmpty() ? ""
                : "package " + options.packageName.trim() + ";\n\n";
        StringBuilder code = new StringBuilder(pkg);
        code.append("import com.badlogic.gdx.scenes.scene2d.Actor;\nimport com.badlogic.gdx.scenes.scene2d.Group;\n");
        if (events > 0) code.append("import com.badlogic.gdx.scenes.scene2d.InputEvent;\n")
                .append("import com.badlogic.gdx.scenes.scene2d.Touchable;\n")
                .append("import com.badlogic.gdx.scenes.scene2d.EventListener;\n");
        if (events > 0 && options.listenerImport != null && !options.listenerImport.isEmpty())
            code.append("import ").append(options.listenerImport).append(";\n");
        if (animations > 0) code.append("import com.badlogic.gdx.scenes.scene2d.actions.Actions;\nimport com.badlogic.gdx.math.Interpolation;\n");
        code.append("\n/** Layout Studio 自动生成。请在业务类中覆写回调。 */\npublic class ").append(className).append(" {\n");
        StringBuilder find = new StringBuilder(), attach = new StringBuilder(), detach = new StringBuilder();
        int i = 0;
        for (Map.Entry<String, String> entry : fields.entrySet()) {
            String name = entry.getKey(), id = entry.getValue();
            code.append("    public Actor ").append(id).append(";\n");
            find.append("        Actor $node").append(i).append(" = root.findActor(\"").append(escape(name)).append("\");\n")
                .append("        if ($node").append(i).append(" == null) throw new IllegalArgumentException(\"缺少节点    ")
                .append(escape(name)).append("\");\n");
            attach.append("        this.").append(id).append(" = $node").append(i++).append(";\n");
        }
        i = 0;
        for (Map.Entry<String, Settings> entry : bindings.entrySet()) {
            String name = entry.getKey(), id = "this." + fields.get(name);
            Settings config = entry.getValue();
            if (!config.events.isEmpty()) {
                String handle = "$listener" + i, touch = "$touch" + i++;
                code.append("    private EventListener ").append(handle).append(";\n    private Touchable ").append(touch).append(";\n");
                attach.append("        ").append(touch).append(" = ").append(id).append(".getTouchable();\n")
                      .append("        ").append(id).append(".setTouchable(Touchable.enabled);\n")
                      .append(listener(name, config, handle))
                      .append("        ").append(id).append(".addListener(").append(handle).append(");\n");
                detach.append("        if (").append(handle).append(" != null) {\n")
                      .append("            ").append(id).append(".removeListener(").append(handle).append(");\n")
                      .append("            if (").append(id).append(".getTouchable() == Touchable.enabled) ")
                      .append(id).append(".setTouchable(").append(touch).append(");\n")
                      .append("            ").append(handle).append(" = null;\n        }\n");
            }
            if (config.animation) attach.append("        ").append(id).append(".addAction(")
                    .append(options.animations.get(name)).append(");\n");
        }
        for (String id : fields.values()) detach.append("        this.").append(id).append(" = null;\n");
        code.append("\n    public final void bind(Group root) {\n")
            .append("        if (root == null) throw new IllegalArgumentException(\"root\");\n")
            .append(find).append("        unbind();\n").append(attach).append("    }\n")
            .append("\n    public final void unbind() {\n").append(detach).append("    }\n");
        StringBuilder implementation = new StringBuilder("    private final " + className + " ui = new " + className + "()");
        if (!methods.isEmpty()) implementation.append(" {\n");
        for (String method : methods) {
            String signature = "protected void " + method + "(Actor actor, InputEvent event, float x, float y)";
            code.append("\n    ").append(signature).append(" { }\n");
            implementation.append("        @Override ").append(signature).append(" {\n")
                    .append("            // TODO 在这里填写业务逻辑\n        }\n");
        }
        if (!methods.isEmpty()) implementation.append("    }");
        implementation.append(";\n");
        source = code.append("}\n").toString();
        String imports = methods.isEmpty() ? "" : "import com.badlogic.gdx.scenes.scene2d.Actor;\nimport com.badlogic.gdx.scenes.scene2d.InputEvent;\n";
        example = "// 将绑定类放在同一包，或导入 " + className + "\n" + imports
                + "\n// 放在业务类内\n" + implementation
                + "\n// 布局加载完成后调用，rootView 换成包含这些节点的 Group\n    ui.bind(rootView);\n"
                + "\n// 退出界面或移除布局时调用\n    ui.unbind();\n";
        dialog = pkg + imports + "import com.kw.gdx.resource.annotation.ScreenResource;\n"
                + "import " + options.baseImport + ";\n\n"
                + "@ScreenResource(mainCocosPath = \"" + escape(options.cocosPath) + "\""
                + (options.subCocosPath == null || options.subCocosPath.isEmpty() ? "" : ", subCocosPath = \"" + escape(options.subCocosPath) + "\"")
                + ")\npublic class " + dialogName + " extends " + options.baseClass + " {\n"
                + implementation + "\n    @Override protected void initView() {\n        super.initView();\n        ui.bind(this);\n    }\n}\n";
    }
}
