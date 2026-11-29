package com.feralenterprises.raccoon.playtest.r02.itemicon;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.CRC32;

/** Worker-owned fixed-size sprite store. Contents are disposable and scoped to one renderer revision. */
final class ItemIconStore implements AutoCloseable {
	static final int WIDTH = 36;
	static final int HEIGHT = 32;
	static final int CAPACITY = 4096;
	private static final int FORMAT = 0x52494301;
	private static final int HEADER = 3 * Integer.BYTES;
	private static final int RECORD = (2 + WIDTH * HEIGHT) * Integer.BYTES;
	static final int MAX_BYTES = HEADER + CAPACITY * RECORD;

	private final RandomAccessFile file;
	private final Map<Integer, Integer> slots = new HashMap<>();
	private final int[] ids = new int[CAPACITY];
	private int next;

	ItemIconStore(Path path, int revision) throws IOException {
		Files.createDirectories(path.toAbsolutePath().getParent());
		file = new RandomAccessFile(path.toFile(), "rw");
		try {
			if (file.getChannel().tryLock() == null) throw new IOException("icon cache is in use");
			if (file.length() != MAX_BYTES || file.readInt() != FORMAT || file.readInt() != revision) {
				file.setLength(0);
				file.writeInt(FORMAT);
				file.writeInt(revision);
				file.writeInt(0);
				file.setLength(MAX_BYTES);
				Arrays.fill(ids, -1);
				return;
			}
			next = file.readInt();
			if (next < 0 || next >= CAPACITY) next = 0;
			for (int slot = 0; slot < CAPACITY; slot++) {
				file.seek(offset(slot));
				int id = ~file.readInt();
				ids[slot] = id;
				if (id >= 0) slots.put(id, slot);
			}
		} catch (IOException | RuntimeException e) {
			file.close();
			throw e;
		}
	}

	BufferedImage read(int id) throws IOException {
		Integer slot = slots.get(id);
		if (slot == null) return null;
		byte[] record = new byte[RECORD];
		file.seek(offset(slot));
		file.readFully(record);
		ByteBuffer data = ByteBuffer.wrap(record);
		if (data.getInt() != ~id || data.getInt(RECORD - Integer.BYTES) != checksum(record)) return null;

		int[] pixels = new int[WIDTH * HEIGHT];
		for (int i = 0; i < pixels.length; i++) pixels[i] = data.getInt();
		BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
		image.setRGB(0, 0, WIDTH, HEIGHT, pixels, 0, WIDTH);
		return image;
	}

	void write(int id, BufferedImage image) throws IOException {
		Integer existing = slots.get(id);
		int slot = existing == null ? next : existing;
		ByteBuffer record = ByteBuffer.allocate(RECORD);
		record.putInt(~id);
		int[] pixels = image.getRGB(0, 0, WIDTH, HEIGHT, null, 0, WIDTH);
		for (int pixel : pixels) record.putInt(pixel);
		record.putInt(checksum(record.array()));

		file.seek(offset(slot));
		file.write(record.array());
		slots.remove(ids[slot], slot);
		ids[slot] = id;
		slots.put(id, slot);
		if (existing == null) {
			next = (slot + 1) % CAPACITY;
			file.seek(2 * Integer.BYTES);
			file.writeInt(next);
		}
	}

	private static long offset(int slot) {
		return HEADER + (long) slot * RECORD;
	}

	private static int checksum(byte[] record) {
		CRC32 crc = new CRC32();
		crc.update(record, 0, RECORD - Integer.BYTES);
		return (int) crc.getValue();
	}

	@Override
	public void close() throws IOException {
		file.close();
	}
}
