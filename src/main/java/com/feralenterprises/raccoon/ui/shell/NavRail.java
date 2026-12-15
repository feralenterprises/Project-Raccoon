package com.feralenterprises.raccoon.ui.shell;

import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.layout.StackLayout;
import com.feralenterprises.raccoon.ui.paint.Paints;
import com.feralenterprises.raccoon.ui.paint.ThemedToolTip;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.Palette;
import com.feralenterprises.raccoon.ui.theme.Tokens;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JToolTip;
import javax.swing.KeyStroke;
import javax.swing.MenuElement;
import javax.swing.MenuSelectionManager;

/**
 * Vertical navigation rail. One button per rail destination, grouped; the selected destination is highlighted.
 * With the approved R02 look attached ({@link R02Look}) it is the approved graphical rail: 38 px, 32x34 buttons with
 * the master's own icon art, the radial active frame and the brass tick (owner repair, 27 Nov 2026). Without it the
 * prototype monogram buttons remain (framework tests, structural skin). A destination whose art is still loading or
 * unmapped shows its monogram, never an empty button.
 */
public final class NavRail extends JPanel implements com.feralenterprises.raccoon.ui.lifecycle.Disposable {
	private final UiContext ctx;
	private final Navigator nav;
	private final Map<String, RailButton> buttons = new LinkedHashMap<>();
	private final SidebarOrder order;
	private final java.util.function.Consumer<String> onNavigate = id -> {
		buttons.values().forEach(JComponent::repaint);
		RailButton b = buttons.get(id);
		if (b != null && b.getHeight() > 0) b.scrollRectToVisible(new java.awt.Rectangle(0, 0, b.getWidth(), b.getHeight()));
	};

	public NavRail(UiContext ctx, Navigator nav) {
		this.ctx = ctx;
		this.nav = nav;
		boolean r02 = ctx.look() != null;
		setLayout(new StackLayout(r02 ? R02Look.RAIL_GAP : 2));
		if (r02) {
			setBorder(javax.swing.BorderFactory.createEmptyBorder(R02Look.RAIL_PAD_Y, R02Look.RAIL_PAD_X, R02Look.RAIL_PAD_Y, R02Look.RAIL_WIDTH - R02Look.RAIL_PAD_X - R02Look.RAIL_BUTTON_W));
			ctx.look().skin.art.addListener(artListener);
		}
		setOpaque(true);
		List<String> visibleIds = new ArrayList<>();
		Destination.Group last = null;
		for (Destination d : nav.destinations()) {
			if (!d.inRail()) continue;
			if (last != null && d.group() != last && !r02) add(new Separator());
			last = d.group();
			RailButton b = new RailButton(d);
			buttons.put(d.id(), b);
			visibleIds.add(d.id());
			add(b);
		}
		order = new SidebarOrder(visibleIds);
		if (r02) buttons.values().forEach(button -> button.setComponentPopupMenu(new RailOrderMenu(button)));
		nav.addListener(onNavigate);
	}

	public RailButton button(String id) { return buttons.get(id); }
	public int buttonCount() { return buttons.size(); }

	public List<String> orderedIds() { return order.ids(); }
	public boolean hasCustomOrder() { return !order.isDefault(); }

	void bindOrder(Supplier<String> read, Consumer<String> write) {
		List<String> previous = order.ids();
		order.bind(read, write);
		applyOrder(previous);
	}

	private void applyOrder(List<String> previous) {
		List<String> ids = order.ids();
		RailButton focused = null;
		for (int i = 0; i < ids.size(); i++) {
			RailButton button = buttons.get(ids.get(i));
			if (button.isFocusOwner()) focused = button;
			// Keep the existing Swing components, focus state, and listeners attached.
			if (getComponentZOrder(button) != i) setComponentZOrder(button, i);
		}
		revalidate();
		repaint();
		if (focused != null) {
			doLayout();
			focused.scrollRectToVisible(new java.awt.Rectangle(0, 0, focused.getWidth(), focused.getHeight()));
		}
		firePropertyChange("sidebarOrder", previous, ids);
	}

	public boolean moveToPosition(String id, int index) { return changeOrder(() -> order.moveTo(id, index)); }
	public boolean restoreDefaultOrder() { return changeOrder(order::reset); }

