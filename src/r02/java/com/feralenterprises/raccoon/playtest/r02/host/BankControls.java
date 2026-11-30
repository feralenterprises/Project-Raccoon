package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation;
import java.util.Objects;
import java.util.function.Consumer;

/** BIB-001.4 red baseline: the bank controls' API with no behavior yet (nothing is shown or opened). */
public final class BankControls {
	public enum Button { OUTFIT, PRE_POT }

	public interface Native {
		boolean bankOpen();
		String account();
		boolean bankTagsAvailable();
		void showButtons(Label outfit, Label prePot, Consumer<Button> press);
		boolean openView(String name, int[] itemIds);
		boolean viewShown(String name);
		void closeView(String name);
	}

	public static final class Label {
		public final String text, tooltip;
		public final boolean enabled, open;

		Label(String text, String tooltip, boolean enabled, boolean open) {
			this.text = text; this.tooltip = tooltip; this.enabled = enabled; this.open = open;
		}
	}

	public BankControls(BankPreparation.Board board, Native host, Consumer<String> record) {
		Objects.requireNonNull(board);
		Objects.requireNonNull(host);
	}

	public void refresh() { }

	public void stop() { }
}
