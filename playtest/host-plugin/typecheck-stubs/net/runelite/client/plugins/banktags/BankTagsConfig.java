package net.runelite.client.plugins.banktags;
public interface BankTagsConfig { default boolean tabs() { return true; } default String tab() { return ""; } void tab(String tab); }
