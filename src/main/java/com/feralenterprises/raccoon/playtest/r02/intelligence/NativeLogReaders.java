package com.feralenterprises.raccoon.playtest.r02.intelligence;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;

/** Reads only personal, rendered game surfaces. Missing slots and unrecognized lines carry no value. */
final class NativeLogReaders {
	private static final int MAX_ROWS = 500;
	private static final Pattern TAG = Pattern.compile("<[^>]*>");
	private static final Pattern COLOR = Pattern.compile("@[a-zA-Z0-9_]+@");
	private static final String NUMBER = "([0-9]+|[0-9]{1,3}(?:,[0-9]{3})+)";
	private static final Pattern COUNT = Pattern.compile("^" + NUMBER + "$");
	private static final Pattern OBTAINED = Pattern.compile("^Obtained:\\s*([0-9]{1,4})\\s*/\\s*([0-9]{1,4})$", Pattern.CASE_INSENSITIVE);
	private static final Pattern HEADER_KC = Pattern.compile(
		"^(.*?)\\s*(kill count|kills|completion count|completions|clears|chests opened|chest count|opened)\\s*:\\s*" + NUMBER + "$",
		Pattern.CASE_INSENSITIVE);
	private static final Pattern PERSONAL_BEST = Pattern.compile(
		"^Personal best:\\s*(?:(\\d{1,2}):)?(\\d{1,3}):([0-5]\\d)(?:\\.([0-9]{1,3}))?$", Pattern.CASE_INSENSITIVE);
	private static final Pattern CHAT_KC = Pattern.compile(
		"^Your (.{1,120}?) (kill|chest) count is(?::\\s*|\\s+)" + NUMBER + "\\.?$", Pattern.CASE_INSENSITIVE);
	private static final String UNLOCK = "New item added to your collection log: ";

	private NativeLogReaders() { }

	static final class Reading {
		final Map<String, Object> rows = new LinkedHashMap<>();
		final Map<String, Object> headerKc = new LinkedHashMap<>();
		final Set<String> unread = new LinkedHashSet<>();

		@Override
		public boolean equals(Object other) {
			if (!(other instanceof Reading)) return false;
			Reading r = (Reading) other;
			return rows.equals(r.rows) && headerKc.equals(r.headerKc) && unread.equals(r.unread);
		}

		@Override
		public int hashCode() {
			return java.util.Objects.hash(rows, headerKc, unread);
		}
	}

	static boolean personalLog(Client client) {
		return client.getVarbitValue(VarbitID.COLLECTION_POH_HOST_BOOK_OPEN) == 0;
	}

	static Reading collection(Client client) {
		if (!personalLog(client)) return null;
		Widget header = client.getWidget(InterfaceID.Collection.HEADER_TEXT);
		Widget items = client.getWidget(InterfaceID.Collection.ITEMS_CONTENTS);
		if (!visible(header) || !visible(items)) return null;
		Widget[] headings = header.getChildren();
		Widget[] slots = items.getChildren();
		if (headings == null || headings.length == 0 || headings.length > 32 || slots == null || slots.length > MAX_ROWS) return null;
		String page = widgetText(headings[0]);
		if (page.isEmpty() || page.length() > 120) return null;
		String pageKey = "page:" + key(page);
		Reading result = new Reading();
		int obtained = -1;
		int listed = -1;
		Set<String> ambiguous = new HashSet<>();
		for (int i = 1; i < headings.length; i++) {
			String line = widgetText(headings[i]);
			Matcher total = OBTAINED.matcher(line);
			if (total.matches()) {
				if (listed >= 0) return null;
				obtained = Integer.parseInt(total.group(1));
				listed = Integer.parseInt(total.group(2));
			} else {
				Matcher best = PERSONAL_BEST.matcher(line);
				if (best.matches()) {
					String metric = pageKey + ":pb-ms";
					long ms = personalBest(best);
					if (ms > 0 && !ambiguous.contains(metric) && result.rows.putIfAbsent(metric, ms) != null) {
						ambiguous.add(metric);
						result.rows.remove(metric);
					}
					continue;
				}
				Matcher kc = HEADER_KC.matcher(line);
				if (!kc.matches()) continue;
				String name = kc.group(1).isBlank() ? page : kc.group(1);
				String rowKey = metric(kc.group(2)) + ":" + key(name);
				Long value = count(kc.group(3));
				if (value != null && !ambiguous.contains(rowKey) && result.headerKc.putIfAbsent(rowKey, value) != null) {
					ambiguous.add(rowKey);
					result.headerKc.remove(rowKey);
				}
			}
		}
		if (listed < 0 || obtained > listed) return null;
		Set<Integer> ids = new HashSet<>();
		int obtainedItems=0;
		for (Widget slot : slots) {
			if (slot == null || slot.getItemId() <= 0) continue;
			int id = slot.getItemId();
			int opacity = slot.getOpacity();
			if (!ids.add(id) || opacity < 0 || opacity > 255) return null;
			result.rows.put(pageKey+":item:"+id,opacity==0);
			if (opacity == 0) {
				result.rows.put("item:" + id, true);
				int quantity = slot.getItemQuantity();
				if (quantity > 0) result.rows.put("quantity:" + id, quantity);
				obtainedItems++;
			}
		}
		if (ids.size() != listed || obtainedItems != obtained) return null;
		result.rows.put(pageKey + ":obtained", obtained);
		result.rows.put(pageKey + ":listed", listed);
		if ("all pets".equals(key(page)) || "skilling pets".equals(key(page))) result.headerKc.clear();
		return result;
	}

