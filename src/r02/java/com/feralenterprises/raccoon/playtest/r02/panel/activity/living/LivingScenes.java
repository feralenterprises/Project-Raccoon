package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import com.feralenterprises.raccoon.ui.r02.living.Diorama;
import com.feralenterprises.raccoon.ui.r02.living.Diorama.Layer;
import com.feralenterprises.raccoon.ui.r02.living.Diorama.Prop;
import java.awt.Color;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Living Gielinor places, as data: which game objects stand where, at what depth, under which light. Every id is a
 * cache identifier read from the player's own client at runtime (object recolours are the object definitions' own);
 * nothing here is image data. Read against an installed OSRS cache (December 2026 revision) for Phase III.
 */
final class LivingScenes {
	private LivingScenes() { }

	/** Zulrah's shrine pillar: object 11698 (model 5013) and its own recolours. */
	static final short[] PILLAR_FIND = {6817, 6697, 6693, 7580}, PILLAR_REPLACE = {21543, 21547, 45, 7341};
	/** Venom pool: object 45493 (model 34657) recolours. */
	static final short[] VENOM_FIND = {20416, 18368}, VENOM_REPLACE = {28562, 29590};
	/** Swamp bubbles: object 735 (model 2259) recolour. */
	static final short[] BUBBLE_FIND = {18192}, BUBBLE_REPLACE = {31514};
	/** Water surface texture (sprite 470) and swamp mud (sprite 444). */
	static final int WATER = 470, MUD = 444;
	/** Zulrah: model 14408, idle sequence 5070, frame 0; framed at the angle that shows both fins. */
	static final int ZULRAH_MODEL = 14408, ZULRAH_IDLE = 5070;
	static final double ZULRAH_AZIMUTH = 200;

	/** Zul-Andra: the shrine lake at night, swamp trees on the far bank, the shrine pillars and a venom pool in the water. */
	static final Diorama.Scene ZUL_ANDRA = new Diorama.Scene("Zul-Andra", new Color(0x0a1418), new Color(0x1c3434), new Color(0x2f4a44),
		new Color(0x0d2422), new Color(0xa8d8bc), new Color(0xd6e6c0), WATER, MUD, 16, List.of(
			Prop.of(14150, 30, 0.04f, 77, 0.095, 0.50f, Layer.FAR),
			Prop.of(14149, 200, 0.27f, 76, 0.085, 0.55f, Layer.FAR),
			Prop.of(14150, 300, 0.50f, 77, 0.080, 0.58f, Layer.FAR),
			Prop.of(14147, 120, 0.80f, 78, 0.090, 0.55f, Layer.FAR),
			Prop.of(5013, 220, 0.40f, 92, 0.150, 0.30f, Layer.MID).recolor(PILLAR_FIND, PILLAR_REPLACE).sunk(),
			Prop.of(5013, 40, 0.56f, 94, 0.140, 0.34f, Layer.MID).recolor(PILLAR_FIND, PILLAR_REPLACE).sunk(),
			Prop.of(34657, 30, 0.66f, 116, 0.26, 0.05f, Layer.MID).recolor(VENOM_FIND, VENOM_REPLACE),
			Prop.of(2259, 0, 0.86f, 106, 0.20, 0.10f, Layer.MID).recolor(BUBBLE_FIND, BUBBLE_REPLACE),
			Prop.of(1703, 70, 0.08f, 132, 0.25, 0.0f, Layer.NEAR),
			Prop.of(12943, 200, 0.01f, 12, 0.32, 0f, Layer.FORE).onLedger(),
			Prop.of(1674, 45, 0.075f, 14, 0.30, 0f, Layer.FORE).onLedger(),
			Prop.of(32611, 210, 0.95f, 8, 0.36, 0f, Layer.FORE).onLedger()),
		List.of(Prop.of(1674, 30, 0, 0, 0.21, 0f, Layer.NEAR), Prop.of(12943, 140, 0, 0, 0.19, 0f, Layer.NEAR)),
		List.of(Prop.of(5280, 205, 0.52f, 64, 0.34, 0.05f, Layer.NEAR),
			Prop.of(1703, 20, 0.16f, 38, 0.40, 0.0f, Layer.NEAR), Prop.of(1705, 80, 0.86f, 84, 0.40, 0.05f, Layer.NEAR),
			Prop.of(2259, 0, 0.26f, 104, 0.34, 0.10f, Layer.NEAR).recolor(BUBBLE_FIND, BUBBLE_REPLACE),
			Prop.of(34657, 150, 0.74f, 132, 0.30, 0.15f, Layer.NEAR).recolor(VENOM_FIND, VENOM_REPLACE),
			Prop.of(1704, 150, 0.40f, 150, 0.40, 0.15f, Layer.NEAR)));

