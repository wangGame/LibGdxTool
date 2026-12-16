package com.kw.gdx.inspector;

import com.kw.gdx.inspector.protocol.Snapshot;
import org.junit.Test;

import javax.swing.SwingUtilities;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public class ActorTreeTest {
    @Test public void completeNameWinsOverParentPrefixAndEnterStillCycles() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            List<Integer> commands = new ArrayList<>();
            ActorTree tree = new ActorTree(commands::add);
            Snapshot s = new Snapshot();
            s.rows.add(new Snapshot.Row(1, 0, "root", "Group", false, 0, 0));
            s.rows.add(new Snapshot.Row(2, 1, "homeBtnPanel", "Table", false, 0, 0));
            s.rows.add(new Snapshot.Row(3, 2, "homeBtn", "Table", false, 0, 1));
            s.selected = 1;
            tree.refresh(s);
            assertTrue(tree.findNext("homeBtn"));
            assertTrue(tree.findNext("homeBtn"));
            assertEquals(Arrays.asList(3, 2), commands);
        });
    }

    @Test public void searchCyclesDuplicateNamesWithoutEchoingRemoteSelection() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            List<Integer> commands = new ArrayList<>();
            ActorTree tree = new ActorTree(commands::add);
            Snapshot s = new Snapshot();
            s.rows.add(new Snapshot.Row(1, 0, "root", "Group", false, 0, 0));
            s.rows.add(new Snapshot.Row(2, 1, "行星", "Group", false, 0, 0));
            s.rows.add(new Snapshot.Row(20, 1, "行星", "Group", false, 0, 0));
            s.selected = 1;
            tree.refresh(s);
            assertTrue(commands.isEmpty());
            assertTrue(tree.findNext("行星"));
            assertTrue(tree.findNext("行星"));
            assertTrue(tree.findNext("#2"));
            assertFalse(tree.findNext("#21"));
            assertEquals(Arrays.asList(2, 20, 2), commands);
            s.rows.remove(1);
            tree.refresh(s);
            assertEquals(3, commands.size());
            assertFalse(tree.reveal(2));
        });
    }
}
