package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;
import java.awt.*; import java.awt.event.*; import javax.swing.*; import java.util.*;
import com.feralenterprises.raccoon.ui.theme.*;
/**
 * Drives the real Ascent atlas window with java.awt.Robot on a real (or Xvfb) display: mouse drag, wheel,
 * ctrl+wheel zoom, nav buttons, waypoint and journal clicks, typed ledger search and window resizing, while
 * the animation timer runs. Not part of {@code check} because it needs a display; run it with
 * {@code xvfb-run -a gradle pathfinderAscentLive} or on a desktop. Screens go to -Dascent.liveShots=DIR.
 */
public class AscentLiveProbe {
  static Robot r; static AscentAtlas atlas; static GoalSession s; static int pass, fail; static final java.util.List<String> errors = Collections.synchronizedList(new ArrayList<>());
  static void ui(Runnable x) throws Exception { SwingUtilities.invokeAndWait(x); }
  static double[] cam() throws Exception { double[][] o = new double[1][]; ui(() -> { AscentCanvas c = atlas.canvas(); o[0] = new double[]{c.tx, c.ty, c.k}; }); return o[0]; }
  static void check(String n, boolean ok) { if (ok) pass++; else fail++; System.out.println((ok ? "PASS " : "FAIL ") + n); }
  static void shot(String n) throws Exception { new java.io.File(System.getProperty("ascent.liveShots", "build/ascent-live")).mkdirs(); r.delay(450); Window w = SwingUtilities.getWindowAncestor(atlas); javax.imageio.ImageIO.write(r.createScreenCapture(w.getBounds()), "png", new java.io.File(System.getProperty("ascent.liveShots", "build/ascent-live") + "/" + n + ".png")); }
  static Point screenOf(String id) throws Exception { Point[] p = new Point[1]; ui(() -> { double[] pos = atlas.atlasLayout().at(id); AscentCanvas c = atlas.canvas(); Point q = c.getLocationOnScreen(); p[0] = pos == null ? null : new Point((int) (q.x + c.tx + pos[0] * c.k), (int) (q.y + c.ty + pos[1] * c.k)); }); return p[0]; }
  static void click(Point p) { r.mouseMove(p.x, p.y); r.mousePress(InputEvent.BUTTON1_DOWN_MASK); r.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); r.delay(350); }
  static Point center(Component c) throws Exception { Point[] p = new Point[1]; ui(() -> { Point q = c.getLocationOnScreen(); p[0] = new Point(q.x + c.getWidth() / 2, q.y + c.getHeight() / 2); }); return p[0]; }
  static Component named(Container root, String name) { for (Component c : root.getComponents()) { if (name.equals(c.getName())) return c; if (c instanceof Container) { Component k = named((Container) c, name); if (k != null) return k; } } return null; }
  public static void main(String[] a) throws Exception {
    Thread.setDefaultUncaughtExceptionHandler((t, e) -> errors.add(e.toString()));
    r = new Robot(); r.setAutoDelay(12);
    UiContext ctx = new UiContext(new DefaultFontSource(), AscentTests.assets(System.getProperty("ascent.sprites")));
    s = AscentTests.session("mid", java.time.Clock.fixed(java.time.Instant.parse("2026-12-06T18:00:00Z"), java.time.ZoneOffset.UTC));
    s.setGoal("DESERT_TREASURE_II");
    ui(() -> { JFrame owner = new JFrame("RuneLite (stand-in)"); owner.setBounds(0, 0, 300, 100); owner.setVisible(true); atlas = new AscentAtlas(ctx, s); atlas.showAtlas(owner, null); SwingUtilities.getWindowAncestor(atlas).setBounds(20, 20, 1400, 860); });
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
    check("no exceptions on the UI thread during the whole session" + (errors.isEmpty() ? "" : " " + errors.subList(0, Math.min(3, errors.size()))), errors.isEmpty());
    System.out.println(pass + " live interaction checks passed, " + fail + " failed.");
    System.exit(fail > 0 ? 1 : 0);
  }
}
