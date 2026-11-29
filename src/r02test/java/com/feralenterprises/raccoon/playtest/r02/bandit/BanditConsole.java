package com.feralenterprises.raccoon.playtest.r02.bandit;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.ItemDef;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.LaneInputs;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.PathfinderData;
import com.feralenterprises.raccoon.playtest.r02.panel.xpstash.BanditXp;
import com.feralenterprises.raccoon.playtest.r02.panel.xpstash.XpData;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/** Offline dialogue harness. Demo fixtures and the supplied archive never enter a real account. */
public final class BanditConsole {
	private BanditConsole() { }

	public static void main(String[] args) throws IOException {
		if (args.length != 1) throw new IllegalArgumentException("Supply the verified R02 Lane Inputs ZIP.");
		BanditKnowledge knowledge = load(Path.of(args[0]));
		FixtureSnapshot account = TestFixtures.demoA(1, 1);
		Bandit bandit = new Bandit(knowledge, account.scope(), account.generation());
		Map<String, Bandit.Memory> memories = new LinkedHashMap<>();
		System.out.println("Bandit · simulated accounts · /account A, /account B, /quit");
		System.out.println("Try ‘Can I train Firemaking with my bank?’, ‘Am I ready for Vorkath?’ or ‘My goal is Bowfa’.");
		BufferedReader input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
		String question;
		while ((question = input.readLine()) != null) {
			String command = question.strip();
			if (command.equals("/quit")) return;
			if (command.equalsIgnoreCase("/account A") || command.equalsIgnoreCase("/account B")) {
				memories.put(account.scope().account(), bandit.memory());
				account = command.endsWith("A") || command.endsWith("a") ? TestFixtures.demoA(1, 1) : TestFixtures.demoB(1, 1);
				bandit = new Bandit(knowledge, account.scope(), account.generation());
				bandit.restore(memories.get(account.scope().account()));
				System.out.println("Using " + account.scope().label() + ".");
			} else {
				System.out.println("Bandit: " + bandit.answer(account, question));
			}
		}
	}

	static BanditKnowledge load(Path archive) throws IOException {
		var pathfinder = LaneInputs.open(archive);
		var xp = com.feralenterprises.raccoon.playtest.r02.panel.bank.LaneInputs.open(archive);
		Map<String, String> pets = new TreeMap<>();
		for (String line : pathfinder.text("E/pet-catalogue.tsv").split("\\R")) {
			if (line.isBlank() || line.startsWith("#") || line.startsWith("version\t")) continue;
			String[] fields = line.split("\\t", -1);
			pets.put(fields[0], fields[1]);
		}
		Registry base = TestFixtures.registry();
		Map<Integer, ItemDef> items = new TreeMap<>();
		base.items().forEach(item -> items.put(item.id(), item));
		var names = (Map<?, ?>) pathfinder.json("shared/item-names.json");
		names.forEach((id, name) -> {
			int number = Integer.parseInt(id.toString());
			items.putIfAbsent(number, new ItemDef(number, name.toString(), ItemDef.Tradeability.UNKNOWN, "Unclassified", null));
		});
		return new BanditKnowledge(new Registry(items.values(), base.encounters()),
			PathfinderData.load(pathfinder), CombatCatalog.load(archive), new BanditXp(XpData.load(xp)), pets);
	}
}