	private static long personalBest(Matcher best) {
		long hours = best.group(1) == null ? 0 : Long.parseLong(best.group(1));
		long minutes = Long.parseLong(best.group(2)), seconds = Long.parseLong(best.group(3));
		if (best.group(1) != null && minutes >= 60) return -1;
		String fraction = best.group(4) == null ? "" : best.group(4);
		return ((hours * 60 + minutes) * 60 + seconds) * 1_000 + Long.parseLong((fraction + "000").substring(0, 3));
	}

	static Reading killLog(Client client) {
		Widget title = client.getWidget(InterfaceID.KillLog.INTERFACE_TITLE);
		if (!visible(title)) return null;
		String heading = widgetText(title);
		String prefix;
		if ("Boss Kill Log".equals(heading)) prefix = "boss:";
		else if ("Slayer Kill Log".equals(heading)) prefix = "slayer:";
		else return null;
		Widget[] names = column(client.getWidget(InterfaceID.KillLog.NAME));
		Widget[] counts = column(client.getWidget(InterfaceID.KillLog.KILL));
		if (names == null || counts == null || names.length > MAX_ROWS || names.length != counts.length) return null;
		Set<String> seen = new HashSet<>();
		Reading result = new Reading();
		for (int i = 0; i < names.length; i++) {
			String name = widgetText(names[i]);
			String value = widgetText(counts[i]);
			if (name.endsWith(":")) name = name.substring(0, name.length() - 1).strip();
			if (name.isEmpty()) {
				if (!value.isEmpty()) return null;
				continue;
			}
			String row = prefix + key(name);
			if (name.length() > 120 || !seen.add(row)) return null;
			if (value.isEmpty() || value.startsWith("Lots!")) {
				result.unread.add(row);
			} else {
				Long amount = count(value);
				if (amount == null) return null;
				result.rows.put(row, amount);
			}
		}
		return seen.isEmpty() ? null : result;
	}

	static Map<String, Object> chatKc(String message) {
		Matcher match = CHAT_KC.matcher(COLOR.matcher(clean(message)).replaceAll(""));
		if (!match.matches()) return Map.of();
		String name = key(match.group(1));
		String unit = metric(match.group(2));
		Long count = count(match.group(3));
		if (name.isEmpty() || count == null || ("barrows".equals(name) && "kill".equals(unit))) return Map.of();
		return Map.of(unit + ":" + name, count);
	}

	private static final Pattern CHAT_PB = Pattern.compile(
		"^(?:Fight |Challenge )?duration:\\s*(?:(\\d{1,2}):)?(\\d{1,3}):([0-5]\\d)(?:\\.([0-9]{1,3}))?"
			+ "(?:\\.\\s*Personal best:\\s*(?:(\\d{1,2}):)?(\\d{1,3}):([0-5]\\d)(?:\\.([0-9]{1,3}))?|\\s*\\(new personal best\\))\\.?$",
		Pattern.CASE_INSENSITIVE);

	/** ACT-BOSS-01: the personal best in a kill's duration line, in milliseconds; -1 when there is none. */
	static long chatPersonalBest(String message) {
		if (message == null) return -1;
		Matcher m = CHAT_PB.matcher(COLOR.matcher(clean(message)).replaceAll(""));
		if (!m.matches()) return -1;
		boolean newBest = m.group(6) == null;
		int base = newBest ? 1 : 5;
		long hours = m.group(base) == null ? 0 : Long.parseLong(m.group(base));
		long minutes = Long.parseLong(m.group(base + 1)), seconds = Long.parseLong(m.group(base + 2));
		if (m.group(base) != null && minutes >= 60) return -1;
		String fraction = m.group(base + 3) == null ? "" : m.group(base + 3);
		return ((hours * 60 + minutes) * 60 + seconds) * 1_000 + Long.parseLong((fraction + "000").substring(0, 3));
	}

	/** The lower-case encounter name of a game kill-count line, or null. */
	static String chatKcName(String message) {
		Matcher match = CHAT_KC.matcher(COLOR.matcher(clean(message)).replaceAll(""));
		return match.matches() ? key(match.group(1)) : null;
	}

	static String collectionUnlock(String message) {
		String text = clean(message);
		if (!text.startsWith(UNLOCK)) return null;
		String name = text.substring(UNLOCK.length()).strip();
		return name.isEmpty() || name.length() > 120 ? null : name;
	}

	private static String metric(String description) {
		String key = key(description);
		if (key.startsWith("kill")) return "kill";
		if (key.startsWith("completion") || key.equals("clears")) return "completion";
		return "chest";
	}

	private static Long count(String text) {
		if (text.length() > 18 || !COUNT.matcher(text).matches()) return null;
		return Long.parseLong(text.replace(",", ""));
	}

	private static Widget[] column(Widget widget) {
		if (widget == null) return null;
		Widget[] children = widget.getChildren();
		if (children != null && children.length > MAX_ROWS) return null;
		if (children != null) {
			for (Widget child : children) if (!widgetText(child).isBlank()) return children;
		}
		Widget[] dynamic = widget.getDynamicChildren();
		return dynamic == null || dynamic.length == 0 ? children : dynamic;
	}

	private static boolean visible(Widget widget) {
		return widget != null && !widget.isHidden();
	}

	private static String widgetText(Widget widget) {
		return widget == null ? "" : clean(widget.getText());
	}

	private static String clean(String text) {
		if (text == null || text.length() > 512) return "";
		String plain = text.indexOf('<') < 0 ? text : TAG.matcher(text).replaceAll("");
		return plain.replace('\u00a0', ' ').strip();
	}

	private static String key(String text) {
		return text.strip().toLowerCase(Locale.ROOT);
	}
}
