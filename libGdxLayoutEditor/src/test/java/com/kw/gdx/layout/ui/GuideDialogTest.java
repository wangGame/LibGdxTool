package com.kw.gdx.layout.ui;
import com.kw.gdx.layout.ui.Dialogs;
import com.kw.gdx.layout.ui.GuideDialog;


import org.junit.Assume;
import org.junit.Test;

import java.awt.Component;
import java.awt.GraphicsEnvironment;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;

import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** 「参考线位置」弹窗：添加行 / 修改位置先暂存，点应用才整体回写；非法坐标阻止应用并提示。 */
public class GuideDialogTest {
    @SuppressWarnings("unchecked")
    private static GuideDialog create(List<Float> vertical, List<Float> horizontal, float defaultX, float defaultY,
                                      BiConsumer<List<Float>, List<Float>> apply) throws Exception {
        Constructor<GuideDialog> ctor = GuideDialog.class.getDeclaredConstructor(
                Component.class, List.class, List.class, float.class, float.class, BiConsumer.class);
        ctor.setAccessible(true);
        return ctor.newInstance(null, vertical, horizontal, defaultX, defaultY, apply);
    }

    private static Object field(Object target, String name) throws Exception {
        Field f = GuideDialog.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    private static void addRow(GuideDialog dialog, int axis, JTextField source) throws Exception {
        Method m = GuideDialog.class.getDeclaredMethod("addRow", int.class, JTextField.class);
        m.setAccessible(true);
        m.invoke(dialog, axis, source);
    }

    private static void commit(GuideDialog dialog) throws Exception {
        Method m = GuideDialog.class.getDeclaredMethod("commit");
        m.setAccessible(true);
        m.invoke(dialog);
    }

    private static JTextField rowField(GuideDialog dialog, int index) throws Exception {
        @SuppressWarnings("unchecked")
        List<Object> rows = (List<Object>) field(dialog, "rows");
        Field f = rows.get(index).getClass().getDeclaredField("field");
        f.setAccessible(true);
        return (JTextField) f.get(rows.get(index));
    }

    @Test
    public void addAndEditAreStagedUntilApplied() throws Exception {
        Assume.assumeFalse(GraphicsEnvironment.isHeadless());
        AtomicReference<List<Float>> appliedV = new AtomicReference<>();
        AtomicReference<List<Float>> appliedH = new AtomicReference<>();
        int[] calls = {0};
        SwingUtilities.invokeAndWait(() -> {
            try {
                GuideDialog dialog = create(Arrays.asList(100f, 120.5f), Collections.singletonList(50f), 540f, 960f,
                        (v, h) -> {
                            calls[0]++;
                            appliedV.set(v);
                            appliedH.set(h);
                        });
                JTextField addX = (JTextField) field(dialog, "addX");
                JTextField addY = (JTextField) field(dialog, "addY");
                assertEquals("默认位置预填为画布中线", "540", addX.getText());
                assertEquals("960", addY.getText());
                @SuppressWarnings("unchecked")
                List<Object> rows = (List<Object>) field(dialog, "rows");
                assertEquals(3, rows.size());

                // 修改已有位置、添加一条新的垂直参考线：应用前不回调
                rowField(dialog, 0).setText("0");
                addX.setText(" 320.5 ");
                addRow(dialog, 0, addX);
                addY.setText("NaN");
                addRow(dialog, 1, addY);
                assertEquals("NaN 应被拒绝，不新增行", 4, rows.size());
                assertEquals(0, calls[0]);

                commit(dialog);
                assertEquals(1, calls[0]);
                assertEquals(Arrays.asList(0f, 120.5f, 320.5f), appliedV.get());
                assertEquals(Collections.singletonList(50f), appliedH.get());
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });
    }

    @Test
    public void invalidEditedPositionBlocksApplyAndShowsNote() throws Exception {
        Assume.assumeFalse(GraphicsEnvironment.isHeadless());
        int[] calls = {0};
        AtomicReference<List<Float>> appliedV = new AtomicReference<>();
        AtomicReference<List<Float>> appliedH = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                GuideDialog dialog = create(Collections.singletonList(100f), Collections.emptyList(), 0f, 0f,
                        (v, h) -> {
                            calls[0]++;
                            appliedV.set(v);
                            appliedH.set(h);
                        });
                JTextField edited = rowField(dialog, 0);
                edited.setText("abc");
                commit(dialog);
                assertEquals("非法坐标不应应用", 0, calls[0]);

                Dialogs.Sheet sheet = (Dialogs.Sheet) field(dialog, "sheet");
                assertTrue("应提示输入数字坐标：" + sheet.note.getText(), sheet.note.getText().contains("数字"));

                // 改正后重新应用成功
                edited.setText("88");
                commit(dialog);
                assertEquals(1, calls[0]);
                assertEquals(Collections.singletonList(88f), appliedV.get());
                assertTrue("没有水平参考线时应用为空列表", appliedH.get().isEmpty());
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });
    }

    @Test
    public void removeRowsStagedAndCommitFinalLists() throws Exception {
        Assume.assumeFalse(GraphicsEnvironment.isHeadless());
        List<Float> sourceV = new ArrayList<>(Arrays.asList(10f, 20f));
        List<Float> sourceH = new ArrayList<>(Collections.singletonList(30f));
        AtomicReference<List<Float>> appliedV = new AtomicReference<>();
        AtomicReference<List<Float>> appliedH = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                GuideDialog dialog = create(sourceV, sourceH, 0f, 0f, (v, h) -> {
                    appliedV.set(v);
                    appliedH.set(h);
                });
                // 删除第一行（垂直 X=10），重建列表；此时尚未应用
                @SuppressWarnings("unchecked")
                List<Object> rows = (List<Object>) field(dialog, "rows");
                rows.remove(0);
                Method rebuild = GuideDialog.class.getDeclaredMethod("rebuild");
                rebuild.setAccessible(true);
                rebuild.invoke(dialog);
                assertEquals("删除仅暂存，原始列表不变", Arrays.asList(10f, 20f), sourceV);
                commit(dialog);
                assertEquals(Collections.singletonList(20f), appliedV.get());
                assertEquals(Collections.singletonList(30f), appliedH.get());
                assertEquals("原始列表引用不被就地修改", Arrays.asList(10f, 20f), sourceV);
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });
    }
}
