package net.runelite.client.config;
public @interface ConfigItem {
	String keyName();
	String name();
	String description();
	int position();
	boolean hidden() default false;
}
