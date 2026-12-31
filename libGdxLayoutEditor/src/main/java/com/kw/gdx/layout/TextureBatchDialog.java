package com.kw.gdx.layout;

import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AssetIndex.Art;
import com.kw.gdx.layout.ui.Dialogs;
import com.kw.gdx.layout.ui.AuditReport;
import com.kw.gdx.layout.ui.Style;
import java.awt.Component;
import java.awt.Dimension;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** 目标资源和受影响的布局一起确认，预览阶段不创建任何新标签。 */
final class TextureBatchDialog {
    private final JList<String> targets = new JList<>();
    private final JList<TextureBatch> layouts;
    private final List<Art> matches = new ArrayList<>();
    private final JTextField query = Style.field();

    TextureBatchDialog(Path root, List<Art> choices, List<TextureBatch> rows) {
        layouts = new JList<>(rows.toArray(new TextureBatch[0]));
        Style.list(layouts);
        Style.list(targets);
        layouts.setSelectionInterval(0, rows.size() - 1);
        targets.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        List<String> paths = new ArrayList<>();
        for (Art choice : choices) paths.add(AssetIndex.textureTooltip(choice, root));
        Runnable filter = () -> {
            String key = query.getText().trim().replace('\\', '/').toLowerCase(Locale.ROOT);
            matches.clear();
            List<String> labels = new ArrayList<>();
            for (int i = 0; i < paths.size(); i++) {
                if (!paths.get(i).toLowerCase(Locale.ROOT).contains(key)) continue;
                labels.add(paths.get(i));
                matches.add(choices.get(i));
            }
            targets.setListData(labels.toArray(new String[0]));
            if (labels.size() == 1) targets.setSelectedIndex(0);
        };
        query.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { filter.run(); }
            public void removeUpdate(DocumentEvent e) { filter.run(); }
            public void changedUpdate(DocumentEvent e) { filter.run(); }
        });
        filter.run();
    }

    Art show(Component parent, String source, String summary, List<String> errors) {
        JScrollPane images = Style.scroll(targets), pages = Style.scroll(layouts);
        images.setPreferredSize(new Dimension(570, 145));
        pages.setPreferredSize(new Dimension(570, 123));
        JLabel count = Style.label("", Style.BOLD, Style.MINT);
        Runnable update = () -> {
            List<TextureBatch> selected = selected();
            int n = selected.stream().mapToInt(row -> row.nodes.size()).sum();
            count.setText("已选 " + selected.size() + " 个布局，共 " + n + " 处    ·    Ctrl / Shift 多选");
        };
        layouts.addListSelectionListener(e -> update.run());
        update.run();
        JLabel details = Style.label(summary, Style.SMALL, Style.DIM);
        JButton issues = Style.button("查看读取失败的文件", () ->
                Dialogs.showContent(parent, "未能检查的布局", source, AuditReport.page(errors), "关闭"));
        JPanel form = Dialogs.column(Dialogs.labeled("目标图片    ·    输入文件路径或子图名筛选", query),
                images, count, pages, errors.isEmpty() ? details : Style.row(details, issues),
                Style.label("仅修改所选标签，每个布局可单独撤销。检查后按 Ctrl + Alt + S 保存全部修改。", Style.SMALL, Style.GOLD));
        while (Dialogs.choose(parent, "批量替换图片", "原图    " + source, form,
                new String[]{"应用到标签", "取消"}, 0) == 0) {
            int at = targets.getSelectedIndex();
            if (at >= 0 && !layouts.isSelectionEmpty()) return matches.get(at);
            count.setText("请选择目标图片和至少一个布局");
        }
        return null;
    }

    List<TextureBatch> selected() { return layouts.getSelectedValuesList(); }

    static List<TextureBatch> confirmAtlas(Component parent, Path root, Path manifest, List<TextureBatch> rows,
                                           String summary, List<String> errors) {
        JList<TextureBatch> layouts = new JList<>(rows.toArray(new TextureBatch[0]));
        Style.list(layouts);
        JList<String> links = new JList<>();
        Style.list(links);
        JLabel count = Style.label("", Style.BOLD, Style.MINT);
        layouts.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) return;
            List<TextureBatch> selected = layouts.getSelectedValuesList();
            java.util.Set<String> paths = new java.util.TreeSet<>();
            for (TextureBatch row : selected) {
                row.regions().forEach((node, frame) -> {
                    String path = node.data.get("FileData").getString("Path", "");
                    paths.add(AssetIndex.relative(root, row.scene.base.resolve(AssetIndex.normalizePath(path)))
                            + "    →    " + AssetIndex.relative(root, frame.file) + "    /    " + frame.region + ".png");
                });
            }
            links.setListData(paths.toArray(new String[0]));
            count.setText("已选 " + selected.size() + " 个布局    ·    " + paths.size() + " 张单图    ·    "
                    + selected.stream().mapToInt(row -> row.nodes.size()).sum() + " 处引用");
        });
        layouts.setSelectionInterval(0, rows.size() - 1);
        JScrollPane pages = Style.scroll(layouts), images = Style.scroll(links);
        pages.setPreferredSize(new Dimension(615, 162));
        images.setPreferredSize(new Dimension(615, 142));
        JLabel details = Style.label(summary, Style.SMALL, Style.DIM);
        JButton issues = Style.button("查看失败文件", () -> Dialogs.showContent(parent, "未能检查的布局",
                manifest.getFileName().toString(), AuditReport.page(errors), "关闭"));
        JPanel form = Dialogs.column(Style.label("选择布局    ·    Ctrl / Shift 多选", Style.SMALL, Style.DIM),
                pages, count, images, errors.isEmpty() ? details : Style.row(details, issues),
                Style.label("保留原图。每个布局可单独撤销，确认后按 Ctrl + Alt + S 保存全部修改。", Style.SMALL, Style.GOLD));
        while (Dialogs.choose(parent, "将布局单图切换到此合图", "    " + manifest.getFileName() + "    ", form,
                new String[]{"切换所选布局", "取消"}, 0) == 0) {
            if (!layouts.isSelectionEmpty()) return layouts.getSelectedValuesList();
            count.setText("请选择至少一个布局");
        }
        return java.util.Collections.emptyList();
    }
}
