package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.Track;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Positions for the Ascent atlas in world coordinates (y grows downward; camp at y = 0, the summit far above, the road
 * behind below). Pure geometry from the model and the player's disclosure state; recomputed when either changes.
 */
final class AscentLayout {
	/** Waypoints shown per leg before the rest fold into a "+N" marker. */
	static final int CAP = 9;

	enum Type { WAYPOINT, TRACK, SUMMIT, CAMP, MORE, SEAL, SEAL_TRACK, FOLD, LOW_LABEL }

	static final class Item {
		final Type type;
		final String id;
		final double x, y;
		final int leg, count;
		/** For MORE: the leg it folds ("train" for the training grounds). */
		final String key;
		Item(Type type, String id, double x, double y, int leg, int count, String key) {
			this.type = type; this.id = id; this.x = x; this.y = y; this.leg = leg; this.count = count; this.key = key;
		}
	}

	static final class Band {
		final String kind, label, sub;
		final double y0, y1;
		final int leg;
		Band(String kind, double y0, double y1, int leg, String label, String sub) {
			this.kind = kind; this.y0 = y0; this.y1 = y1; this.leg = leg; this.label = label; this.sub = sub;
		}
	}

	static final class Mark {
		final String label, action, cls;
		final double y;
		Mark(String label, double y, String action, String cls) { this.label = label; this.y = y; this.action = action; this.cls = cls; }
	}

	static final class LegInfo {
		final int leg, rows, hidden;
		final List<String> all, visible;
		final double y0, y1, rowHeight;
		LegInfo(int leg, List<String> all, List<String> visible, int hidden, int rows, double y0, double y1, double rowHeight) {
			this.leg = leg; this.all = all; this.visible = visible; this.hidden = hidden; this.rows = rows; this.y0 = y0; this.y1 = y1;
			this.rowHeight = rowHeight;
		}
	}

	/**
	 * Vertical room one waypoint needs: medallion, a label wrapped at about 15 characters a line (up to four lines), its
	 * status line and level gates, plus the 20 px of hand-placed drift. Rows in a leg take their tallest member's room.
	 */
	static double rowHeight(AscentModel m, List<String> ids) {
		double h = 160;
		for (String id : ids) {
			AscentModel.Node n = m.node(id);
			if (n == null) continue;
			int lines = Math.min(4, Math.max(1, (int) Math.ceil(n.label.length() / 15.0)));
			double need = 36 + 39 + lines * 17 + 22 + (m.openGates(n).isEmpty() ? 0 : 22) + 28;
			h = Math.max(h, need);
		}
		return h;
	}

	static final class Fog {
		final double y0, y1;
		final int legs;
		final List<String> ids;
		Fog(double y0, double y1, int legs, List<String> ids) { this.y0 = y0; this.y1 = y1; this.legs = legs; this.ids = ids; }
	}

	/** Disclosure state the layout reads (owned by {@link AscentState}). */
	interface Disclosure {
		int charted(int legs);
		boolean expanded(String key);
		boolean roadOpen();
	}

	final double width, left, usable, cx, campY = 0, summitY, minY, maxY;
	final int perRow, charted, legCount;
	final Map<String, double[]> pos = new LinkedHashMap<>();
	final List<Item> items = new ArrayList<>();
	final List<Mark> marks = new ArrayList<>();
	final List<Band> bands = new ArrayList<>();
	final List<LegInfo> legs = new ArrayList<>();
	final Fog fog;

