package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.host.BankCapture;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.WorldType;
import net.runelite.api.widgets.Widget;

/**
 * The Best in Bank tab installs a plan only when the open bank equals the accepted capture. Both production reads must
 * agree on a bank that holds placeholders, fillers, split stacks and empty slots. All items are synthetic.
 */
public final class BankTabStockParityTest {
	private static final int SWORD = 4151, PLACEHOLDER = 14032, POTION = 2434;
	private static final Item[] SLOTS = {new Item(SWORD, 1), new Item(PLACEHOLDER, 1), new Item(BankCapture.FILLER, 1),
		new Item(POTION, 3), new Item(POTION, 4), new Item(-1, 0), null};

	public static void main(String[] args) throws Exception {
		Client client = client(SLOTS);
		Map<Integer, Long> open = new R02BankNative(client, null, message -> { }).bankItems();
		BankCapture capture = new BankCapture();
		for (int tick = 1; tick <= 8 && capture.awaitingWitness(); tick++)
			capture.offer(new BankCapture.Raw(true, true, true, false, 1, 1,
				AccountReads.bankSlots(SLOTS, client::getItemDefinition), SLOTS.length), tick, Instant.EPOCH);
		check(capture.accepted() != null, "the bank read was accepted");
		check(capture.accepted().items.equals(open), "accepted " + capture.accepted().items + " but the open bank reads " + open);
		check(open.equals(Map.of(SWORD, 1L, POTION, 7L)), "physical stock only: " + open);
		check(BankCapture.usable(List.of()).isEmpty(), "empty bank");
		installs(client, capture.accepted());
		System.out.println("BankTabStockParityTest passed");
	}

	/** The real tab decision, from the opening to the installed plan. */
	private static void installs(Client client, BankCapture.Accepted accepted) throws Exception {
		AccountScope scope = AccountScope.of(LiveObservation.accountKey(accepted.account), 1);
		Cell empty = new Cell(Cell.Kind.EMPTY, 0, 0, 0, "", "");
		List<Cell> gear = new ArrayList<>(Collections.nCopies(11, empty));
		gear.set(3, new Cell(Cell.Kind.OWNED, SWORD, 1, SWORD, "Synthetic sword", ""));
		BankPreparation plan = BankPreparation.of(scope.account(), 1, true, "Synthetic · Best in Bank", gear,
			new ArrayList<>(Collections.nCopies(28, empty)), null);
		BankPreparation.Live board = new BankPreparation.Live();
		BankCapture.Accepted[] latest = {null};
		R02SavedBankTabs tabs = new R02SavedBankTabs(new R02BankNative(client, null, message -> { }), board, stock -> null,
			(names, answer) -> { }, () -> { }, message -> { }, () -> 1L, () -> latest[0], () -> { });
		field("account").set(tabs, scope.account());
		Method refresh = R02SavedBankTabs.class.getDeclaredMethod("refreshMembers");
		refresh.setAccessible(true);
		for (String encounter : List.of("zulrah", "vorkath", "barrows")) {
			board.bestInBank(BankPreparation.State.READY, new BankPreparation.PlanInput(scope, 1, encounter.hashCode(),
				encounter + "|melee|dps|0", List.of(), accepted.at, true, encounter), plan);
			latest[0] = null;
			refresh.invoke(tabs);
			check(field("preparation").get(tabs) == null, encounter + ": nothing is installed before this opening is read");
			latest[0] = accepted;
			refresh.invoke(tabs);
			check(field("preparation").get(tabs) == plan, encounter + ": the plan is installed in a bank that holds placeholders");
		}
	}

	private static Field field(String name) throws Exception {
		Field field = R02SavedBankTabs.class.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	private static Client client(Item[] slots) {
		ItemContainer container = proxy(ItemContainer.class, Map.of("getItems", slots));
		Widget shown = proxy(Widget.class, Map.of("isHidden", false));
		return (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[] {Client.class}, (p, method, a) -> {
			switch (method.getName()) {
				case "getGameState": return GameState.LOGGED_IN;
				case "getWidget": return Integer.valueOf(R02BankNative.BANKPIN_UNIVERSE).equals(a[0]) ? null : shown;
				case "getItemContainer": return container;
				case "getWorldType": return EnumSet.of(WorldType.MEMBERS);
				case "getItemDefinition": return proxy(ItemComposition.class,
					Map.of("getPlaceholderTemplateId", Integer.valueOf(PLACEHOLDER).equals(a[0]) ? 14401 : -1));
				default: throw new AssertionError("unexpected client call " + method.getName());
			}
		});
	}

	private static <T> T proxy(Class<T> type, Map<String, Object> answers) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, method, a) -> {
			if (!answers.containsKey(method.getName())) throw new AssertionError("unexpected " + type.getSimpleName() + "." + method.getName());
			return answers.get(method.getName());
		}));
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}
}
