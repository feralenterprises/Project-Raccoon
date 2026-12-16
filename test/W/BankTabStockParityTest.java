package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.host.BankCapture;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.widgets.Widget;

/**
 * The Best in Bank tab installs a plan only when the open bank equals the accepted capture. Both production reads must
 * agree on a bank that holds placeholders, fillers, split stacks and empty slots. All items are synthetic.
 */
public final class BankTabStockParityTest {
	private static final int SWORD = 4151, PLACEHOLDER = 14032, POTION = 2434;
	private static final Item[] SLOTS = {new Item(SWORD, 1), new Item(PLACEHOLDER, 1), new Item(BankCapture.FILLER, 1),
		new Item(POTION, 3), new Item(POTION, 4), new Item(-1, 0), null};

	public static void main(String[] args) {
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
		System.out.println("BankTabStockParityTest passed");
	}

	private static Client client(Item[] slots) {
		ItemContainer container = proxy(ItemContainer.class, Map.of("getItems", slots));
		Widget shown = proxy(Widget.class, Map.of("isHidden", false));
		return (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[] {Client.class}, (p, method, a) -> {
			switch (method.getName()) {
				case "getGameState": return GameState.LOGGED_IN;
				case "getWidget": return Integer.valueOf(R02BankNative.BANKPIN_UNIVERSE).equals(a[0]) ? null : shown;
				case "getItemContainer": return container;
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
