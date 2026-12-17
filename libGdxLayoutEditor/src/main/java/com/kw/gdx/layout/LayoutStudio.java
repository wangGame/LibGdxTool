package com.kw.gdx.layout;

import com.badlogic.gdx.backends.lwjgl.LwjglApplicationConfiguration;
import com.badlogic.gdx.backends.lwjgl.LwjglCanvas;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.kw.gdx.layout.LayoutDocument.Node;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.tree.*;
import java.awt.*;
import java.awt.event.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;

import static com.kw.gdx.layout.Style.*;

public final class LayoutStudio extends JFrame {
    private final JLabel project = label("选择项目或 assets 目录", BODY,DIM);
    private final JLabel title = label("未命名",BOLD,TEXT);
    private final JLabel zoom = label("100%",BODY,MINT);
    private final JLabel status = label("滚轮缩放   ·   按住右键或中键平移",SMALL,DIM);
    private final JLabel count = label("",SMALL,DIM);
    private final JButton check=button("检查",this::audit);
    private final JButton problems = button("资源提示", this::warnings);
    private final JTextField filter = field();
    private final JList<Path> layouts = new JList<>();
    private final JTree tree = new JTree();
    private final Map<Node,TreePath> paths = new IdentityHashMap<>();
    private final Board board = new Board(this::select,this::error,zoom::setText);
    private final LwjglCanvas gl;
    private final Library library;
    private AssetIndex index;
    private boolean loading;
    private LayoutFile file;
    private final PropertiesPanel properties=new PropertiesPanel(board,this::warning);
    private final JButton undo=button("撤销",() -> step(false)),redo=button("重做",() -> step(true));
    private final JButton save=button("保存",() -> save(false));

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            UIManager.put("Tree.paintLines",false);
            UIManager.put("Tree.background",PANEL);
            UIManager.put("Tree.selectionBackground",ACTIVE);
            UIManager.put("Tree.selectionForeground",MINT);
            UIManager.put("Tree.textForeground",TEXT);
            UIManager.put("Tree.hash",LINE);
            LayoutStudio studio = new LayoutStudio();
            studio.setVisible(true);
            Path path = Paths.get(args.length == 0 ? "." : args[0]).toAbsolutePath().normalize();
            if (Files.isRegularFile(path)) studio.project(assetRoot(path),path);
            else if (args.length > 0 || Files.isDirectory(path.resolve("assets"))) studio.project(path,null);
            else studio.open(null);
        });
    }

    static Path assetRoot(Path file) {
        for (Path p=file.getParent(); p!=null && p.getFileName()!=null; p=p.getParent())
            if (p.getFileName().toString().equalsIgnoreCase("assets")) return p;
        return file.getParent();
    }

    private LayoutStudio() {
        super("Scene2D Layout Studio");
        LwjglApplicationConfiguration.disableAudio = true;
        LwjglApplicationConfiguration config = new LwjglApplicationConfiguration();
        config.foregroundFPS = 30;
        config.backgroundFPS = 10;
        config.forceExit = false;
        gl = new LwjglCanvas(board, config);
        Canvas canvas = gl.getCanvas();
        canvas.setMinimumSize(new Dimension(100,100));
        board.attach(canvas);
        board.toggle=node -> {
            TreePath path=paths.get(node);
            if(board.selected==board.scene.doc.root) tree.setSelectionPath(path);
            else if(tree.isPathSelected(path)) {
                if(tree.getSelectionCount()>1) tree.removeSelectionPath(path);
            } else tree.addSelectionPath(path);
            tree.scrollPathToVisible(path);
        };
        properties.confirmRename=this::confirmRename;
        board.live=properties::refresh;
        board.validate=properties::apply;
        board.committed=() -> {
            properties.refresh();
            DefaultMutableTreeNode current=(DefaultMutableTreeNode)tree.getLastSelectedPathComponent();
            if (current!=null) ((DefaultTreeModel)tree.getModel()).nodeChanged(current);
            updateHistory();
        };
        board.shortcut=key -> {
            if(key==com.badlogic.gdx.Input.Keys.G) arrange(-1);
            if (key==com.badlogic.gdx.Input.Keys.S) {
                boolean as=com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_LEFT)
                    || com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_RIGHT);
                EventQueue.invokeLater(() -> save(as));
            }
            if (key==com.badlogic.gdx.Input.Keys.Z) step(false);
            if (key==com.badlogic.gdx.Input.Keys.Y) step(true);
        };
        shortcut("control G",() -> arrange(-1));
        shortcut("control S",() -> save(false));
        shortcut("control shift S",() -> save(true));
        shortcut("control Z",() -> step(false));
        shortcut("control Y",() -> step(true));
        updateHistory();
        library = new Library(canvas,this::place,this::message);

        JPanel main = panel(BACK,1);
        setContentPane(main);
        JPanel bar = panel(PANEL,14);
        bar.setBorder(new EmptyBorder(10,12,10,12));
        JLabel brand = label("Layout Studio", BOLD,MINT);
        brand.setBorder(new EmptyBorder(0,4,0,10));
        bar.add(row(brand,button("打开项目", () -> choose(true)),button("打开 JSON", () -> choose(false)),
            button("空白画布", () -> open(null))), BorderLayout.WEST);
        bar.add(project);
        bar.add(row(button("+  Group", () -> place(null,null)),undo,redo,save,button("另存为",() -> save(true))), BorderLayout.EAST);
        main.add(bar,BorderLayout.NORTH);
        main.add(left(), BorderLayout.WEST);
        JPanel middle = panel(BACK,0);
        JPanel tools = panel(PANEL,4);
        tools.setBorder(new EmptyBorder(7,14,7,6));
        tools.add(title);
        tools.add(row(zoom,button("1 : 1", () -> board.zoom(1)),button("适应画布",board::fit)),BorderLayout.EAST);
        JPanel commands=panel(PANEL,0);
        commands.add(tools,BorderLayout.NORTH);
        JButton align=button("对齐…",() -> {});
        JPopupMenu menu=new JPopupMenu();
        menu.setLightWeightPopupEnabled(false);
        for(int i=0;i<Arrange.commands.length;i++) {
            int mode=i;
            JMenuItem item=new JMenuItem(Arrange.commands[i]);
            item.addActionListener(e -> arrange(mode));
            menu.add(item);
        }
        align.addActionListener(e -> menu.show(align,0,align.getHeight()));
        JCheckBox snap=new JCheckBox("吸附",true);
        snap.setForeground(MINT);
        snap.setOpaque(false);
        snap.setFont(BODY);
        snap.addActionListener(e -> board.snapping=snap.isSelected());
        snap.setToolTipText("移动时吸附父容器和同级节点的边缘或中心，Ctrl 临时关闭");
        JButton prefab=button("预制体",() -> {});
        JPopupMenu components=new JPopupMenu();
        components.setLightWeightPopupEnabled(false);
        components.add("保存选中节点…").addActionListener(e -> prefab(true));
        components.add("插入独立副本…").addActionListener(e -> prefab(false));
        prefab.addActionListener(e -> components.show(prefab,0,prefab.getHeight()));
        JPanel actions=row(snap,align,button("分组",() -> arrange(-1)),button("九宫格",this::ninePatch),prefab,button("分辨率",this::resolution),check);
        actions.setBorder(new EmptyBorder(0,6,7,0));
        commands.add(actions);
        middle.add(commands,BorderLayout.NORTH);
        // LWJGL sizes the native surface to the entire parent, including on HiDPI screens.
        JPanel surface = panel(BACK,0);
        surface.add(canvas);
        middle.add(surface);
        main.add(middle);
        JPanel right = panel(PANEL,0);
        right.setPreferredSize(new Dimension(308,0));
        properties.setPreferredSize(new Dimension(308,315));
        properties.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,1,0,LINE),
            new EmptyBorder(12,14,12,14)));
        right.add(properties,BorderLayout.NORTH);
        right.add(library);
        main.add(right,BorderLayout.EAST);
        JPanel bottom = panel(PANEL,8);
        bottom.setBorder(new EmptyBorder(5,14,5,10));
        bottom.add(status);
        problems.setVisible(false);
        bottom.add(row(problems,label("Shift 多选 / 缩放    Alt 移锚点    Ctrl+G 分组    右键平移", SMALL,DIM)),BorderLayout.EAST);
        main.add(bottom,BorderLayout.SOUTH);
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setMinimumSize(new Dimension(1150,710));
        setSize(Math.min(1440,screen.width), Math.min(940,screen.height));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                if (!discard()) return;
                library.dispose();
                gl.stop();
                // LwjglCanvas.stop posts native teardown on the event queue.
                EventQueue.invokeLater(LayoutStudio.this::dispose);
            }
        });
    }

    private JPanel left() {
        JPanel left = panel(PANEL,10);
        left.setPreferredSize(new Dimension(255,0));
        JPanel files = panel(PANEL,8);
        files.setPreferredSize(new Dimension(250,238));
        files.setBorder(new EmptyBorder(12,12,0,10));
        JPanel header = panel(PANEL,8);
        header.add(label("布局文件",BOLD,TEXT), BorderLayout.NORTH);
        header.add(label("搜索",SMALL,DIM),BorderLayout.WEST);
        header.add(filter);
        files.add(header,BorderLayout.NORTH);
        filter.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { refreshFiles(); }
            public void removeUpdate(DocumentEvent e) { refreshFiles(); }
            public void changedUpdate(DocumentEvent e) { refreshFiles(); }
        });
        Style.list(layouts);
        layouts.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        layouts.setCellRenderer((l,path,i,s,f) -> {
            String name = path.toString().replace('\\','/').replaceFirst("^cocos/","");
            JLabel item = label("  " + name, BODY, s ? MINT : TEXT);
            item.setOpaque(true);
            item.setBackground(s ? ACTIVE : PANEL);
            return item;
        });
        layouts.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && layouts.getSelectedValue() != null && !loading)
                open(index.root.resolve(layouts.getSelectedValue()));
        });
        files.add(scroll(layouts));
        left.add(files,BorderLayout.NORTH);
        JPanel hierarchy = panel(PANEL,8);
        JPanel head = panel(PANEL,6);
        head.setBorder(new EmptyBorder(6,12,2,12));
        head.add(label("场景树",BOLD,TEXT));
        head.add(count,BorderLayout.EAST);
        hierarchy.add(head,BorderLayout.NORTH);
        tree.setModel(null);
        tree.setFont(BODY);
        tree.setBackground(PANEL);
        tree.setRowHeight(28);
        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.DISCONTIGUOUS_TREE_SELECTION);
        tree.setCellRenderer((t,item,s,expanded,leaf,row,focus) -> {
            Node node = (Node)((DefaultMutableTreeNode)item).getUserObject();
            String mark = "Group".equals(node.kind()) ? "G" : "BitmapFont".equals(node.kind()) ? "T" : "I";
            JLabel cell = label("  " + mark + "   " + node + "   ",BODY,s ? MINT :
                node.data.getBoolean("VisibleForFrame",true) ? TEXT : DIM);
            cell.setOpaque(true);
            cell.setBackground(s ? ACTIVE : PANEL);
            return cell;
        });
        tree.addTreeSelectionListener(e -> {
            TreePath[] selected=tree.getSelectionPaths();
            if(selected==null) { board.multi.clear(); return; }
            TreePath lead=e.getNewLeadSelectionPath();
            if(lead==null || !tree.isPathSelected(lead)) lead=selected[selected.length-1];
            Node next=(Node)((DefaultMutableTreeNode)lead.getLastPathComponent()).getUserObject();
            if(next!=board.selected && paths.containsKey(board.selected) && !properties.apply()) {
                tree.setSelectionPath(paths.get(board.selected));
                return;
            }
            board.multi.clear();
            for(TreePath path:selected) board.multi.add((Node)((DefaultMutableTreeNode)path.getLastPathComponent()).getUserObject());
            board.selected=next;
            count.setText(paths.size()+" 节点"+(selected.length>1?"  /  已选 "+selected.length:""));
            properties.refresh();
        });
        hierarchy.add(scroll(tree));
        left.add(hierarchy);
        return left;
    }

    private void refreshFiles() {
        if (index == null) return;
        String search = filter.getText().trim().toLowerCase(Locale.ROOT);
        layouts.setListData(index.layouts.stream().filter(p -> p.toString().toLowerCase(Locale.ROOT).contains(search)).toArray(Path[]::new));
    }

    private void choose(boolean directory) {
        if (loading) return;
        JFileChooser picker = new JFileChooser(index == null ? null : index.root.toFile());
        picker.setFileSelectionMode(directory ? JFileChooser.DIRECTORIES_ONLY : JFileChooser.FILES_ONLY);
        if (!directory) picker.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Cocos JSON","json"));
        if (picker.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path path = picker.getSelectedFile().toPath().toAbsolutePath().normalize();
        if (directory) project(path,null);
        else if (index != null && path.startsWith(index.root)) open(path);
        else project(assetRoot(path),path);
    }

    private void shortcut(String key,Runnable action) {
        getRootPane().registerKeyboardAction(e -> action.run(),KeyStroke.getKeyStroke(key),JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    private void updateHistory() {
        boolean dirty=board.history.dirty();
        undo.setEnabled(board.history.canUndo());
        redo.setEnabled(board.history.canRedo());
        undo.setForeground(undo.isEnabled()?TEXT:DIM);
        redo.setForeground(redo.isEnabled()?TEXT:DIM);
        save.setForeground(dirty ? GOLD : MINT);
        if (file==null) return;
        LayoutDocument doc=board.scene.doc;
        String name=file.path==null ? "空白画布" : file.path.getFileName().toString();
        title.setText((dirty?"*  ":"")+name+"    /    "+(int)doc.width+" × "+(int)doc.height);
        if(board.device!=null) title.setText("预览  ·  "+board.device);
        setTitle((dirty?"* ":"")+name+"  ·  Scene2D Layout Studio");
    }

    private void step(boolean forward) {
        if (loading || file==null) return;
        board.finish(false);
        if (!properties.apply()) return;
        if (forward ? !board.history.canRedo() : !board.history.canUndo()) return;
        Node node=board.history.step(forward);
        rebuild(node);
        updateHistory();
        message((forward?"已重做   ":"已撤销   ")+node);
    }

    private boolean save(boolean as) {
        if (loading || file==null) return false;
        board.finish(true);
        if (!properties.apply()) return false;
        Path target=file.path;
        if (target==null || as) {
            Path dir=target==null ? board.scene.base : target.getParent();
            JFileChooser chooser=new JFileChooser(dir.toFile());
            chooser.setSelectedFile(dir.resolve(target==null ? "Layout.json" : "Copy_"+target.getFileName()).toFile());
            if (chooser.showSaveDialog(this)!=JFileChooser.APPROVE_OPTION) return false;
            target=chooser.getSelectedFile().toPath().toAbsolutePath().normalize();
            if (!target.toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                target=target.resolveSibling(target.getFileName()+".json");
        }
        try {
            boolean exists=Files.exists(target);
            boolean same=target.equals(file.path);
            if ((same && file.externalChange()) || (!same && exists)) {
                String question=same?"文件在编辑器外已更改或被删除。仍要写入？":"目标已存在。确认覆盖？";
                if (JOptionPane.showConfirmDialog(this,question+"\n"+target,"确认保存",JOptionPane.YES_NO_OPTION,
                    JOptionPane.WARNING_MESSAGE)!=JOptionPane.YES_OPTION) return false;
            }
            file.save(target,exists);
            board.history.markSaved();
            if (index!=null && target.startsWith(index.root)) {
                Path relative=index.root.relativize(target);
                loading=true;
                try {
                    if (!index.layouts.contains(relative)) {
                        index.layouts.add(relative);
                        Collections.sort(index.layouts);
                        refreshFiles();
                    }
                    layouts.setSelectedValue(relative,true);
                } finally { loading=false; }
            }
            updateHistory();
            message("已保存    "+target);
            return true;
        } catch (Exception ex) {
            warning("保存失败   "+ex.getMessage());
            return false;
        }
    }

    private boolean discard() {
        board.finish(true);
        if (!properties.apply()) return false;
        if (!board.history.dirty()) return true;
        String[] options={"保存","放弃修改","取消"};
        int choice=JOptionPane.showOptionDialog(this,"当前布局有未保存的修改。","布局编辑",JOptionPane.DEFAULT_OPTION,
            JOptionPane.WARNING_MESSAGE,null,options,options[0]);
        return choice==1 || (choice==0 && save(false));
    }

    private void project(Path path, Path file) {
        if (loading || !discard()) return;
        board.blocked=loading=true;
        message("正在扫描 " + path);
        new SwingWorker<AssetIndex,Void>() {
            protected AssetIndex doInBackground() throws Exception { return new AssetIndex(path); }
            protected void done() {
                try {
                    AssetIndex next = get();
                    load(file,next);
                } catch (Exception ex) { error(ex.toString()); }
            }
        }.execute();
    }

    private void open(Path file) {
        if (loading) return;
        if (!discard()) {
            board.blocked=loading=true;
            if (this.file==null || this.file.path==null || index==null) layouts.clearSelection();
            else layouts.setSelectedValue(index.root.relativize(this.file.path),true);
            board.blocked=loading=false;
            return;
        }
        board.blocked=loading=true;
        load(file,index);
    }

    private void load(Path file, AssetIndex next) {
        try {
            LayoutDocument doc = file == null ? LayoutDocument.blank() : LayoutDocument.read(file);
            Path base = file == null ? (next == null ? Paths.get(".").toAbsolutePath() :
                Files.isDirectory(next.root.resolve("cocos")) ? next.root.resolve("cocos") : next.root) : doc.file.getParent();
            message("正在加载画布…");
            board.open(doc, base, () -> {
                if (next != index) {
                    index = next;
                    Path folder = index.root.endsWith("assets") && index.root.getParent() != null ? index.root.getParent() : index.root;
                    project.setText(folder.getFileName() + "    /    " + index.layouts.size() + " 个布局");
                    project.setToolTipText(index.root.toString());
                    library.open(index);
                    filter.setText("");
                    refreshFiles();
                }
                if (index != null && file != null) layouts.setSelectedValue(index.root.relativize(file),true);
                else layouts.clearSelection();
                this.file=new LayoutFile(doc,base);
                board.blocked=loading=false;
                updateHistory();
                rebuild(doc.root);
                problems.setVisible(!board.scene.warnings.isEmpty());
                problems.setText("资源提示  " + board.scene.warnings.size());
                message((file == null ? "选中布局，或双击右侧图片放入画布" : file.toString()));
            });
        } catch (Exception e) { error(e.toString()); }
    }

    private boolean confirmRename(String name) {
        if(index==null || index.sources.references(name).isEmpty()) return true;
        return JOptionPane.showConfirmDialog(this,new Object[]{"项目中有 findActor 调用使用「"+name+"」，改名不会修改 Java 代码。继续？",
            AuditReport.page(index.sources.references(name))},"检查名称引用",JOptionPane.YES_NO_OPTION,
            JOptionPane.WARNING_MESSAGE)==JOptionPane.YES_OPTION;
    }

    private boolean ready() {
        if(loading || file==null) return false;
        board.finish(true);
        return properties.apply();
    }

    private void audit() {
        if(!ready()) return;
        AssetIndex project=index;
        PreviewScene scene=board.scene;
        String json=scene.doc.json.toJson(com.badlogic.gdx.utils.JsonWriter.OutputType.json);
        String selected=board.selected==null?"":board.selected.name;
        Map<String,String> renamed=new LinkedHashMap<>();
        Prefab.walk(scene.doc.root,n -> {
            if(!n.name.equals(n.originalName)) renamed.put(n.originalName,n.name);
        });
        List<Path> layouts=new ArrayList<>();
        if(index!=null) for(Path relative:index.layouts) {
            Path path=index.root.resolve(relative);
            if(!path.equals(file.path)) layouts.add(path);
        }
        message("正在检查当前布局并扫描 Java 引用…");
        check.setEnabled(false);
        new SwingWorker<AuditReport,Void>() {
            protected AuditReport doInBackground() throws Exception {
                return new AuditReport(project==null?null:project.projectRoot(),scene.base,json,selected,renamed,layouts);
            }
            protected void done() {
                check.setEnabled(true);
                if(board.scene!=scene || loading) return;
                try {
                    AuditReport report=get();
                    if(project!=null) project.sources=report.sources;
                    message("检查完成    "+report.audit.issues.size()+" 个资源问题");
                    JOptionPane.showMessageDialog(LayoutStudio.this,report.tabs(),"布局检查  ·  点击检查时的快照",JOptionPane.PLAIN_MESSAGE);
                } catch(Exception ex) { warning("检查失败    "+ex.getMessage()); }
            }
        }.execute();
    }

    private void prefab(boolean saveComponent) {
        if(!ready()) return;
        Node selected=board.selected;
        if(selected==null || board.multi.size()>1) { warning("请选择单个节点，多选内容可先分组"); return; }
        if(saveComponent && selected.parent==null) { warning("请选中画布下的组或单个节点"); return; }
        Path root=index==null?(file.path==null?board.scene.base:file.path.getParent()):index.projectRoot();
        Path folder=root.resolve("layout-prefabs");
        JFileChooser chooser=new JFileChooser((Files.isDirectory(folder)?folder:root).toFile());
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("布局预制体 (*.prefab)","prefab"));
        if(saveComponent) {
            try { Files.createDirectories(folder); }
            catch(java.io.IOException ex) { warning(ex.getMessage()); return; }
            chooser.setCurrentDirectory(folder.toFile());
            chooser.setSelectedFile(folder.resolve(selected.name.replaceAll("[^\\p{L}\\p{N}_-]","_")+".prefab").toFile());
            if(chooser.showSaveDialog(this)!=JFileChooser.APPROVE_OPTION) return;
            Path path=chooser.getSelectedFile().toPath().toAbsolutePath().normalize();
            if(!path.toString().endsWith(".prefab")) path=path.resolveSibling(path.getFileName()+".prefab");
            boolean replace=Files.exists(path);
            if(replace && JOptionPane.showConfirmDialog(this,"覆盖 "+path+"？","保存预制体",JOptionPane.YES_NO_OPTION)!=0) return;
            try {
                Prefab.save(selected,board.scene.base,path,replace);
                message("已保存预制体    "+path);
            } catch(Exception ex) { warning("保存预制体失败    "+ex.getMessage()); }
            return;
        }
        if(chooser.showOpenDialog(this)!=JFileChooser.APPROVE_OPTION) return;
        Path path=chooser.getSelectedFile().toPath();
        Node target=selected;
        while(target!=null && (!"Group".equals(target.kind()) ||
            !(board.scene.actors.get(target) instanceof com.badlogic.gdx.scenes.scene2d.Group))) target=target.parent;
        if(target==null) target=board.scene.doc.root;
        Node parent=target;
        PreviewScene scene=board.scene;
        board.enqueue(() -> {
            if(board.scene!=scene || board.blocked || !scene.actors.containsKey(parent)) return;
            try {
                Node copy=scene.instantiate(path,parent);
                board.history.insert(scene,copy);
                updateHistory();
                rebuild(copy);
                problems.setVisible(!scene.warnings.isEmpty());
                problems.setText("资源提示  "+scene.warnings.size());
                message("已插入独立副本    "+copy+"    →    "+parent);
            } catch(Exception ex) { warning("插入预制体失败    "+ex.getMessage()); }
        });
    }

    private void resolution() {
        if(!ready()) return;
        DeviceFrame d=board.device;
        JSpinner width=new JSpinner(new SpinnerNumberModel(d==null?1080:d.width,1,16384,1));
        JSpinner height=new JSpinner(new SpinnerNumberModel(d==null?1920:d.height,1,16384,1));
        JComboBox<String> sizes=new JComboBox<>(new String[]{"自定义","720 × 1280","1080 × 1920","1080 × 2400","1536 × 2048","1920 × 1080"});
        sizes.addActionListener(e -> {
            if(sizes.getSelectedIndex()==0) return;
            String[] pair=sizes.getSelectedItem().toString().split(" × ");
            width.setValue(Integer.valueOf(pair[0]));
            height.setValue(Integer.valueOf(pair[1]));
        });
        JComboBox<String> mode=new JComboBox<>(new String[]{"Extend   扩展视野","Fit   完整留边","Fill   铺满裁切"});
        if(d!=null) mode.setSelectedIndex(d.mode.ordinal());
        Object[] options={"预览","返回编辑","取消"};
        int result=JOptionPane.showOptionDialog(this,new Object[]{sizes,row(width,new JLabel("×"),height),mode,
            "预览按设计中心对齐，保留原始布局尺寸。"},"分辨率预览",JOptionPane.DEFAULT_OPTION,JOptionPane.PLAIN_MESSAGE,null,options,options[0]);
        if(result!=0 && result!=1) return;
        try { width.commitEdit(); height.commitEdit(); }
        catch(java.text.ParseException ex) { if(result==0) { warning("请输入 1 至 16384 之间的整数"); return; } }
        board.device=result==1?null:new DeviceFrame((Integer)width.getValue(),(Integer)height.getValue(),DeviceFrame.Mode.values()[mode.getSelectedIndex()]);
        board.fit();
        updateHistory();
        message(board.device==null?"已返回编辑模式":"分辨率预览    "+board.device+"    ·    画布拖动已关闭，再点分辨率可返回编辑");
    }

    private void arrange(int mode) {
        if(loading || file==null || !properties.apply()) return;
        board.finish(true);
        try {
            Arrange arrange=new Arrange(board.scene,board.multi);
            if(mode<0) {
                Node group=arrange.group(board.history);
                rebuild(group);
                message("已分组    "+group+"    ·    原节点保留名称，父节点已变化");
            } else {
                arrange.align(board.history,mode);
                properties.refresh();
                message(Arrange.commands[mode]+"    ·    "+arrange.nodes.size()+" 个节点");
            }
            updateHistory();
        } catch(IllegalArgumentException ex) { warning(ex.getMessage()); }
    }

    private void ninePatch() {
        if(loading || file==null || !properties.apply()) return;
        board.finish(true);
        try {
            Artwork.editPatch(this,board.scene,board.history,board.selected);
            board.committed.run();
        } catch(RuntimeException ex) { warning("九宫格    "+ex.getMessage()); }
    }

    private void place(AssetIndex.Art art, Point drop) {
        if (loading || file==null || !properties.apply()) return;
        board.finish(true);
        if(art!=null && art.font() && drop==null &&
            board.scene.actors.get(board.selected) instanceof com.badlogic.gdx.scenes.scene2d.ui.Label) {
            PreviewScene current=board.scene;
            Node label=board.selected;
            board.enqueue(() -> {
                if(board.scene!=current || board.blocked) return;
                Artwork.replaceFont(current,board.history,label,art.file);
                board.committed.run();
                message("已切换字体    "+art.title());
            });
            return;
        }
        if(board.device!=null) { warning("请在分辨率中返回编辑再添加节点"); return; }
        board.insert(art,drop,node -> {
            updateHistory();
            rebuild(node);
            message("已添加 " + node + " 到 " + node.parent);
        });
    }

    private void rebuild(Node selected) {
        Set<Node> expanded = new HashSet<>();
        for (Map.Entry<Node,TreePath> entry : paths.entrySet()) if (tree.isExpanded(entry.getValue())) expanded.add(entry.getKey());
        paths.clear();
        tree.setModel(new DefaultTreeModel(branch(board.scene.doc.root,null)));
        tree.expandRow(0);
        for (Node node : expanded) if (paths.containsKey(node)) tree.expandPath(paths.get(node));
        count.setText(paths.size() + " 节点");
        select(selected);
    }

    private DefaultMutableTreeNode branch(Node node, TreePath parent) {
        DefaultMutableTreeNode branch = new DefaultMutableTreeNode(node);
        TreePath path = parent == null ? new TreePath(branch) : parent.pathByAddingChild(branch);
        paths.put(node,path);
        for (Node child : node.children) branch.add(branch(child,path));
        return branch;
    }

    private void select(Node node) {
        board.selected = node;
        TreePath path = paths.get(node);
        if (tree.getSelectionCount()!=1 || !path.equals(tree.getSelectionPath())) {
            tree.setSelectionPath(path);
            tree.scrollPathToVisible(path);
            return;
        }
        properties.refresh();
    }

    private void warning(String text) {
        message(text);
        status.setForeground(GOLD);
    }

    private void message(String text) {
        status.setText(text);
        status.setForeground(DIM);
        status.setToolTipText(" " + text);
    }

    private void error(String text) {
        board.blocked=loading=false;
        if (board.scene!=null) properties.refresh();
        layouts.clearSelection();
        message("加载失败    " + text);
        status.setForeground(GOLD);
    }

    private void warnings() {
        JTextArea log = new JTextArea(String.join("\n",board.scene.warnings),12,60);
        log.setEditable(false);
        log.setFont(BODY);
        JOptionPane.showMessageDialog(this,new JScrollPane(log),"资源提示",JOptionPane.WARNING_MESSAGE);
    }
}
