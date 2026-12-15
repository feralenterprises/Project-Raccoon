package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.playtest.r02.combat.BurrowCombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.*;
import com.feralenterprises.raccoon.playtest.r02.shared.OutfitPreferences;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import javax.swing.SwingUtilities;

/** Run without arguments. Launches a second JVM over disposable test records only. */
public final class OutfitterRecovery {
	static final String A = "live-000000000001", B = "live-000000000002";
	static FixtureSnapshot account(String id) { return FixtureSnapshot.builder(AccountScope.of(id, 1)).build(); }

	static class Storage implements BurrowCombatAdvisor.LoadoutFiles {
		final Path dir;
		volatile String current = A;
		boolean conflict;
		Storage(Path dir) { this.dir = dir; }
		public String read(String file) throws IOException {
			Path path = dir.resolve(file);
			return Files.exists(path) ? Files.readString(path) : null;
		}
		public void replace(String f, String v) { throw new AssertionError("unguarded write"); }
		public void compareAndReplace(String file, String expected, String value, BooleanSupplier valid) throws IOException {
			if (conflict || !valid.getAsBoolean() || !Objects.equals(expected, read(file))) throw new IOException("stale");
			Files.writeString(dir.resolve(file), value);
		}
		public BooleanSupplier binding(String account) { return () -> account.equals(current); }
		public void capture(String key, String boss, String style, Consumer<Loadout> done) {
			done.accept(key.equals(current) ? setup(boss) : null);
		}
	}
	static Loadout setup(String boss) {
		List<Cell> gear = new ArrayList<>(), bag = new ArrayList<>();
		for (int i = 0; i < 11; i++) gear.add(new Cell(Cell.Kind.OWNED, 100+i, i+1, 100+i, "Gear", ""));
		Cell empty = new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", "");
		for (int i = 0; i < 28; i++) bag.add(i == 2 || i == 9 ? new Cell(Cell.Kind.OWNED,385,1,385,"Shark","") : empty);
		bag.set(27,new Cell(Cell.Kind.OWNED,386,300,386,"Noted","",Cell.Warning.NONE,385));
		return new Loadout("", "", boss, "magic", gear, bag);
	}
	static <T> T await(Consumer<Consumer<T>> action) throws Exception {
		CompletableFuture<T> f = new CompletableFuture<>();
		SwingUtilities.invokeAndWait(() -> action.accept(f::complete));
		return f.get(15, TimeUnit.SECONDS);
	}
	static void check(boolean pass) { if (!pass) throw new AssertionError(); }
	static void compare(List<Cell> expected, List<Cell> actual) {
		check(expected.size() == actual.size());
		for (int i=0;i<expected.size();i++) {
			Cell a = expected.get(i), b = actual.get(i);
			check(a.itemId == b.itemId && a.bankItemId == b.bankItemId && a.quantity == b.quantity && a.kind == b.kind);
		}
	}
	public static void main(String[] args) throws Exception {
		Path dir = args.length == 0 ? Files.createTempDirectory("outfit-") : Path.of(args[0]);
		Storage store = new Storage(dir);
		BurrowCombatAdvisor advisor = BurrowCombatAdvisor.usingFiles((k,v) -> {}, store);
		FixtureSnapshot a = account(A), b = account(B);
		try {
			Loadouts initial = await(done -> advisor.loadouts(a, done));
			if (args.length == 0) {
				check(initial.readable && initial.all.isEmpty());
				Loadout input = await(done -> advisor.captureLoadout(a, "Zulrah", "magic", done));
				Loadouts created = await(done -> advisor.editLoadout(a,initial,Edit.SAVE,null,input,null,()->true,done));
				check(created.changed);
				Loadouts other = await(done -> advisor.saveLoadout(a,setup("Vorkath"),done));
				check(other.changed && other.all.size()==2);
				Loadouts stale = await(done -> advisor.editLoadout(a,created,Edit.DELETE,created.all.get(0),null,null,()->true,done));
				check(!stale.changed);
				Loadouts retired = await(done -> advisor.editLoadout(a,other,Edit.DELETE,other.all.get(0),null,null,()->false,done));
				check(!retired.changed);
				store.conflict = true;
				Loadouts conflict = await(done -> advisor.saveLoadout(a,input,done));
				check(!conflict.changed);
				store.conflict = false;
				store.current = B;
				Loadouts blocked = await(done -> advisor.saveLoadout(a,input,done));
				check(!blocked.changed);
				Loadouts clean = await(done -> advisor.loadouts(b,done));
				check(clean.readable && clean.all.isEmpty());
				Map<String,String> prefs = new HashMap<>();
				OutfitPreferences p = new OutfitPreferences(prefs::get,prefs::put);
				check(!p.wikiEnabled(a.scope()));
				p.setWikiEnabled(a.scope(),true);
				p.remember(a.scope(),"zulrah");
				OutfitPreferences reopened = new OutfitPreferences(prefs::get,prefs::put);
				check(reopened.wikiEnabled(a.scope()) && !reopened.wikiEnabled(b.scope()));
				check("zulrah".equals(reopened.restoreOrChoose(a.scope(), List.of("zulrah"),List.of("vorkath"),n->0)));
				check(OutfitPanel.sourcesFor(false,false,true).equals(List.of(OutfitPanel.Source.BANK,OutfitPanel.Source.CUSTOM)));
				check(!OutfitPanel.sourcesFor(false,true,true).contains(OutfitPanel.Source.WIKI));
				check(OutfitPanel.sourcesFor(true,false,true).contains(OutfitPanel.Source.WIKI));
			} else {
				check(initial.all.size()==2 && initial.all.get(1).encounter.equals("Vorkath"));
				Loadout saved = initial.all.get(0);
				check(saved.encounter.equals("Zulrah") && saved.style.equals("magic"));
				compare(setup("Zulrah").gear,saved.gear);
				compare(setup("Zulrah").inventory,saved.inventory);
				check(OutfitPanel.slots(saved.inventory,28).get(27).quantity == 300);
				Loadouts renamed = await(done -> advisor.editLoadout(a,initial,Edit.RENAME,saved,null,"My kit",()->true,done));
				check(renamed.changed && renamed.all.get(0).name.equals("My kit"));
				Loadout emptyBag = new Loadout("","","Zulrah","magic",saved.gear,Collections.nCopies(28,saved.inventory.get(0)));
				Loadouts updated = await(done -> advisor.editLoadout(a,renamed,Edit.OVERWRITE,renamed.all.get(0),emptyBag,null,()->true,done));
				check(updated.changed && updated.all.get(0).id.equals(saved.id));
				compare(emptyBag.inventory,updated.all.get(0).inventory);
				compare(saved.inventory,updated.all.get(1).inventory);
			}
		} finally { advisor.close(); }
		if (args.length == 0) {
			Process child = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
				"-cp", System.getProperty("java.class.path"), OutfitterRecovery.class.getName(), dir.toString()).inheritIO().start();
			check(child.waitFor(30,TimeUnit.SECONDS) && child.exitValue()==0);
			try (var paths = Files.list(dir)) { for (Path p : (Iterable<Path>)paths::iterator) Files.delete(p); }
			Files.delete(dir);
			System.out.println("PASS Outfitter capture adapter, guarded store, account isolation, source preferences and JVM restart");
		}
	}
}
