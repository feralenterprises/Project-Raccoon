package com.feralenterprises.raccoon.playtest.r02.itemicon;

import com.feralenterprises.raccoon.playtest.r02.runelite.RuneLiteItemIcons;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.lang.reflect.Proxy;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.SpritePixels;

public final class ItemIconCacheTests {
	private static int checks;

	public static void main(String[] args) throws Exception {
		Path directory = Files.createTempDirectory("raccoon-item-icons");
		try {
			priorityAndDeduplication();
			switchAndRetry();
			restartAndScale(directory.resolve("bank.bin"));
			invalidation(directory.resolve("invalidate.bin"));
			storeCapacity(directory.resolve("capacity.bin"));
			nativeAdapter();
		} finally {
			try (java.util.stream.Stream<Path> paths = Files.walk(directory)) {
				for (Path path : paths.sorted(Comparator.reverseOrder()).collect(Collectors.toList())) Files.delete(path);
			}
		}
		System.out.printf("ItemIconCacheTests: %d checks passed%n", checks);
	}

	private static void priorityAndDeduplication() throws Exception {
		AtomicLong clock = new AtomicLong();
		List<Integer> reads = new ArrayList<>();
		AtomicInteger repaints = new AtomicInteger();
		try (ItemIconCache cache = new ItemIconCache(null, 1, id -> {
			reads.add(id);
			return sprite(id);
		}, () -> {
			if (SwingUtilities.isEventDispatchThread()) repaints.incrementAndGet();
		}, clock::get)) {
			cache.warmBank(Arrays.asList(1, 2, 3, 3, null, -1));
			ExecutorService callers = Executors.newFixedThreadPool(8);
			try {
				for (int i = 0; i < 48; i++) callers.submit(() -> cache.getOrRequest(2));
			} finally {
				callers.shutdown();
			}
			check(callers.awaitTermination(5, TimeUnit.SECONDS), "concurrent request callers finish");
			waitFor(() -> {
				cache.onClientTick();
				return !reads.isEmpty() && cache.getOrRequest(2) != null;
			}, "visible sprite eventually ready");
			check(reads.equals(Collections.singletonList(2)), "visible sprite wins over bank prefetch and concurrent callers coalesce");
			for (int i = 0; i < 30; i++) cache.onClientTick();
			check(reads.size() == 1, "no additional sprite render inside 100 ms");
			drive(cache, clock, () -> reads.size() == 3);
			check(reads.containsAll(Arrays.asList(1, 2, 3)), "bank warms without visible requests");
			waitFor(() -> cache.getOrRequest(3) != null && repaints.get() > 0, "EDT sees completed visible sprite");
			for (int i = 0; i < 100; i++) {
				if (cache.getOrRequest(2) == null) throw new AssertionError("repeated visible cache hit");
				cache.onClientTick();
			}
			check(reads.size() == 3, "repeated memory hits never re-render");
		}
	}

	private static void switchAndRetry() throws Exception {
		AtomicLong clock = new AtomicLong();
		List<Integer> calls = new ArrayList<>();
		try (ItemIconCache cache = new ItemIconCache(null, 1, id -> {
			calls.add(id);
			return id == 7 && Collections.frequency(calls, id) == 1 ? null : sprite(id);
		}, () -> { }, clock::get)) {
			cache.warmBank(Collections.singletonList(8));
			cache.getOrRequest(6);
			cache.clearVisibleDemand();
			drive(cache, clock, () -> calls.size() == 1);
			check(calls.equals(Collections.singletonList(8)), "viewport change drops obsolete visible demand and preserves bank prefetch");
			cache.warmBank(Collections.singletonList(11));
			cache.getOrRequest(9);
			cache.clearDemand();
			cache.warmBank(Collections.singletonList(10));
			drive(cache, clock, () -> calls.size() == 2);
			check(calls.equals(Arrays.asList(8, 10)), "account change drops queued and staged old-account IDs");
			cache.getOrRequest(7);
			drive(cache, clock, () -> calls.size() == 3);
			for (int i = 0; i < 20; i++) {
				cache.getOrRequest(7);
				cache.onClientTick();
			}
			check(calls.size() == 3, "transient native misses have a cooldown");
			clock.addAndGet(ItemIconCache.RETRY_INTERVAL);
			cache.getOrRequest(7);
			drive(cache, clock, () -> cache.getOrRequest(7) != null);
			check(Collections.frequency(calls, 7) == 2, "new demand retries a transient miss after the cooldown");
		}
	}

