package com.kw.gdx.inspector;

import static com.sun.jna.platform.win32.WinUser.GWL_STYLE;
import static com.sun.jna.platform.win32.WinUser.SWP_FRAMECHANGED;
import static com.sun.jna.platform.win32.WinUser.SWP_NOACTIVATE;
import static com.sun.jna.platform.win32.WinUser.SWP_NOZORDER;
import static com.sun.jna.platform.win32.WinUser.SWP_SHOWWINDOW;
import static com.sun.jna.platform.win32.WinUser.WS_CAPTION;
import static com.sun.jna.platform.win32.WinUser.WS_CHILD;
import static com.sun.jna.platform.win32.WinUser.WS_MAXIMIZEBOX;
import static com.sun.jna.platform.win32.WinUser.WS_MINIMIZEBOX;
import static com.sun.jna.platform.win32.WinUser.WS_POPUP;
import static com.sun.jna.platform.win32.WinUser.WS_SYSMENU;
import static com.sun.jna.platform.win32.WinUser.WS_THICKFRAME;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.platform.win32.WinDef.RECT;
import com.sun.jna.ptr.IntByReference;

import java.awt.Canvas;

/**
 * Owns only the temporary parenting of the original LWJGL window, never its OpenGL context.
 */
final class GameWindow {
    private static final int FRAME = WS_POPUP | WS_CAPTION | WS_THICKFRAME | WS_SYSMENU | WS_MINIMIZEBOX | WS_MAXIMIZEBOX;
    private static final int POSITION = SWP_NOZORDER | SWP_NOACTIVATE | SWP_FRAMECHANGED;
    private final User32 windows = User32.INSTANCE;
    private final HWND game, host;
    private final int pid;
    private final RECT original = new RECT();
    private int style;
    private boolean attached;

    GameWindow(Canvas canvas, int pid, long handle) {
        this.pid = pid;
        game = new HWND(new Pointer(handle));
        host = new HWND(Native.getComponentPointer(canvas));
    }

    private boolean isGame() {
        IntByReference owner = new IntByReference();
        return pid > 0 && windows.GetWindowThreadProcessId(game, owner) != 0 && owner.getValue() == pid;
    }

    void attach() {
        if (!isGame() || windows.GetParent(game) != null || !windows.GetWindowRect(game, original)) {
            throw new IllegalStateException("Expected a standalone window belonging to game PID " + pid);
        }
        style = windows.GetWindowLong(game, GWL_STYLE);
        if (style == 0 || (style & WS_CHILD) != 0)
            throw new IllegalStateException("Unsupported window style");
        windows.SetWindowLong(game, GWL_STYLE, (style & ~FRAME) | WS_CHILD);
        windows.SetParent(game, host);
        attached = host.equals(windows.GetParent(game));
        if (!attached) {
            restore();
            throw new IllegalStateException("Windows rejected SetParent");
        }
        if (!resize()) {
            detach();
            throw new IllegalStateException("Cannot fit game to inspector canvas");
        }
        System.out.println("[Inspector] Embedded LWJGL window for PID " + pid);
    }

    boolean resize() {
        if (!attached || !isGame() || !host.equals(windows.GetParent(game))) return false;
        // AWT component dimensions are logical units. Use actual client pixels, including at 150% DPI.
        RECT size = new RECT();
        return windows.GetClientRect(host, size) && windows.SetWindowPos(game, null, 0, 0,
                Math.max(1, size.right), Math.max(1, size.bottom), POSITION | SWP_SHOWWINDOW);
    }

    void detach() {
        if (!attached || !isGame() || !host.equals(windows.GetParent(game))) return;
        windows.SetParent(game, null);
        restore();
        attached = false;
    }

    private void restore() {
        windows.SetWindowLong(game, GWL_STYLE, style);
        windows.SetWindowPos(game, null, original.left, original.top, original.right - original.left,
                original.bottom - original.top, POSITION);
    }
}
