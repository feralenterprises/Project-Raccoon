package com.feralenterprises.raccoon.playtest.r02.shared;

import com.feralenterprises.raccoon.ui.component.Card;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.swing.border.EmptyBorder;

/** An existing section's contents over open scenery, with its foot fading into the panel. */
public final class ScenicCard extends Card {
	private final UiContext ui;
	private final SceneArt.Layer layer;
	private final float exposure;
	private final int headroom;
	private final BufferedImage location;
	private SceneArt scene;

	public ScenicCard(UiContext ui, String heading, SceneArt scene, float exposure, int headroom) {
		this(ui, heading, scene, exposure, headroom, null, false);
	}

	public ScenicCard(UiContext ui, String heading, SceneArt scene, float exposure, int headroom, BufferedImage location) {
		this(ui, heading, scene, exposure, headroom, location, false);
	}

	public ScenicCard(UiContext ui, String heading, SceneArt scene, float exposure, int headroom, boolean motion) {
		this(ui, heading, scene, exposure, headroom, null, motion);
	}

	private ScenicCard(UiContext ui, String heading, SceneArt scene, float exposure, int headroom, BufferedImage location, boolean motion) {
		super(ui, heading);
		this.location = location;
		this.ui = ui;
		this.scene = scene;
		this.exposure = exposure;
		this.headroom = headroom;
		layer = new SceneArt.Layer(this, ui, motion, true);
		setBorder(new EmptyBorder(7, 8, 8, 8));
	}

	@Override public java.awt.Insets getInsets() {
		return new java.awt.Insets(7 + headroom, 9, 8, 9);
	}

	public void setScene(SceneArt next) {
		if (scene == next) return;
		scene = next;
		repaint();
	}

	public void highlight() { layer.highlight(); }

	@Override protected Color headingColor() { return new Color(0xf6e6c8); }

	@Override protected void paintComponent(Graphics target) {
		Graphics2D g = (Graphics2D) target.create();
		int w = getWidth(), h = getHeight();
		if (w > 0 && h > 0) {
			Color ink = ui.palette().panel;
			g.setPaint(new GradientPaint(0, 0, SceneArt.alpha(ink, 120), 0, h, SceneArt.alpha(ink, 200)));
			g.fillRect(0, 0, w, h);
			layer.paint(g, scene, location, w, h, ink, exposure);
			g.setPaint(new GradientPaint(w * .21f, 0, SceneArt.alpha(ink, 0), w * .78f, 0, SceneArt.alpha(ink, 170)));
			g.fillRect(0, 0, w, h);
		}
		g.dispose();
	}
}