	JMenuItem resetOrderItem(Component anchor) {
		return orderItem("Restore default sidebar order", !order.isDefault(), () -> applyChange(order::reset, anchor));
	}

	private JMenuItem orderItem(String label, boolean enabled, Runnable action) {
		JMenuItem item = new JMenuItem(label);
		styleOrderItem(item);
		item.setEnabled(enabled);
		item.addActionListener(e -> action.run());
		return item;
	}

	private void styleOrderItem(JMenuItem item) {
		item.setFont(ctx.font(FontRole.BODY));
		item.setBackground(ctx.palette().panel);
		item.setForeground(ctx.palette().text);
	}

	private boolean changeOrder(Supplier<SidebarOrder.Change> action) {
		List<String> previous = order.ids();
		SidebarOrder.Change change = action.get();
		if (change == SidebarOrder.Change.CHANGED) applyOrder(previous);
		return change != SidebarOrder.Change.SAVE_FAILED;
	}

	private void applyChange(Supplier<SidebarOrder.Change> action, Component anchor) {
		if (!changeOrder(action) && anchor.isShowing())
			JOptionPane.showMessageDialog(anchor, "The sidebar order could not be saved.", "Sidebar order", JOptionPane.WARNING_MESSAGE);
	}

	private final class RailOrderMenu extends JPopupMenu {
		private final RailButton button;
		private final JMenuItem up, down, reset;

		RailOrderMenu(RailButton button) {
			this.button = button;
			String id = button.destination().id();
			String name = button.destination().label();
			up = orderItem("Move " + name + " up", true, () -> applyChange(() -> order.move(id, -1), button));
			down = orderItem("Move " + name + " down", true, () -> applyChange(() -> order.move(id, 1), button));
			reset = resetOrderItem(button);
			add(up);
			add(down);
			addSeparator();
			add(reset);
		}

		void refresh() {
			String id = button.destination().id();
			up.setEnabled(order.canMove(id, -1));
			down.setEnabled(order.canMove(id, 1));
			reset.setEnabled(!order.isDefault());
			styleOrderItem(up);
			styleOrderItem(down);
			styleOrderItem(reset);
		}
	}

	private final java.util.function.Consumer<String> artListener = n -> { for (RailButton b : buttons.values()) if (n.equals(b.iconName())) b.repaint(); };

	@Override
	public void dispose() {
		nav.removeListener(onNavigate);
		if (ctx.look() != null) ctx.look().skin.art.removeListener(artListener);
	}

	@Override public boolean isOpaque() { return R02Look.of(ctx) == null; }

	@Override
	public Dimension getPreferredSize() {
		if (R02Look.of(ctx) != null) {
			java.awt.Insets in = getInsets();
			return new Dimension(R02Look.RAIL_WIDTH, ((StackLayout) getLayout()).heightForWidth(this, R02Look.RAIL_BUTTON_W + in.left + in.right));
		}
		int w = Tokens.RAIL_WIDTH - Tokens.RAIL_SCROLLBAR;
		return new Dimension(w, ((StackLayout) getLayout()).heightForWidth(this, w) + 4);
	}

	@Override
	protected void paintComponent(Graphics g) {
		// R02: transparent; the rail container paints the rail behind the whole visible height.
		if (R02Look.of(ctx) != null) return;
		Graphics2D g2 = Paints.prepare(g);
		Palette p = ctx.palette();
		g2.setColor(ctx.themed() ? p.background : p.panelRaised);
		g2.fillRect(0, 0, getWidth(), getHeight());
		if (ctx.themed()) Paints.tile(g2, ctx.assets().art(ArtKey.SURFACE_FIELDSTONE), 0, 0, getWidth(), getHeight(), 0.22f);
		g2.dispose();
	}

	private final class Separator extends JComponent {
		@Override public Dimension getPreferredSize() { return new Dimension(10, 7); }
		@Override protected void paintComponent(Graphics g) {
			g.setColor(ctx.themed() ? Paints.alpha(ctx.palette().accent, 120) : ctx.palette().border);
			g.drawLine(5, 3, getWidth() - 6, 3);
		}
	}

	public final class RailButton extends JButton {
		private final Destination d;

