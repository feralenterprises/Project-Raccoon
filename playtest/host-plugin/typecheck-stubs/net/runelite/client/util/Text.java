package net.runelite.client.util;
public final class Text {
	private Text() { }
	public static String standardize(String value) { return value.replaceAll("<([^>]*)>", "").replace('\u00a0', ' ').trim().toLowerCase(); }
	public static java.util.List<String> fromCSV(String csv) {
		return java.util.Arrays.stream(csv.split(",")).map(String::trim).filter(s -> !s.isEmpty())
			.collect(java.util.stream.Collectors.toList());
	}
	public static String toCSV(java.util.Collection<String> parts) { return String.join(",", parts); }
}
