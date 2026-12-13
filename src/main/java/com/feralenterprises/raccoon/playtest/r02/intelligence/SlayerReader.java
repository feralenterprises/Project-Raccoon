package com.feralenterprises.raccoon.playtest.r02.intelligence;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.gameval.DBTableID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;

/** Burrow's database-backed task resolution with the pinned SlayerPlugin's count modifier. */
final class SlayerReader {
	private static final int BOSS_TARGET = 98;
	static final Set<String> ASSIGNMENT_FIELDS = Set.of("target", "master", "area", "original");

	private SlayerReader() { }

	static void read(Client client, Map<String, Object> rows, Set<String> unread) {
		int remaining = client.getVarpValue(VarPlayerID.SLAYER_COUNT);
		if (remaining < 0) {
			unread.addAll(ASSIGNMENT_FIELDS);
			unread.addAll(Set.of("active", "remaining"));
			return;
		}
		rows.put("active", remaining != 0);
		rows.put("remaining", remaining);
		if (remaining == 0) {
			// Any previously named assignment has ended. Its earlier evidence is historical.
			unread.addAll(ASSIGNMENT_FIELDS);
			return;
		}
		try {
			int target = client.getVarpValue(VarPlayerID.SLAYER_TARGET);
			Integer taskRow = target == BOSS_TARGET ? bossRow(client) :
				uniqueRow(client, DBTableID.SlayerTask.ID, DBTableID.SlayerTask.COL_ID, target);
			String name = taskRow == null ? null : name(client, taskRow, DBTableID.SlayerTask.COL_NAME_UPPERCASE);
			if (name != null) rows.put("target", name);
		} catch (RuntimeException unreadable) {
			// Other fields can still be observed.
		}
		try {
			int area = client.getVarpValue(VarPlayerID.SLAYER_AREA);
			if (area == 0) rows.put("area", "");
			if (area > 0) {
				Integer row = uniqueRow(client, DBTableID.SlayerArea.ID, DBTableID.SlayerArea.COL_AREA_ID, area);
				String name = row == null ? null : name(client, row, DBTableID.SlayerArea.COL_AREA_NAME_IN_HELPER);
				if (name != null) rows.put("area", name);
			}
		} catch (RuntimeException unreadable) {
			// The area remains unread.
		}
		try {
			int master = client.getVarbitValue(VarbitID.SLAYER_MASTER);
			if (master >= 0) rows.put("master", master);
			long original = client.getVarpValue(VarPlayerID.SLAYER_COUNT_ORIGINAL);
			if (original > 0 && client.getVarbitValue(VarbitID.SLAYER_MODIFIER_ID) == 2) {
				int modifier = client.getVarbitValue(VarbitID.SLAYER_MODIFIER_VALUE);
				int sign = client.getVarbitValue(VarbitID.SLAYER_MODIFIER_NEGATIVE);
				original = modifier >= 0 && (sign == 0 || sign == 1) ? original + (sign == 1 ? -modifier : modifier) : -1;
			}
			if (original >= remaining && original <= Integer.MAX_VALUE) rows.put("original", (int) original);
		} catch (RuntimeException unreadable) {
			// The available assignment facts still belong to this tick.
		}
		for (String field : ASSIGNMENT_FIELDS) if (!rows.containsKey(field)) unread.add(field);
	}

	private static Integer uniqueRow(Client client, int table, int column, int value) {
		if (value < 0) return null;
		List<Integer> rows = client.getDBRowsByValue(table, column, 0, value);
		return rows != null && rows.size() == 1 ? rows.get(0) : null;
	}

	private static Integer bossRow(Client client) {
		int boss = client.getVarbitValue(VarbitID.SLAYER_TARGET_BOSSID);
		Integer row = uniqueRow(client, DBTableID.SlayerTaskSublist.ID, DBTableID.SlayerTaskSublist.COL_TASK_SUBTABLE_ID, boss);
		if (row == null) return null;
		Object[] field = client.getDBTableField(row, DBTableID.SlayerTaskSublist.COL_TASK, 0);
		return field != null && field.length == 1 && field[0] instanceof Integer ? (Integer) field[0] : null;
	}

	private static String name(Client client, int row, int column) {
		Object[] field = client.getDBTableField(row, column, 0);
		if (field == null || field.length != 1 || !(field[0] instanceof String)) return null;
		String name = ((String) field[0]).strip();
		return name.isEmpty() || name.length() > 120 ? null : name;
	}
}