	AscentLayout(AscentModel m, double viewWidth, Disclosure d) {
		boolean narrow = viewWidth < 700;
		width = narrow ? Math.max(640, Math.round(viewWidth)) : Math.max(940, Math.round(viewWidth));
		left = narrow ? 96 : 150;
		double right = narrow ? 24 : 150;
		usable = width - left - right;
		cx = left + usable / 2;
		// a label plate is at most 144 px wide and each waypoint may drift 8 px either way: columns never come closer than that
		perRow = (int) Math.max(3, Math.min(9, Math.floor(usable / 166)));
		legCount = m.legs.size();
		charted = Math.max(0, Math.min(d.charted(legCount), legCount - 1));

		// road behind (below camp)
		List<String[]> low = new ArrayList<>();
		for (String id : m.done) low.add(new String[]{id, "seal"});
		for (Track t : m.skills) if (t.done && !t.preview) low.add(new String[]{t.id, "sealtrack"});
		boolean lowOpen = d.roadOpen() || m.summitReached();
		double bottom = 150;
		if (!low.isEmpty()) {
			int perS = (int) Math.max(4, Math.floor(usable / 122));
			List<String[]> show = lowOpen ? low : low.subList(0, Math.min(perS, low.size()));
			double top = 270;
			int rows = (show.size() + perS - 1) / perS;
			for (int i = 0; i < show.size(); i++) {
				int r = i / perS, c = i % perS, cols = Math.min(perS, show.size() - r * perS);
				String id = show.get(i)[0];
				double x = cx + (c - (cols - 1) / 2.0) * (usable / perS) + (hash(id) % 13 - 6);
				double y = top + r * 108 + (hash(id + "y") % 15 - 7);
				put(id, x, y);
				items.add(new Item("seal".equals(show.get(i)[1]) ? Type.SEAL : Type.SEAL_TRACK, id, x, y, -1, 0, null));
			}
			items.add(new Item(Type.LOW_LABEL, null, cx, 168, -1, low.size(), lowOpen ? "open" : String.valueOf(low.size() - show.size())));
			bottom = top + rows * 108 + 80;
			bands.add(new Band("low", 110, bottom, -1, "The road behind", null));
			marks.add(new Mark("Road behind", top, "low", "low"));
		}
		maxY = bottom;

		items.add(new Item(Type.CAMP, null, cx, campY, -1, 0, null));
		marks.add(new Mark("Camp", campY, "camp", "cur"));
		double y = campY - 50;

		// training grounds
		List<Track> train = new ArrayList<>();
		for (Track t : m.skills) if (!t.done || t.preview && t.previewLevel > 0) train.add(t);
		if (!train.isEmpty()) {
			int perP = (int) Math.max(4, Math.min(10, Math.floor(usable / 112)));
			double y0 = y - 92;
			List<Track> sorted = new ArrayList<>(train);
			sorted.sort(Comparator.comparingInt((Track t) -> t.done ? 1 : 0).thenComparingInt(t -> t.locked() ? 1 : 0).thenComparingInt(t -> t.ri));
			int hidden = 0;
			if (!d.expanded("train") && sorted.size() > perP) { hidden = sorted.size() - (perP - 1); sorted = sorted.subList(0, perP - 1); }
			List<String> list = new ArrayList<>();
			for (Track t : sorted) list.add(t.id);
			if (hidden > 0) list.add("more:train");
			int rows = (list.size() + perP - 1) / perP;
			for (int i = 0; i < list.size(); i++) {
				int r = i / perP, c = i % perP, cols = Math.min(perP, list.size() - r * perP);
				double x = cx + (c - (cols - 1) / 2.0) * (usable / perP), yy = y0 - r * 112;
				String id = list.get(i);
				put(id, x, yy);
				items.add("more:train".equals(id) ? new Item(Type.MORE, id, x, yy + 4, -1, hidden, "train") : new Item(Type.TRACK, id, x, yy, -1, 0, null));
			}
			double top = y0 - (rows - 1) * 112 - 98; // room above the flags for ribbons, below the band caption
			if (d.expanded("train") && train.size() > perP) items.add(new Item(Type.FOLD, null, 26, top + 66, -1, 0, "train"));
			int open = 0;
			boolean pvMet = false;
			for (Track t : train) { if (!t.done) open++; else pvMet = true; }
			bands.add(new Band("train", top, y, -1, "Training grounds", open + (open == 1 ? " skill" : " skills") + " · train in any order"
				+ (pvMet ? " · ◆ preview-met shown" : "")));
			marks.add(new Mark("Training", (top + y) / 2, "train", ""));
			y = top - 10;
		}

		// legs: vertical extents bottom-up
		for (int k = 0; k <= charted && k < legCount; k++) {
			List<String> all = m.legs.get(k);
			List<String> vis = all;
			int hidden = 0;
			if (!d.expanded(String.valueOf(k)) && all.size() > CAP) { vis = all.subList(0, CAP - 1); hidden = all.size() - vis.size(); }
			int count = vis.size() + (hidden > 0 ? 1 : 0);
			int rows = Math.max(1, (count + perRow - 1) / perRow);
			double rh = rowHeight(m, vis);
			double h = 90 + rows * rh;
			legs.add(new LegInfo(k, all, vis, hidden, rows, y - h, y, rh));
			y -= h;
		}
		int fogLegs = legCount - 1 - charted;
		if (fogLegs > 0) {
			List<String> hid = new ArrayList<>();
			for (int k = charted + 1; k < legCount; k++) hid.addAll(m.legs.get(k));
			fog = new Fog(y - 250, y, fogLegs, hid);
			y = fog.y0;
			marks.add(new Mark(fogLegs + (fogLegs > 1 ? " legs in cloud" : " leg in cloud"), (fog.y0 + fog.y1) / 2, "scout", "fog"));
		} else fog = null;
		summitY = y - 150;
		if (m.goalId != null) { put(m.goalId, cx, summitY); items.add(new Item(Type.SUMMIT, m.goalId, cx, summitY, -1, 0, null)); }
		marks.add(new Mark("Summit", summitY, "summit", "top"));
		minY = summitY - 215;

		// horizontal order top-down: each waypoint sits near the mean of what it leads to
		for (int i = legs.size() - 1; i >= 0; i--) {
			LegInfo li = legs.get(i);
			List<String> list = new ArrayList<>(li.visible);
			Map<String, Double> pref = new LinkedHashMap<>();
			for (String id : list) {
				double sum = 0;
				int c = 0;
				for (String dep : m.dependents.getOrDefault(id, Collections.emptyList())) { double[] p = pos.get(dep); if (p != null) { sum += p[0]; c++; } }
				pref.put(id, c > 0 ? sum / c : cx + (hash(id) % 200 - 100));
			}
			list.sort(Comparator.comparingDouble((String id) -> pref.get(id)).thenComparingInt(m::ri));
			if (li.hidden > 0) list.add("more:" + li.leg);
			int n = list.size(), rows = li.rows, cols = (n + rows - 1) / rows;
			double colW = usable / Math.max(cols, 1);
			for (int j = 0; j < n; j++) {
				int r = j % rows, c = j / rows;
				String id = list.get(j);
				double x = left + colW * (c + 0.5);
				if (rows > 1) x += (r % 2 == 1 ? 0.22 : -0.22) * colW;
				if (cols == 1) x = cx;
				x += hash(id) % 17 - 8;
				double yy = li.y1 - 100 - r * li.rowHeight - hash(id + "v") % 20;
				put(id, x, yy);
				items.add(id.startsWith("more:") ? new Item(Type.MORE, id, x, yy, li.leg, li.hidden, String.valueOf(li.leg))
					: new Item(Type.WAYPOINT, id, x, yy, li.leg, 0, null));
			}
			bands.add(new Band("leg", li.y0, li.y1, li.leg, li.leg == 0 ? "Within reach" : "Leg " + AscentModel.ROMAN[Math.min(li.leg + 1, 20)],
				li.leg == 0 ? li.all.size() + (li.all.size() == 1 ? " waypoint" : " waypoints") + " · no set order"
					: li.all.size() + (li.all.size() == 1 ? " waypoint" : " waypoints") + " · " + li.leg + (li.leg == 1 ? " leg" : " legs") + " above camp"));
			marks.add(new Mark(li.leg == 0 ? "Within reach" : "Leg " + AscentModel.ROMAN[Math.min(li.leg + 1, 20)], (li.y0 + li.y1) / 2, "leg:" + li.leg,
				li.leg == 0 ? "reach" : ""));
		}
	}

	private void put(String id, double x, double y) { pos.put(id, new double[]{x, y}); }

	double[] at(String id) { return pos.get(id); }

	double height() { return maxY - minY; }

	/** Where a trail to {@code id} should end when it is folded into a "+N" marker or hidden in cloud. */
	double[] trailTarget(AscentModel m, String id) {
		double[] p = pos.get(id);
		if (p != null) return p;
		int k = m.legOf(id);
		if (fog != null && k > charted) return new double[]{Double.NaN, fog.y1 - 30};
		if (k >= 0 && k <= charted) return pos.get("more:" + k);
		return null;
	}

	/** FNV-1a, as the approved prototype, so the gentle hand-placed jitter is stable between runs. */
	static int hash(String s) {
		int h = 0x811c9dc5;
		for (int i = 0; i < s.length(); i++) { h ^= s.charAt(i); h *= 16777619; }
		return (int) ((h & 0xffffffffL) % 1_000_000_007L) & 0x7fffffff;
	}
}
