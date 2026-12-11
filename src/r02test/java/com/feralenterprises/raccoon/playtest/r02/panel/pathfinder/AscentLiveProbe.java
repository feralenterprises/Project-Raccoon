package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;
import java.awt.*; import java.awt.event.*; import javax.swing.*; import java.util.*;
import com.feralenterprises.raccoon.ui.theme.*;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
/**
 * Drives the real Ascent atlas window with java.awt.Robot on a real (or Xvfb) display: mouse drag, wheel,
 * ctrl+wheel zoom, nav buttons, waypoint and journal clicks, typed ledger search, window resizing, native
 * maximize (also driven by the window manager, as Snap does), minimize, staying behind RuneLite when RuneLite is
 * clicked, and log-out/log-in with the window open, while the animation timer runs. Not part of {@code check}: it
 * needs a display with a window manager, e.g. {@code xvfb-run -a sh -c "openbox & gradle pathfinderAscentLive"},
 * or a desktop. Screens go to -Dascent.liveShots=DIR.
 */
public class AscentLiveProbe {
  static JFrame owner; static Robot r; static AscentAtlas atlas; static GoalSession s; static int pass, fail; static final java.util.List<String> errors = Collections.synchronizedList(new ArrayList<>());
  static void ui(Runnable x) throws Exception { SwingUtilities.invokeAndWait(x); }
  static double[] cam() throws Exception { double[][] o = new double[1][]; ui(() -> { AscentCanvas c = atlas.canvas(); o[0] = new double[]{c.tx, c.ty, c.k}; }); return o[0]; }
  static void check(String n, boolean ok) { if (ok) pass++; else fail++; System.out.println((ok ? "PASS " : "FAIL ") + n); }
  static void shot(String n) throws Exception { new java.io.File(System.getProperty("ascent.liveShots", "build/ascent-live")).mkdirs(); r.delay(450); Window w = AscentWindow.dialog() != null ? AscentWindow.dialog() : SwingUtilities.getWindowAncestor(atlas); javax.imageio.ImageIO.write(r.createScreenCapture(w.getBounds()), "png", new java.io.File(System.getProperty("ascent.liveShots", "build/ascent-live") + "/" + n + ".png")); }
  static Point screenOf(String id) throws Exception { Point[] p = new Point[1]; ui(() -> { double[] pos = atlas.atlasLayout().at(id); AscentCanvas c = atlas.canvas(); Point q = c.getLocationOnScreen(); p[0] = pos == null ? null : new Point((int) (q.x + c.tx + pos[0] * c.k), (int) (q.y + c.ty + pos[1] * c.k)); }); return p[0]; }
  static void click(Point p) { r.mouseMove(p.x, p.y); r.mousePress(InputEvent.BUTTON1_DOWN_MASK); r.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); r.delay(350); }
  static Point center(Component c) throws Exception { Point[] p = new Point[1]; ui(() -> { Point q = c.getLocationOnScreen(); p[0] = new Point(q.x + c.getWidth() / 2, q.y + c.getHeight() / 2); }); return p[0]; }
  static Component named(Container root, String name) { for (Component c : root.getComponents()) { if (name.equals(c.getName())) return c; if (c instanceof Container) { Component k = named((Container) c, name); if (k != null) return k; } } return null; }
  public static void main(String[] a) throws Exception {
    Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
      errors.add(e.toString());
      e.printStackTrace();
      if (t.getName().equals("main")) System.exit(2);   // a broken probe must fail, never hang with the window open
    });
    r = new Robot(); r.setAutoDelay(12);
    UiContext ctx = new UiContext(new DefaultFontSource(), AscentTests.assets(System.getProperty("ascent.sprites")));
    s = AscentTests.session("mid", java.time.Clock.fixed(java.time.Instant.parse("2026-12-06T18:00:00Z"), java.time.ZoneOffset.UTC));
    s.setGoal("DESERT_TREASURE_II");
    ui(() -> { owner = new JFrame("RuneLite (stand-in)"); owner.getContentPane().setBackground(Color.MAGENTA); owner.setBounds(0, 0, 300, 100); owner.setVisible(true); atlas = new AscentAtlas(ctx, s); atlas.showAtlas(owner, null); SwingUtilities.getWindowAncestor(atlas).setBounds(20, 20, 1400, 860); });
    r.delay(4000); r.waitForIdle();   // let the ember/fire animation run ~50 frames
    check("animation runs for 4 s with no paint exceptions", errors.isEmpty());
    shot("01-open");
    Point mid = center(atlas.canvas());
    double[] c0 = cam();
    r.mouseMove(mid.x, mid.y); r.mousePress(InputEvent.BUTTON1_DOWN_MASK); for (int i = 1; i <= 20; i++) r.mouseMove(mid.x, mid.y + i * 12); r.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); r.delay(300);
    double[] c1 = cam(); check("mouse drag pans the map (dy " + (c1[1] - c0[1]) + ")", Math.abs(c1[1] - c0[1] - 240) < 2);
    shot("02-after-drag");
    r.mouseMove(mid.x, mid.y); for (int i = 0; i < 3; i++) r.mouseWheel(3); r.delay(300);
    double[] c2 = cam(); check("mouse wheel scrolls the map (dy " + (c2[1] - c1[1]) + ")", c2[1] < c1[1] - 100);
    r.keyPress(KeyEvent.VK_CONTROL); for (int i = 0; i < 3; i++) r.mouseWheel(-1); r.keyRelease(KeyEvent.VK_CONTROL); r.delay(300);
    double[] c3 = cam(); check("ctrl+wheel zooms in (k " + c3[2] + ")", c3[2] > c2[2] + 0.1);
    r.keyPress(KeyEvent.VK_CONTROL); for (int i = 0; i < 3; i++) r.mouseWheel(1); r.keyRelease(KeyEvent.VK_CONTROL); r.delay(300);
    check("ctrl+wheel zooms back out", Math.abs(cam()[2] - c2[2]) < 0.05);
    // nav buttons
    Component campBtn = named(atlas, "pf-ascent-camp"), summitBtn = named(atlas, "pf-ascent-summit");
    click(center(summitBtn)); r.delay(300); double[] cs = cam();
    click(center(campBtn)); r.delay(300); double[] cc = cam();
    check("Summit and Back to camp buttons move the camera", cs[1] > cc[1] + 300);
    shot("03-camp");
    // drag that starts on a waypoint pans and does not select
    String id = s.ascent().legs.get(0).get(0);
    ui(() -> atlas.show(id)); r.delay(300);
    Point wp = screenOf(id); double[] d0 = cam();
    r.mouseMove(wp.x, wp.y); r.mousePress(InputEvent.BUTTON1_DOWN_MASK); for (int i = 1; i <= 10; i++) r.mouseMove(wp.x + i * 4, wp.y + i * 6); r.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); r.delay(300);
    String[] sel = new String[1]; ui(() -> sel[0] = s.ascentState().selected);
    check("a drag that starts on a waypoint pans and does not select it", sel[0] == null && Math.abs(cam()[1] - d0[1] - 60) < 2);
    // click selects
    wp = screenOf(id); click(wp); ui(() -> sel[0] = s.ascentState().selected);
    check("clicking a waypoint on screen selects it and opens its journal (" + id + ")", id.equals(sel[0]));
    shot("04-selected");
    // journal: wheel scroll and a row click
    JScrollPane js = atlas.journalScroll(); Point jp = center(js);
    int v0 = js.getVerticalScrollBar().getValue(); r.mouseMove(jp.x, jp.y); for (int i = 0; i < 4; i++) r.mouseWheel(2); r.delay(300);
    check("mouse wheel scrolls the journal (" + v0 + " -> " + js.getVerticalScrollBar().getValue() + ")", js.getVerticalScrollBar().getValue() > v0);
    ui(() -> { s.ascentState().selected = null; s.ascentChanged(); js.getVerticalScrollBar().setValue(0); atlas.tab(AscentState.Tab.EXPEDITION); }); r.delay(400);
    Component row = null; for (Component k : ((Container) js.getViewport().getView()).getComponents()) if (k instanceof AscentKit.Row && ((AscentKit.Row) k).action != null && k.getY() > 300) { row = k; break; }
    click(center(row)); ui(() -> sel[0] = s.ascentState().selected);
    check("clicking a journal row selects that waypoint (" + sel[0] + ")", sel[0] != null);
    // journal layout: every row fits inside the journal and rows never overlap
    boolean[] fits = {true}; ui(() -> { Container page = (Container) js.getViewport().getView(); int prevBottom = -1; for (Component k : page.getComponents()) { if (!k.isVisible()) continue; if (k.getX() < 0 || k.getX() + k.getWidth() > page.getWidth() + 1 || k.getY() < prevBottom - 1) fits[0] = false; prevBottom = k.getY() + k.getHeight(); if (k.getHeight() < k.getPreferredSize().height - 1) fits[0] = false; } });
    check("journal pieces sit inside the page, stacked without overlap or clipping", fits[0]);
    shot("05-journal-row");
    // ledger search typed with the keyboard
    ui(() -> atlas.tab(AscentState.Tab.LEDGER)); r.delay(300);
    Component fo0 = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
    for (int w = 0; w < 40; w++) { boolean[] ready = {false}; ui(() -> ready[0] = atlas.search().isShowing() && atlas.search().getWidth() > 40); if (ready[0]) break; r.delay(50); }
    r.delay(200);
    r.delay(400);   // let a window manager finish placing the window before aiming at a small field
    click(center(atlas.search()));
    for (int w = 0; w < 40 && !atlas.search().isFocusOwner(); w++) r.delay(50);   // a bare X server can hand over window focus late
    Component fo1 = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
    for (char ch : "temple".toCharArray()) { int k = KeyEvent.getExtendedKeyCodeForChar(ch); r.keyPress(k); r.keyRelease(k); } r.delay(400);
    String[] q = new String[1]; ui(() -> q[0] = s.ascentState().query);
    check("typing in the ledger search filters live (query=" + q[0] + ", text='" + atlas.search().getText() + "', focus before=" + (fo0 == null ? null : fo0.getName() + "/" + fo0.getClass().getSimpleName()) + " after click=" + (fo1 == null ? null : fo1.getName()) + " now=" + (KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() == null ? null : KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner().getName()) + ")", "temple".equals(q[0]) && atlas.search().hasFocus());
    shot("06-ledger");
    // resize narrow and wide: overlays never overlap, map keeps painting
    for (int[] sz : new int[][]{{900, 640}, {1100, 760}, {1580, 960}}) {
      ui(() -> SwingUtilities.getWindowAncestor(atlas).setBounds(10, 10, sz[0], sz[1])); r.delay(900);
      boolean[] ok = {true}; ui(() -> { java.util.List<Component> ov = new ArrayList<>(); for (String n : new String[]{"pf-ascent-rail", "pf-ascent-nav", "pf-ascent-legend", "pf-ascent-focusbar"}) { Component k = named(atlas, n); if (k != null && k.isVisible() && k.getWidth() > 0) ov.add(k); } for (int i = 0; i < ov.size(); i++) for (int j = i + 1; j < ov.size(); j++) if (ov.get(i).getBounds().intersects(ov.get(j).getBounds())) ok[0] = false; });
      Point m2 = center(atlas.canvas()); double[] e0 = cam();
      r.mouseMove(m2.x, m2.y); r.mousePress(InputEvent.BUTTON1_DOWN_MASK); for (int i = 1; i <= 10; i++) r.mouseMove(m2.x, m2.y - i * 10); r.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); r.delay(300);
      check(sz[0] + "x" + sz[1] + ": overlays never overlap and the map still pans", ok[0] && Math.abs(cam()[1] - e0[1]) > 50);
      boolean[] tabsOk = {true}; ui(() -> { for (String t : new String[]{"expedition", "waypoint", "ledger"}) { Component tab = named(atlas, "pf-ascent-tab-" + t); Rectangle rb = tab.getBounds(); if (!tab.isShowing() || rb.width < 24 || rb.x + rb.width > tab.getParent().getWidth() || rb.y + rb.height > tab.getParent().getHeight()) tabsOk[0] = false; } });
      click(center(named(atlas, "pf-ascent-tab-ledger"))); AscentState.Tab[] now = new AscentState.Tab[1]; ui(() -> now[0] = s.ascentState().tab);
      check(sz[0] + "x" + sz[1] + ": all three journal tabs visible, and the Ledger tab can be clicked", tabsOk[0] && now[0] == AscentState.Tab.LEDGER);
      click(center(named(atlas, "pf-ascent-tab-expedition")));
      shot("07-size-" + sz[0]);
    }
    // ---- window sizing that does not depend on the client's window chrome
    JFrame win = AscentWindow.dialog();
    check("the atlas is a real top-level window the system can maximize and snap (" + win.getClass().getSimpleName() + ")",
      win instanceof Frame && Toolkit.getDefaultToolkit().isFrameStateSupported(Frame.MAXIMIZED_BOTH));
    ui(() -> win.setBounds(60, 60, 1000, 700)); r.delay(700);
    Rectangle[] wb = new Rectangle[1]; Rectangle[] start = new Rectangle[1]; ui(() -> start[0] = win.getBounds());
    Rectangle[] work = new Rectangle[1]; ui(() -> work[0] = AscentWindow.workArea());
    java.util.function.Supplier<Boolean> fills = () -> { Rectangle b = win.getBounds(); return b.width >= work[0].width - 20 && b.height >= work[0].height - 40; };
    java.util.function.Supplier<String> label = () -> ((AbstractButton) named(atlas, "pf-ascent-maximize")).getText();
    click(center(named(atlas, "pf-ascent-maximize"))); r.delay(900);
    check("Maximize uses the native maximize and fills the screen (state " + win.getExtendedState() + ", " + win.getWidth() + "x" + win.getHeight() + ")",
      (win.getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH && fills.get() && label.get().contains("Restore"));
    click(center(named(atlas, "pf-ascent-maximize"))); r.delay(900); ui(() -> wb[0] = win.getBounds());
    check("Restore returns to the previous size", (win.getExtendedState() & Frame.MAXIMIZED_BOTH) == 0 && Math.abs(wb[0].width - start[0].width) <= 4 && Math.abs(wb[0].height - start[0].height) <= 4 && label.get().contains("Maximize"));
    Point dc = center(atlas.getComponent(0)); dc = new Point(dc.x + 80, dc.y);
    r.mouseMove(dc.x, dc.y); r.mousePress(InputEvent.BUTTON1_DOWN_MASK); r.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); r.mousePress(InputEvent.BUTTON1_DOWN_MASK); r.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); r.delay(900);
    check("double-clicking the header maximizes natively", (win.getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH && fills.get());
    click(center(named(atlas, "pf-ascent-maximize"))); r.delay(900);
    // maximize from outside the app, as the title-bar button, Snap or Win+Up do on Windows
    if (new java.io.File("/usr/bin/wmctrl").exists()) {
      new ProcessBuilder("wmctrl", "-r", "Pathfinder", "-b", "add,maximized_vert,maximized_horz").inheritIO().start().waitFor(); r.delay(1200);
      check("maximized by the window manager (like Snap / title bar): the atlas fills the screen and its button offers Restore",
        (win.getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH && fills.get() && label.get().contains("Restore") && atlas.canvas().getWidth() > work[0].width - 500);
      shot("08a-native-maximized");
      new ProcessBuilder("wmctrl", "-r", "Pathfinder", "-b", "remove,maximized_vert,maximized_horz").inheritIO().start().waitFor(); r.delay(1200);
      check("restored by the window manager: the button offers Maximize again", (win.getExtendedState() & Frame.MAXIMIZED_BOTH) == 0 && label.get().contains("Maximize"));
    }
    ui(() -> win.setBounds(60, 60, 1000, 700)); r.delay(700);
    Component grip = named(win.getLayeredPane(), "pf-ascent-resize-grip");
    Point g0 = center(grip);
    ui(() -> start[0] = win.getBounds());
    r.mouseMove(g0.x, g0.y); r.mousePress(InputEvent.BUTTON1_DOWN_MASK); for (int i = 1; i <= 12; i++) r.mouseMove(g0.x + i * 15, g0.y + i * 10); r.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); r.delay(700);
    ui(() -> wb[0] = win.getBounds());
    check("dragging the corner grip resizes the window (" + start[0].width + "x" + start[0].height + " -> " + wb[0].width + "x" + wb[0].height + ")", Math.abs(wb[0].width - start[0].width - 180) <= 4 && Math.abs(wb[0].height - start[0].height - 120) <= 4);
    r.mouseMove(g0.x + 180, g0.y + 120); r.mousePress(InputEvent.BUTTON1_DOWN_MASK); for (int i = 1; i <= 30; i++) r.mouseMove(g0.x + 180 - i * 40, g0.y + 120 - i * 40); r.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); r.delay(500);
    ui(() -> wb[0] = win.getBounds());
    check("the grip never shrinks the window below 720x480", wb[0].width == 720 && wb[0].height == 480);
    ui(() -> win.setBounds(40, 40, 1300, 820)); r.delay(700);
    shot("08-window-controls");

    // ---- log out and back in with the window open (each scope change disposes the page and builds a new one)
    ui(() -> { atlas.go(s.ascent().legs.get(0).get(1), null); }); r.delay(400);
    Point m3 = center(atlas.canvas()); r.mouseMove(m3.x, m3.y); r.mousePress(InputEvent.BUTTON1_DOWN_MASK); for (int i = 1; i <= 8; i++) r.mouseMove(m3.x, m3.y + i * 15); r.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); r.delay(300);
    double[] camBefore = cam(); String[] selBefore = new String[1]; String goalBefore = s.goal(); ui(() -> selBefore[0] = s.ascentState().selected);
    Rectangle bBefore = win.getBounds();
    ui(() -> atlas.dispose());   // page discarded: log-out
    r.delay(400);
    boolean[] parked = new boolean[1]; ui(() -> parked[0] = win.isVisible() && win.getContentPane() instanceof AscentWindow.Parked);
    check("log-out: the atlas window stays open (same size and place), showing the neutral signed-out view", parked[0] && win.getBounds().equals(bBefore));
    shot("09-logged-out");
    GoalSession outS = new GoalSession(FixtureSnapshot.builder(AccountScope.signedOut(9)).build(), java.time.Clock.systemUTC());
    AscentAtlas[] outA = new AscentAtlas[1]; boolean[] took = new boolean[1];
    ui(() -> { outA[0] = new AscentAtlas(ctx, outS); took[0] = outA[0].resumeOpenWindow(); }); r.delay(700);
    check("the signed-out Pathfinder page takes the window and shows no account data", took[0] && outS.ascent() == null && win.getContentPane() == outA[0]);
    shot("10-signed-out-page");
    ui(() -> outA[0].dispose()); r.delay(300);
    GoalSession again = new GoalSession(AscentTests.midSnapshot(), java.time.Clock.fixed(java.time.Instant.parse("2026-12-06T18:00:00Z"), java.time.ZoneOffset.UTC));
    AscentAtlas[] backA = new AscentAtlas[1];
    ui(() -> { backA[0] = new AscentAtlas(ctx, again); took[0] = backA[0].resumeOpenWindow(); }); r.delay(1200);
    atlas = backA[0];
    double[] camAfter = cam(); String[] selAfter = new String[1]; ui(() -> selAfter[0] = again.ascentState().selected);
    check("log back in: same window, same destination and selected waypoint (" + selAfter[0] + ")", took[0] && goalBefore.equals(again.goal()) && selBefore[0].equals(selAfter[0]) && win.getBounds().equals(bBefore));
    check("log back in: the map opens on the same view (k " + camBefore[2] + " -> " + camAfter[2] + ", ty " + (int) camBefore[1] + " -> " + (int) camAfter[1] + ")", Math.abs(camAfter[2] - camBefore[2]) < 0.01 && Math.abs(camAfter[1] - camBefore[1]) < 2 && Math.abs(camAfter[0] - camBefore[0]) < 2);
    Point m4 = center(atlas.canvas()); double[] e4 = cam();
    r.mouseMove(m4.x, m4.y); r.mousePress(InputEvent.BUTTON1_DOWN_MASK); for (int i = 1; i <= 10; i++) r.mouseMove(m4.x, m4.y - i * 10); r.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); r.delay(300);
    check("after logging back in the map still pans", Math.abs(cam()[1] - e4[1]) > 50);
    shot("11-logged-back-in");
    // ---- watching something else: clicking back into RuneLite must not drag the atlas along, and it can minimize
    JFrame atlasWin = AscentWindow.dialog();
    ui(() -> { owner.setBounds(0, 0, 640, 480); atlasWin.setBounds(320, 240, 1000, 700); }); r.delay(900);
    click(center(atlas.getComponent(0))); r.delay(600);           // the player works in the atlas
    Point ownerOnly = new Point(0, 0); ui(() -> { Point p = owner.getContentPane().getLocationOnScreen(); ownerOnly.setLocation(p.x + 60, p.y + 60); });
    click(ownerOnly); r.delay(900);                               // ...then clicks back into RuneLite
    Point overlap = new Point(0, 0); ui(() -> { Point p = owner.getContentPane().getLocationOnScreen(); overlap.setLocation(p.x + owner.getContentPane().getWidth() - 40, p.y + owner.getContentPane().getHeight() - 40); });
    Color seen = r.getPixelColor(overlap.x, overlap.y);
    check("clicking RuneLite brings RuneLite in front; the atlas stays behind it (pixel " + seen + ")", seen.equals(Color.MAGENTA) && !atlasWin.isFocused());
    shot("12-runelite-in-front");
    check("the atlas can be minimized (the system supports it for this window)", Toolkit.getDefaultToolkit().isFrameStateSupported(Frame.ICONIFIED));
    ui(() -> atlasWin.setExtendedState(atlasWin.getExtendedState() | Frame.ICONIFIED)); r.delay(1000);
    click(ownerOnly); r.delay(900);
    check("minimized, it stays minimized when you click back into RuneLite", (atlasWin.getExtendedState() & Frame.ICONIFIED) != 0);
    s.setGoal(s.goal()); r.delay(600);                           // a live update while minimized
    check("live updates never un-minimize or raise it", (atlasWin.getExtendedState() & Frame.ICONIFIED) != 0);
    ui(() -> atlas.showAtlas(owner, null)); r.delay(1000);         // "Open full map" in the sidebar
    check("Open full map brings a minimized atlas back", (atlasWin.getExtendedState() & Frame.ICONIFIED) == 0 && atlasWin.isShowing());
    check("no exceptions on the UI thread during the whole session" + (errors.isEmpty() ? "" : " " + errors.subList(0, Math.min(3, errors.size()))), errors.isEmpty());
    System.out.println(pass + " live interaction checks passed, " + fail + " failed.");
    System.exit(fail > 0 ? 1 : 0);
  }
}
