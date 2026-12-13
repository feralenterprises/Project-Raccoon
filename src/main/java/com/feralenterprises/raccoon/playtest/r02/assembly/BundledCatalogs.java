package com.feralenterprises.raccoon.playtest.r02.assembly;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** Static catalog resources bundled in the plugin JAR, outside account and playtest fixture storage. */
public final class BundledCatalogs {
	private static final String ROOT = "/trash-panda-tracker/catalogs/";
	private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-]+(?:/[A-Za-z0-9_-]+)*\\.(json|tsv|png)");

	private BundledCatalogs() { }

	public static byte[] optional(String name) throws IOException {
		if (!NAME.matcher(name).matches()) throw new IOException("Invalid catalog resource name: " + name);
		try (InputStream in = BundledCatalogs.class.getResourceAsStream(ROOT + name)) {
			return in == null ? null : in.readAllBytes();
		}
	}

	public static byte[] required(String name) throws IOException {
		byte[] bytes = optional(name);
		if (bytes == null) throw new IOException("TPT catalog resource missing: " + name);
		return bytes;
	}

	public static String text(String name) throws IOException {
		return new String(required(name), StandardCharsets.UTF_8);
	}
}