	private static void restartAndScale(Path file) throws Exception {
		final int count = 1400;
		List<Integer> ids = IntStream.range(0, count).boxed().collect(Collectors.toList());
		List<Long> ticks = new ArrayList<>();
		AtomicInteger nativeCalls = new AtomicInteger();
		AtomicLong clock = new AtomicLong();
		long start = System.nanoTime();
		try (ItemIconCache cold = new ItemIconCache(file, 1, id -> {
			nativeCalls.incrementAndGet();
			return sprite(id);
		}, () -> { }, clock::get)) {
			cold.warmBank(ids);
			waitFor(() -> {
				clock.addAndGet(ItemIconCache.RENDER_INTERVAL);
				long tickStart = System.nanoTime();
				cold.onClientTick();
				ticks.add(System.nanoTime() - tickStart);
				return nativeCalls.get() == count;
			}, "1,400-item bank warms without opening a panel");
			waitFor(() -> cold.getOrRequest(count - 1) != null, "last sprite published");
			cold.warmBank(ids);
			for (int id : ids) {
				if (cold.getOrRequest(id) == null) throw new AssertionError("1400-item memory hit missing for " + id);
			}
			check(nativeCalls.get() == count, "one native render for each unique ID in a large bank");
			long coldMillis = millisSince(start);
			Collections.sort(ticks);
			System.out.printf("Large bank cold: %d ms accelerated, %d renders, tick p99 %.3f ms, max %.3f ms%n",
				coldMillis, nativeCalls.get(), ticks.get(ticks.size() * 99 / 100) / 1e6, ticks.get(ticks.size() - 1) / 1e6);
		}
		waitForStore(file, 1);
		start = System.nanoTime();
		try (ItemIconCache restarted = new ItemIconCache(file, 1, id -> {
			nativeCalls.incrementAndGet();
			return sprite(id);
		}, () -> { })) {
			restarted.warmBank(ids);
			for (int id : ids) waitFor(() -> restarted.getOrRequest(id) != null, "disk hit for " + id);
			check(nativeCalls.get() == count, "full restart uses disk for all 1,400 sprites with no client ticks");
			BufferedImage image = restarted.getOrRequest(0);
			check(image.getRGB(4, 5) == color(0) && image.getRGB(0, 0) == 0, "ARGB and item ID zero survive a disk round trip");
			System.out.printf("Large bank restart: %d ms, 0 renders, %,d bytes on disk%n", millisSince(start), Files.size(file));
			List<Integer> updated = new ArrayList<>(ids);
			updated.add(count);
			restarted.warmBank(updated);
			waitFor(() -> {
				restarted.onClientTick();
				return nativeCalls.get() > count;
			}, "new bank ID warms independently of panel requests");
			check(restarted.getOrRequest(count) != null && nativeCalls.get() == count + 1,
				"quantity-independent membership update renders only the new bank ID");
		}
		waitForStore(file, 1);
	}

	private static void invalidation(Path file) throws Exception {
		try (ItemIconStore store = new ItemIconStore(file, 1)) {
			store.write(17, sprite(17));
		}
		try (RandomAccessFile disk = new RandomAccessFile(file.toFile(), "rw")) {
			disk.seek(20);
			disk.writeInt(12345);
		}
		AtomicInteger nativeCalls = new AtomicInteger();
		AtomicLong clock = new AtomicLong();
		for (int revision = 1; revision <= 2; revision++) {
			try (ItemIconCache cache = new ItemIconCache(file, revision, id -> {
				nativeCalls.incrementAndGet();
				return sprite(id);
			}, () -> { }, clock::get)) {
				drive(cache, clock, () -> cache.getOrRequest(17) != null);
				check(nativeCalls.get() == revision, revision == 1 ? "checksum mismatch regenerates only the damaged sprite"
					: "a game revision change invalidates prior sprites");
			}
			waitForStore(file, revision);
		}
		try (ItemIconStore store = new ItemIconStore(file, 2);
			ItemIconCache second = new ItemIconCache(file, 2, ItemIconCacheTests::sprite, () -> { }, clock::get)) {
			drive(second, clock, () -> second.getOrRequest(18) != null);
			check(store.read(18) == null, "overlapping client uses memory without altering the locked file");
		}
		Path invalidPath = file.resolve("cannot-create-under-a-file");
		try (ItemIconCache cache = new ItemIconCache(invalidPath, 1, ItemIconCacheTests::sprite, () -> { }, clock::get)) {
			drive(cache, clock, () -> cache.getOrRequest(18) != null);
			check(cache.getOrRequest(18) != null, "unwritable storage preserves memory caching");
		}
	}

	private static void storeCapacity(Path file) throws Exception {
		final int count = ItemIconStore.CAPACITY + 9;
		try (ItemIconStore store = new ItemIconStore(file, 1)) {
			for (int id = 0; id < count; id++) store.write(id, sprite(id));
			check(Files.size(file) == ItemIconStore.MAX_BYTES, "disk length stays bounded after wrap");
			check(store.read(0) == null && store.read(count - 1) != null, "new disk sprites evict the oldest slots");
		}
		AtomicInteger nativeCalls = new AtomicInteger();
		AtomicLong clock = new AtomicLong();
		try (ItemIconCache cache = new ItemIconCache(file, 1, id -> {
			nativeCalls.incrementAndGet();
			return sprite(id);
		}, () -> { }, clock::get)) {
			for (int id = 9; id < count; id++) {
				int itemId = id;
				waitFor(() -> cache.getOrRequest(itemId) != null, "disk sprite " + id);
			}
			check(cache.getOrRequest(9) == null, "memory capacity evicts least recently used sprites");
			waitFor(() -> cache.getOrRequest(9) != null, "memory eviction falls back to disk");
			check(nativeCalls.get() == 0, "memory eviction needs no game-thread work for a retained disk sprite");
		}
		waitForStore(file, 1);
	}

