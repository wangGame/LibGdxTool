package com.kw.gdx.layout.ui;
import static com.kw.gdx.layout.ui.Style.BACK;
import static com.kw.gdx.layout.ui.Style.BODY;
import static com.kw.gdx.layout.ui.Style.TEXT;
import static com.kw.gdx.layout.ui.Style.scroll;

import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.edit.LayoutAudit;
import com.kw.gdx.layout.ui.Style;



import com.badlogic.gdx.utils.JsonReader;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import javax.swing.BorderFactory;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;

/**
 * 布局检查结果的展示面板：把 LayoutAudit 生成的问题按布局 / 资源分类放进 JTabbedPane，支持查看明细并跳转到对应布局或资源。
 */
public final class AuditReport {
    public final LayoutAudit.Sources sources;
    public final LayoutAudit audit;
    public final List<String> resources = new ArrayList<>();
    public final List<String> names = new ArrayList<>(), other = new ArrayList<>();

    public AuditReport(Path root, Path base, String json, String selected, Map<String, String> renamed, List<Path> layouts) throws IOException {
        sources = root == null ? new LayoutAudit.Sources() : LayoutAudit.Sources.read(root);
        audit = new LayoutAudit(base);
        audit.check(new LayoutDocument(null, new JsonReader().parse(json)));
        names.add(root == null ? "未打开项目，仅检查当前布局" : "扫描 " + sources.files + " 个 Java 文件，读取失败 " + sources.errors + " 项    " + root);
        names.add("只匹配 findActor(\"固定名称\")。同名调用可能属于其他布局。");
        names.add("\n当前选择    " + selected);
        List<String> hits = sources.references(selected);
        names.addAll(hits.isEmpty() ? Collections.singletonList("未找到直接引用") : hits);
        names.add("\n同名节点与改名风险");
        int start = names.size();
        audit.names.forEach((name, n) -> {
            if (n > 1) names.add(name + "    × " + n + "    请检查查找范围");
        });
        renamed.forEach((old, name) -> {
            if (!audit.names.containsKey(old) && !sources.references(old).isEmpty()) {
                names.add(old + " → " + name + "    原名称仍有引用");
                names.addAll(sources.references(old));
            }
        });
        if (start == names.size()) names.add("未发现");
        names.add("\n当前布局中其他有引用的名称");
        audit.names.keySet().forEach(name -> {
            if (!selected.equals(name) && !sources.references(name).isEmpty()) {
                names.add(name);
                names.addAll(sources.references(name));
            }
        });
        Set<String> known = new HashSet<>(audit.names.keySet());
        int failures = 0;
        for (Path path : layouts) {
            try {
                LayoutDocument doc = LayoutDocument.read(path);
                LayoutAudit next = new LayoutAudit(doc.resourceBase(root));
                next.check(doc);
                known.addAll(next.names.keySet());
                for (String issue : next.issues)
                    resources.add(root.relativize(path) + "    " + issue);
            } catch (Exception ex) {
                failures++;
                resources.add(path + "    检查失败    " + ex.getMessage());
            }
        }
        other.add("已读取 " + (layouts.size() - failures) + " 个其他布局，读取失败 " + failures + " 个。");
        other.add("以下名称在当前布局及已索引的其他 JSON 中均未找到。运行时创建的节点需人工确认。\n");
        for (String name : new TreeSet<>(sources.hits.keySet()))
            if (!known.contains(name)) {
                other.add(name);
                other.addAll(sources.references(name));
            }
        if (other.size() == 2) other.add("未发现");
    }

    public static JScrollPane page(Collection<String> lines) {
        JTextArea text = new JTextArea(String.join("\n", lines), 20, 62);
        text.setFont(BODY);
        text.setForeground(TEXT);
        text.setBackground(BACK);
        text.setCaretColor(Style.MINT);
        text.setSelectionColor(Style.ACTIVE);
        text.setSelectedTextColor(Style.MINT);
        text.setEditable(false);
        text.setCaretPosition(0);
        text.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        JScrollPane scroll = scroll(text);
        scroll.setBorder(BorderFactory.createLineBorder(Style.LINE, 1, true));
        return scroll;
    }

    public JTabbedPane tabs() {
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("当前资源  ·  " + audit.issues.size() + " 个问题", page(audit.issues.isEmpty() ?
                Collections.singletonList("已检查 " + audit.visited.size() + " 个资源路径，未发现缺失。") : audit.issues));
        tabs.addTab("名称与引用", page(names));
        tabs.addTab("项目中未找到的名称", page(other));
        tabs.addTab("其他布局资源  ·  " + resources.size(), page(resources.isEmpty() ?
                Collections.singletonList("其他已索引布局中未发现资源问题。") : resources));
        Style.tabs(tabs);
        tabs.setPreferredSize(new java.awt.Dimension(800, 470));
        return tabs;
    }
}