		RailButton(Destination d) {
			this.d = d;
			setContentAreaFilled(false);
			setBorderPainted(false);
			setFocusPainted(false);
			setOpaque(false);
			setRolloverEnabled(true);
			setToolTipText(d.label());
			getAccessibleContext().setAccessibleName(d.label());
			addActionListener(e -> nav.navigate(d.id()));
			if (ctx.look() != null) {
				getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_F10, InputEvent.SHIFT_DOWN_MASK), "sidebarOrderMenu");
				getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_CONTEXT_MENU, 0), "sidebarOrderMenu");
				getActionMap().put("sidebarOrderMenu", new AbstractAction() {
					@Override public void actionPerformed(ActionEvent e) {
						JPopupMenu menu = getComponentPopupMenu();
						if (menu != null && isShowing()) {
							menu.show(RailButton.this, getWidth(), 0);
							for (MenuElement element : menu.getSubElements()) {
								if (element.getComponent().isEnabled()) {
									MenuSelectionManager.defaultManager().setSelectedPath(new MenuElement[] {menu, element});
									break;
								}
							}
						}
					}
				});
			}

			// No visible rail scrollbar: keyboard focus scrolls the button into view.
			addFocusListener(new java.awt.event.FocusAdapter() {
				@Override public void focusGained(java.awt.event.FocusEvent e) { scrollRectToVisible(new java.awt.Rectangle(0, 0, getWidth(), getHeight())); }
			});
			// Polish layer: the active socket breathes (rp-pulse, 3.6 s). Only the current button repaints.
			com.feralenterprises.raccoon.ui.r02.env.Motion.animate(this, ctx,
				() -> isCurrent() ? new java.awt.Rectangle(0, 0, getWidth(), getHeight()) : new java.awt.Rectangle());
		}

		@Override public JPopupMenu getComponentPopupMenu() {
			JPopupMenu menu = super.getComponentPopupMenu();
			if (menu instanceof RailOrderMenu) ((RailOrderMenu) menu).refresh();
			return menu;
		}

		public Destination destination() { return d; }
		public boolean isCurrent() { return d.id().equals(nav.current()); }
		/** The approved icon art for this destination (null without the R02 look or when unmapped). */
		public String iconName() { return ctx.look() == null ? null : ctx.look().railIcon(d.id()); }
		/** True when this button currently draws its approved icon (not the monogram fallback). */
		public boolean showsIcon() {
			com.feralenterprises.raccoon.ui.waystation.Waystation ws = com.feralenterprises.raccoon.ui.waystation.Waystation.of(ctx);
			if (ws != null && ws.railGlyph(d.id()) != null) return true;
			R02Look look = R02Look.of(ctx);
			return look != null && iconName() != null && look.skin.image(iconName()) != null;
		}

		@Override public JToolTip createToolTip() { return ThemedToolTip.create(ctx, this); }
		@Override public Dimension getPreferredSize() {
			if (R02Look.of(ctx) != null) return new Dimension(R02Look.RAIL_BUTTON_W, R02Look.RAIL_BUTTON_H);
			return new Dimension(Tokens.RAIL_WIDTH - Tokens.RAIL_SCROLLBAR, Tokens.RAIL_BUTTON_HEIGHT);
		}

		/** RailButtons paint their glow and tick a few px outside their bounds (into the rail). */
		@Override public boolean isOpaque() { return false; }

		@Override
		protected void paintComponent(Graphics g) {
			R02Look look = R02Look.of(ctx);
			if (look != null) { paintR02((Graphics2D) g, look); return; }
			Graphics2D g2 = Paints.prepare(g);
			Palette p = ctx.palette();
			int w = getWidth(), h = getHeight();
			boolean on = isCurrent();
			g2.setColor(on ? p.accentDim : (getModel().isRollover() ? p.panelRaised : p.panel));
			g2.fillRect(3, 1, w - 6, h - 2);
			g2.setColor(on ? p.accent : p.border);
			g2.drawRect(3, 1, w - 7, h - 3);
			if (on) { g2.setColor(p.accent); g2.fillRect(0, 3, 2, h - 6); }
			if (isFocusOwner()) {
				g2.setColor(p.focus);
				g2.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{2f, 2f}, 0f));
				g2.drawRect(5, 3, w - 11, h - 7);
			}
			g2.setFont(ctx.font(FontRole.SMALL).deriveFont(java.awt.Font.BOLD));
			FontMetrics fm = g2.getFontMetrics();
			g2.setColor(on ? p.text : p.muted);
			String m = d.monogram();
			g2.drawString(m, (w - fm.stringWidth(m)) / 2, (h - fm.getHeight()) / 2 + fm.getAscent());
			g2.dispose();
		}

		/**
		 * rp-pulse above the resting frame: the inset ring warms from --rp-brass (#c9a25a) to --rp-brass-hi (#f2d58e),
		 * the top highlight from .35 to .45 and the glow from 6 px at .25 to 12 px at .5 (k: 0 at rest, 1 at the peak).
		 */
		private void paintPulse(Graphics2D g, int w, int h, double k) {
			if (k <= 0.01) return;
			java.awt.Composite oc = g.getComposite();
			g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
			for (int i = 1; i <= 4; i++) { // the widening outer glow, as far as the rail lets the button paint
				g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, (float) (k * 0.10 * (5 - i) / 4)));
				g.setColor(new java.awt.Color(242, 213, 142));
				g.setStroke(new BasicStroke(1f));
				g.draw(new java.awt.geom.RoundRectangle2D.Double(0.5 - i + 1, 0.5 - i + 1, w - 1 + 2 * (i - 1), h - 1 + 2 * (i - 1), 16 + 2 * i, 16 + 2 * i));
			}
			g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, (float) k));
			g.setColor(new java.awt.Color(0xf2d58e));
			g.draw(new java.awt.geom.RoundRectangle2D.Double(1.5, 1.5, w - 3, h - 3, 14, 14));
			g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, (float) (k * 0.10)));
			g.setColor(new java.awt.Color(255, 240, 200));
			g.drawLine(5, 2, w - 6, 2);
			g.setComposite(oc);
		}

		/**
		 * Gate C: the Waystation socket (FR-ART-005) for the button state with the route's FR-ART-006 glyph composed
		 * over it, the brass selection tick and the existing focus ring. A route without a kit glyph keeps its R02 icon
		 * or monogram, never an empty socket.
		 */
		private void paintWaystation(Graphics2D g0, R02Look look, com.feralenterprises.raccoon.ui.waystation.Waystation ws) {
			Graphics2D g2 = Paints.prepare(g0);
			int w = getWidth(), h = getHeight();
			boolean on = isCurrent();
			com.feralenterprises.raccoon.ui.waystation.Waystation.SocketState state = !isEnabled()
				? com.feralenterprises.raccoon.ui.waystation.Waystation.SocketState.DISABLED
				: on ? com.feralenterprises.raccoon.ui.waystation.Waystation.SocketState.SELECTED
				: getModel().isRollover() || getModel().isPressed() ? com.feralenterprises.raccoon.ui.waystation.Waystation.SocketState.HOVER
				: com.feralenterprises.raccoon.ui.waystation.Waystation.SocketState.NORMAL;
			ws.socket(g2, state, 0, 0);
			java.awt.image.BufferedImage glyph = ws.railGlyph(d.id());
			if (glyph != null) {
				int[] o = ws.railIconOffset();
				com.feralenterprises.raccoon.ui.waystation.Px.image(g2, glyph, o[0], o[1] + (getModel().isPressed() ? 1 : 0));
			} else {
				java.awt.image.BufferedImage icon = iconName() == null ? null : look.skin.image(iconName());
				int ix = (w - R02Look.RAIL_ICON) / 2, iy = (h - R02Look.RAIL_ICON) / 2;
				if (icon != null) {
					int[] r = com.feralenterprises.raccoon.ui.r02.paint.ImageFx.contain(icon, ix, iy, R02Look.RAIL_ICON, R02Look.RAIL_ICON);
					com.feralenterprises.raccoon.ui.r02.paint.ImageFx.sprite(g2, icon, r[0], r[1], r[2], r[3]);
				} else {
					g2.setFont(ctx.font(FontRole.SMALL).deriveFont(java.awt.Font.BOLD));
					FontMetrics fm = g2.getFontMetrics();
					g2.setColor(new java.awt.Color(241, 215, 165));
					g2.drawString(d.monogram(), (w - fm.stringWidth(d.monogram())) / 2, (h - fm.getHeight()) / 2 + fm.getAscent());
				}
			}
			if (on) R02Look.RAIL_TICK.paint(g2, new java.awt.geom.Rectangle2D.Double(31, 8, 3, 16), look.skin.images());
			if (isFocusOwner()) {
				g2.setColor(ws.color("focus.outline"));
				g2.setStroke(new BasicStroke(2f));
				g2.draw(new java.awt.geom.RoundRectangle2D.Double(1, 1, w - 2, h - 2, 8, 8));
			}
			g2.dispose();
		}

		private void paintR02(Graphics2D g0, R02Look look) {
			com.feralenterprises.raccoon.ui.waystation.Waystation ws = com.feralenterprises.raccoon.ui.waystation.Waystation.of(ctx);
			if (ws != null) { paintWaystation(g0, look, ws); return; }
			Graphics2D g2 = Paints.prepare(g0);
			int w = getWidth(), h = getHeight();
			java.awt.geom.Rectangle2D box = new java.awt.geom.Rectangle2D.Double(0, 0, w, h);
			boolean on = isCurrent();
			if (on) {
				R02Look.RAIL_ACTIVE.paint(g2, box, look.skin.images());
				paintPulse(g2, w, h, com.feralenterprises.raccoon.ui.r02.env.Motion.wave(look.skin.clock.seconds(), 3.6, 0));
			}
			else if (getModel().isRollover() || getModel().isPressed()) R02Look.RAIL_HOVER.paint(g2, box, look.skin.images());
			java.awt.image.BufferedImage icon = iconName() == null ? null : look.skin.image(iconName());
			int ix = (w - R02Look.RAIL_ICON) / 2, iy = (h - R02Look.RAIL_ICON) / 2;
			if (icon != null) {
				int[] r = com.feralenterprises.raccoon.ui.r02.paint.ImageFx.contain(icon, ix, iy, R02Look.RAIL_ICON, R02Look.RAIL_ICON);
				// filter: drop-shadow(0 1px 1px rgba(0,0,0,.8)); image-rendering: pixelated
				com.feralenterprises.raccoon.ui.r02.paint.ImageFx.sprite(g2, shadowOf(icon), r[0], r[1] + 1, r[2], r[3]);
				com.feralenterprises.raccoon.ui.r02.paint.ImageFx.sprite(g2, icon, r[0], r[1], r[2], r[3]);
			} else {
				g2.setFont(ctx.font(FontRole.SMALL).deriveFont(java.awt.Font.BOLD));
				FontMetrics fm = g2.getFontMetrics();
				g2.setColor(on ? new java.awt.Color(241, 215, 165) : new java.awt.Color(201, 189, 165));
				String m = d.monogram();
				g2.drawString(m, (w - fm.stringWidth(m)) / 2, (h - fm.getHeight()) / 2 + fm.getAscent());
			}
			if (on) R02Look.RAIL_TICK.paint(g2, new java.awt.geom.Rectangle2D.Double(31, 8, 3, 16), look.skin.images());
			if (isFocusOwner()) {
				g2.setColor(com.feralenterprises.raccoon.ui.r02.paint.R02Styles.FOCUS);
				g2.setStroke(new BasicStroke(2f));
				g2.draw(new java.awt.geom.RoundRectangle2D.Double(1, 1, w - 2, h - 2, 14, 14));
			}
			g2.dispose();
		}
	}

	private static final Map<java.awt.image.BufferedImage, java.awt.image.BufferedImage> SHADOWS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

	/** The icon's alpha as rgba(0,0,0,0.8), softened by a 1 px box blur (CSS drop-shadow 0 1px 1px). */
	static java.awt.image.BufferedImage shadowOf(java.awt.image.BufferedImage src) {
		return SHADOWS.computeIfAbsent(src, s -> {
			int w = s.getWidth(), h = s.getHeight();
			int[] a = new int[w * h];
			for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) a[y * w + x] = s.getRGB(x, y) >>> 24;
			java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
				int sum = 0, n = 0;
				for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
					int xx = x + dx, yy = y + dy;
					if (xx >= 0 && yy >= 0 && xx < w && yy < h) { sum += a[yy * w + xx]; n++; }
				}
				out.setRGB(x, y, (Math.round(sum / (float) n * 0.8f) << 24));
			}
			return out;
		});
	}
}