	private static void nativeAdapter() throws Exception {
		AtomicReference<Thread> clientThread = new AtomicReference<>();
		AtomicReference<GameState> state = new AtomicReference<>(GameState.LOADING);
		AtomicReference<Object[]> arguments = new AtomicReference<>();
		CountDownLatch releaseSprite = new CountDownLatch(1);
		CountDownLatch enteredSprite = new CountDownLatch(1);
		AtomicReference<Throwable> failure = new AtomicReference<>();
		Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[] {Client.class},
			(proxy, method, args) -> {
				switch (method.getName()) {
					case "isClientThread": return Thread.currentThread() == clientThread.get();
					case "getGameState": return state.get();
					case "createItemSprite":
						arguments.set(args);
						enteredSprite.countDown();
						if (!releaseSprite.await(3, TimeUnit.SECONDS)) throw new AssertionError("fake sprite timed out");
						return (SpritePixels) image -> image.setRGB(4, 5, color(17));
					default: throw new AssertionError(method);
				}
			});
		try (RuneLiteItemIcons icons = new RuneLiteItemIcons(client, null, 1, () -> { })) {
			icons.cache().getOrRequest(17);
			clientThread.set(Thread.currentThread());
			for (int i = 0; i < 10; i++) {
				icons.onClientTick();
				Thread.sleep(1);
			}
			check(arguments.get() == null, "native work paused in the LOADING state");
			state.set(GameState.LOGGED_IN);
			SwingUtilities.invokeAndWait(icons::onClientTick);
			check(arguments.get() == null, "adapter rejects EDT native work even when logged in");
			Thread thread = new Thread(() -> {
				try {
					waitFor(() -> {
						icons.onClientTick();
						return arguments.get() != null;
					}, "test native render");
				} catch (Throwable t) {
					failure.set(t);
				}
			}, "test-client-thread");
			clientThread.set(thread);
			thread.start();
			try {
				check(enteredSprite.await(3, TimeUnit.SECONDS), "sprite started on client thread");
				long start = System.nanoTime();
				CountDownLatch heartbeat = new CountDownLatch(1);
				SwingUtilities.invokeLater(() -> {
					icons.cache().getOrRequest(17);
					icons.cache().getOrRequest(18);
					heartbeat.countDown();
				});
				check(heartbeat.await(1, TimeUnit.SECONDS), "EDT lookup stays responsive while a fake native sprite blocks");
				System.out.printf("EDT heartbeat during deliberately stalled fake sprite: %.3f ms%n", (System.nanoTime() - start) / 1e6);
			} finally {
				releaseSprite.countDown();
				thread.join(4000);
			}
			if (failure.get() != null) throw new AssertionError(failure.get());
			check(Arrays.equals(arguments.get(), new Object[] {17, 1, 1, 3153952, 0, false, 512}),
				"native adapter issues the exact pinned ItemManager base sprite arguments");
			waitFor(() -> icons.cache().getOrRequest(17) != null, "native pixels complete");
			check(icons.cache().getOrRequest(17).getRGB(4, 5) == color(17), "native adapter uses sprite pixels");
		}
	}

	private static long millisSince(long start) {
		return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
	}

	private static int color(int id) {
		return 0x80120000 | id;
	}

	private static BufferedImage sprite(int id) {
		BufferedImage image = new BufferedImage(ItemIconStore.WIDTH, ItemIconStore.HEIGHT, BufferedImage.TYPE_INT_ARGB);
		image.setRGB(4, 5, color(id));
		return image;
	}

	private static void drive(ItemIconCache cache, AtomicLong clock, BooleanSupplier done) throws InterruptedException {
		waitFor(() -> {
			clock.addAndGet(ItemIconCache.RENDER_INTERVAL);
			cache.onClientTick();
			return done.getAsBoolean();
		}, "client-tick progression");
	}

	private static void waitFor(BooleanSupplier done, String failure) throws InterruptedException {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
		while (!done.getAsBoolean()) {
			if (System.nanoTime() - deadline >= 0) throw new AssertionError(failure);
			Thread.sleep(1);
		}
	}

	private static void waitForStore(Path file, int revision) throws InterruptedException {
		waitFor(() -> {
			try (ItemIconStore store = new ItemIconStore(file, revision)) {
				store.read(0);
				return true;
			} catch (IOException | OverlappingFileLockException e) {
				return false;
			}
		}, "closed worker releases disk file");
	}

	private static void check(boolean pass, String message) {
		if (!pass) throw new AssertionError(message);
		checks++;
	}
}
