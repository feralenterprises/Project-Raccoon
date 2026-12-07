package com.feralenterprises.raccoon.ui.shell;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** UI-only order for the visible destinations in one shell. */
final class SidebarOrder {
	enum Change { CHANGED, UNCHANGED, SAVE_FAILED }

	private static final int MAX_VALUE_LENGTH = 1024;
	private final List<String> defaults;
	private final Set<String> visible;
	private List<String> ids;
	private Consumer<String> write = value -> { }; // No profile bound. Edits last for this shell.

	SidebarOrder(List<String> defaults) {
		this.defaults = List.copyOf(defaults);
		visible = Set.copyOf(defaults);
		ids = this.defaults;
	}

	List<String> ids() { return ids; }
	boolean isDefault() { return ids.equals(defaults); }

	void bind(Supplier<String> read, Consumer<String> write) {
		Objects.requireNonNull(read);
		this.write = Objects.requireNonNull(write);
		String saved;
		try { saved = read.get(); }
		catch (RuntimeException unavailable) { saved = null; }
		ids = normalize(saved);
	}

	private List<String> normalize(String saved) {
		if (saved == null || saved.length() > MAX_VALUE_LENGTH) return defaults;
		Set<String> normalized = new LinkedHashSet<>();
		for (String id : saved.split(",")) {
			String key = id.strip();
			if (visible.contains(key)) normalized.add(key);
		}
		normalized.addAll(defaults);
		return List.copyOf(normalized);
	}

	boolean canMove(String id, int offset) {
		int from = ids.indexOf(id);
		return (offset == -1 || offset == 1) && from >= 0 && from + offset >= 0 && from + offset < ids.size();
	}

	Change move(String id, int offset) {
		if (!canMove(id, offset)) return Change.UNCHANGED;
		return moveTo(id, ids.indexOf(id) + offset);
	}

	Change moveTo(String id, int index) {
		int from = ids.indexOf(id);
		if (from < 0 || index < 0 || index >= ids.size() || from == index) return Change.UNCHANGED;
		List<String> next = new ArrayList<>(ids);
		next.add(index, next.remove(from));
		return change(List.copyOf(next));
	}

	Change reset() { return isDefault() ? Change.UNCHANGED : change(defaults); }

	private Change change(List<String> next) {
		try { write.accept(String.join(",", next)); }
		catch (RuntimeException unavailable) { return Change.SAVE_FAILED; }
		ids = next;
		return Change.CHANGED;
	}
}
