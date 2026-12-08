	private static void perfSample(String name, SavedFixture f, int n, Runnable update) {
		com.sun.management.ThreadMXBean thread = (com.sun.management.ThreadMXBean)
			java.lang.management.ManagementFactory.getThreadMXBean();
		long id = Thread.currentThread().getId();
		int reads = f.profiles.perfReads, writes = f.profiles.perfWrites, widgets = f.client.perfWidgets;
		int shelves = f.shelfReads, draws = f.plugin.redraws;
		long allocation = thread.getThreadAllocatedBytes(id), start = System.nanoTime();
		for (int i = 0; i < n; i++) {
			f.tick++;
			update.run();
			f.writer.refresh(true);
		}
		System.out.printf("%s n=%d wall_ms=%.2f bytes_op=%.1f config_reads=%d config_mutations=%d widgets=%d shelves=%d redraws=%d%n",
			name, n, (System.nanoTime() - start) / 1e6, (thread.getThreadAllocatedBytes(id) - allocation) / (double) n,
			f.profiles.perfReads - reads, f.profiles.perfWrites - writes, f.client.perfWidgets - widgets,
			f.shelfReads - shelves, f.plugin.redraws - draws);
	}

	public static void main(String[] args) {
		int[] assertions = {0};
		run((name, ok) -> {
			if (!ok) throw new AssertionError(name);
			assertions[0]++;
		});
		System.out.println("Bank lifecycle fixture assertions=" + assertions[0]);
		SavedFixture f = new SavedFixture();
		f.items(3);
		f.board.savedSetup(f.preparation(42, null, "Zulrah", 4151));
		f.open();
		f.plugin.openBankTag("pre-pot", 1);
		if (!f.list().contains("pre-pot") || f.shelfReads == 0) throw new AssertionError("rail not mounted");
		perfSample("warmup", f, 500, () -> {});
		perfSample("stable", f, 1000, () -> {});
		perfSample("equivalent-preparation", f, 1000, () -> f.board.savedSetup(f.preparation(42, null, "Zulrah", 4151)));
		f.items(4);
		perfSample("one-quantity-change", f, 1, () -> {});
		f.client.widgets.remove(R02BankNative.BANK_UNIVERSE);
		perfSample("closed", f, 1000, () -> {});
	}