	/** Any activity or idle: a riverside at dusk with willow, oak and yew on the far bank and a lamp at the water. */
	static final Diorama.Scene RIVERSIDE = new Diorama.Scene("Riverside", new Color(0x1c1828), new Color(0x5a3c4a), new Color(0x8a5a50),
		new Color(0x16202a), new Color(0xf0c890), new Color(0xf3d29a), WATER, MUD, 14, List.of(
			Prop.of(12949, 30, 0.06f, 77, 0.075, 0.48f, Layer.FAR),
			Prop.of(12930, 160, 0.30f, 77, 0.080, 0.46f, Layer.FAR),
			Prop.of(12928, 260, 0.52f, 78, 0.078, 0.50f, Layer.FAR),
			Prop.of(12947, 200, 0.82f, 86, 0.120, 0.25f, Layer.MID),
			Prop.of(1669, 0, 0.62f, 88, 0.18, 0.30f, Layer.MID),
			Prop.of(1703, 70, 0.10f, 132, 0.25, 0.0f, Layer.NEAR),
			Prop.of(12943, 200, 0.0f, 12, 0.27, 0f, Layer.FORE).onLedger(),
			Prop.of(1324, 30, 0.95f, 8, 0.30, 0f, Layer.FORE).onLedger()),
		List.of(Prop.of(12943, 30, 0, 0, 0.19, 0f, Layer.NEAR), Prop.of(1707, 140, 0, 0, 0.30, 0f, Layer.NEAR)),
		List.of(Prop.of(1703, 20, 0.22f, 40, 0.40, 0.0f, Layer.NEAR), Prop.of(1705, 80, 0.78f, 74, 0.40, 0.05f, Layer.NEAR),
			Prop.of(1704, 150, 0.44f, 112, 0.40, 0.10f, Layer.NEAR)));

	/** Signed out: the same riverside under a still night, deep fog, no lamp. */
	static final Diorama.Scene NIGHT = new Diorama.Scene("Night", new Color(0x05070d), new Color(0x101828), new Color(0x1c2638),
		new Color(0x0a1018), new Color(0x8fa6c8), new Color(0xc9d6ee), WATER, MUD, 14, List.of(
			Prop.of(12949, 30, 0.06f, 77, 0.075, 0.70f, Layer.FAR),
			Prop.of(12930, 160, 0.30f, 77, 0.080, 0.70f, Layer.FAR),
			Prop.of(12928, 260, 0.52f, 78, 0.078, 0.72f, Layer.FAR),
			Prop.of(12947, 200, 0.82f, 86, 0.120, 0.55f, Layer.MID),
			Prop.of(12943, 200, 0.0f, 12, 0.27, 0.45f, Layer.FORE).onLedger()),
		List.of(Prop.of(12943, 30, 0, 0, 0.19, 0.45f, Layer.NEAR)), List.of(Prop.of(1703, 20, 0.30f, 50, 0.24, 0.5f, Layer.NEAR)));

	/** Texture id to its sprite's average colour (textured foliage and rock faces are shaded flat with it). */
	static final Map<Integer, Integer> TEXTURE_RGB = Map.of(33, 0x451c00, 8, 0x333c10, 30, 0x454e1c, 11, 0x504840, 35, 0x9c8856, 60, 0x323b10);

	/** Every mesh a scene needs (props, margin props and, for Zul-Andra, the actor). */
	static List<Prop> meshes(Diorama.Scene s) {
		List<Prop> out = new ArrayList<>(s.props);
		out.addAll(s.margin);
		out.addAll(s.openWater);
		return out;
	}

	/** Every sprite a Living page may draw: textures, the stone frame and tabs, and section icons. */
	static final int[] SPRITES = {WATER, MUD, 812, 821, 822, 823, 824, 825, 826, 827, 828, 829, 830, 168, 203, 776, 216, 1096};

	static Set<Integer> models() {
		Set<Integer> ids = new LinkedHashSet<>();
		for (Prop p : meshes(ZUL_ANDRA)) ids.add(p.model);
		for (Prop p : meshes(RIVERSIDE)) ids.add(p.model);
		ids.add(ZULRAH_MODEL);
		return ids;
	}
}
