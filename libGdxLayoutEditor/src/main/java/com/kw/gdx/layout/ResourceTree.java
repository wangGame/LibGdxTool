package com.kw.gdx.layout;

import javax.swing.*;
import javax.swing.tree.*;
import java.awt.*;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import static com.kw.gdx.layout.Style.*;

/** Folder and atlas navigation stays visible while the list shows the current selection. */
final class ResourceTree {
    enum Category { ALL, IMAGES, PACKS, FONTS }
    private final Map<Path,DefaultMutableTreeNode> nodes=new HashMap<>();
    final JTree tree=new SceneTree(true);

    ResourceTree(Consumer<Object> select) {
        tree.setModel(null);
        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.setScrollsOnExpand(false);
        tree.setFont(SMALL);
        tree.setRowHeight(25);
        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        tree.setCellRenderer((t,value,selected,expanded,leaf,row,focus) -> {
            Object key=((DefaultMutableTreeNode)value).getUserObject();
            String name;
            Color color=TEXT;
            if(key instanceof Category) {
                switch((Category)key) {
                    case IMAGES: name="单图"; break;
                    case PACKS: name="合图"; break;
                    case FONTS: name="字体"; break;
                    default: name="全部资源";
                }
                color=BLUE;
            } else if(key instanceof Path) {
                Path p=(Path)key;
                name=p.getFileName().toString();
                if(pack(p)) color=GOLD;
            } else name="";
            JLabel cell=label(" "+name+"  ",SMALL,selected?MINT:color);
            cell.setToolTipText(key instanceof Path?key.toString():name);
            return cell;
        });
        ToolTipManager.sharedInstance().registerComponent(tree);
        tree.addTreeSelectionListener(e -> {
            DefaultMutableTreeNode node=(DefaultMutableTreeNode)tree.getLastSelectedPathComponent();
            if(node!=null) select.accept(node.getUserObject());
        });
    }

    void open(List<Path> files) {
        nodes.clear();
        DefaultMutableTreeNode root=new DefaultMutableTreeNode("资源");
        DefaultMutableTreeNode atlases=new DefaultMutableTreeNode(Category.PACKS);
        for(Category type:Category.values())
            root.add(type==Category.PACKS?atlases:new DefaultMutableTreeNode(type,false));
        Set<Path> dirs=new TreeSet<>();
        for(Path file:files)
            for(Path dir=file.getParent();dir!=null;dir=dir.getParent()) dirs.add(dir);
        for(Path dir:dirs) add(root,dir,true);
        for(Path file:files) if(pack(file)) {
            add(root,file,false);
            atlases.add(new DefaultMutableTreeNode(file,false));
        }
        tree.setModel(new DefaultTreeModel(root));
        tree.setSelectionRow(0);
    }

    private void add(DefaultMutableTreeNode root,Path path,boolean folder) {
        DefaultMutableTreeNode node=new DefaultMutableTreeNode(path,folder);
        nodes.put(path,node);
        nodes.getOrDefault(path.getParent(),root).add(node);
    }

    void reveal(Path path) {
        DefaultMutableTreeNode node=nodes.get(path);
        if(node==null) return;
        TreePath target=new TreePath(node.getPath());
        tree.setSelectionPath(target);
        tree.scrollPathToVisible(target);
    }

    static boolean pack(Path path) {
        String s=path.toString().toLowerCase(Locale.ROOT);
        return s.endsWith(".atlas") || s.endsWith(".plist");
    }

    static boolean includes(Object key,Path file) {
        if(key instanceof Path) return file.startsWith((Path)key);
        boolean font=file.toString().toLowerCase(Locale.ROOT).endsWith(".fnt");
        if(key==Category.FONTS) return font;
        if(key==Category.PACKS) return pack(file);
        if(key==Category.IMAGES) return !font && !pack(file);
        return true;
    }
}
