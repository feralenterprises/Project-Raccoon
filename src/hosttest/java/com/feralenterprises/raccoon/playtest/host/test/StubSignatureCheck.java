package com.feralenterprises.raccoon.playtest.host.test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.regex.Pattern;

/**
 * Proves the host plugin's signature doubles (playtest/host-plugin/typecheck-stubs) and the safety facts the host
 * relies on match the pinned RuneLite source: each file's git blob id (content identity at runelite-parent-1.13.8,
 * 8397ec71) and each signature or behaviour line. Arg: a runelite checkout (sparse is fine).
 */
public final class StubSignatureCheck {
	private static final String C = "runelite-client/src/main/java/net/runelite/client/", A = "runelite-api/src/main/java/net/runelite/api/";

	private static final String[][] TABLE = {
		{C + "RuneLite.java", "002c27764104df63c988d6207139d037463364ee",
			"public static final File RUNELITE_DIR = new File(System.getProperty(\"user.home\"), \".runelite\");",
			"public static void main(String[] args) throws Exception",
			"parser.accepts(\"developer-mode\", \"Enable developer tools\");",
			"parser.accepts(\"disable-telemetry\", \"Disable telemetry\");",
			"final boolean developerMode = options.has(\"developer-mode\") && RuneLiteProperties.getLauncherVersion() == null;",
			"System.setProperty(\"jagex.userhome\", RUNELITE_DIR.getAbsolutePath());"},
		{C + "externalplugins/ExternalPluginManager.java", "099d669a71f7bbdb9e61e66e287492131619a635",
			"public static void loadBuiltin(Class<? extends Plugin>... plugins)"},
		{C + "plugins/Plugin.java", "1e17cbb4c9f2d2f19cba7ed06d0242ede952e5c7",
			"public abstract class Plugin implements Module", "protected void startUp() throws Exception", "protected void shutDown() throws Exception"},
		{C + "plugins/PluginDescriptor.java", "8a9d755ad10c32ef247a9f617665cfed74ff325f",
			"String name();", "String description() default \"\";", "boolean enabledByDefault() default true;", "boolean developerPlugin() default false;"},
		// Fact: plugins start on the EDT (startPlugins wraps startPlugin in invokeAndWait), so startUp must not invokeAndWait.
		{C + "plugins/PluginManager.java", "d7ee2a375aab56aacc093819b3c223d0667a2a30",
			"public void startPlugins()", "SwingUtilities.invokeAndWait(() ->", "plugin.startUp();", "eventBus.register(plugin);"},
		{C + "events/ProfileChanged.java", "12e5124575ea5bf40bc47d70573862f127e5be2a", "public class ProfileChanged"},
		{C + "eventbus/Subscribe.java", "dae4eb4597e2008c11bfeebba35ee97d7ec753c3", "public @interface Subscribe"},
		{C + "eventbus/EventBus.java", "2786e619472d2aaa3e8011c4d9ce348f02dbf610",
			"public synchronized void register(@Nonnull final Object object)", "public synchronized void unregister(@Nonnull final Object object)"},
		{C + "ui/PluginPanel.java", "b6997171427803825dc30f2fcbf76bcffab7e97a",
			"public abstract class PluginPanel extends JPanel implements Activatable", "public static final int PANEL_WIDTH = 225;", "protected PluginPanel(boolean wrap)"},
		{C + "ui/NavigationButton.java", "f5cacf1a28886ecd0f7d9a1fa019ada61ce6f7b8",
			"@Builder", "private final BufferedImage icon;", "private final String tooltip = \"\";", "private final PluginPanel panel;", "private final int priority;"},
		{C + "ui/ClientToolbar.java", "9ca1ab2380fe61080ccf19cd5f13615ee1218105",
			"public void addNavigation(NavigationButton button)", "public void removeNavigation(final NavigationButton button)"},
		{C + "ui/overlay/Overlay.java", "837d9e510178bc0615b667ec54a57c425b553776",
			"public abstract class Overlay implements LayoutableRenderableEntity", "public void setPosition(OverlayPosition position)",
			"private OverlayLayer layer = OverlayLayer.UNDER_WIDGETS;", "protected void drawAfterInterface(@Interface int interfaceId)"},
		{C + "ui/overlay/WidgetItemOverlay.java", "765c4b60254b8c4a8b80a537971e358bd2085952",
			"public abstract class WidgetItemOverlay extends Overlay", "protected void showOnInterfaces(int... ids)"},
		{A + "widgets/WidgetItem.java", "6fdd38ddf61dd116415c5ca5f5b6a7e46c453f09",
			"private final int quantity;", "private final Widget widget;", "public Rectangle getCanvasBounds()"},
		{C + "ui/overlay/OverlayManager.java", "3f02f738cb5b0ad95ec8857c8758c058ab5d1fab",
			"public synchronized boolean add(final Overlay overlay)", "public synchronized boolean remove(final Overlay overlay)"},
		{C + "ui/overlay/OverlayLayer.java", "35b72220f422f27f6391bb1b0ce08a62bf99e561", "ABOVE_WIDGETS,", "MANUAL,"},
		{C + "ui/overlay/OverlayPosition.java", "9464c8752035ead65709b651223cf2368a4b0ebb", "DYNAMIC,"},
		{A + "Point.java", "f84ad397070bc7bd7be3279881fd6434180a5b15", "private final int x;", "private final int y;"},
		{C + "ui/FontManager.java", "eb78b816ba091adf6b3845a6c0343c3a66d9176b",
			"private static final Font runescapeFont;", "private static final Font runescapeSmallFont;", "private static final Font runescapeBoldFont;"},
		{C + "util/AsyncBufferedImage.java", "c805fee45dd033d8ded1fd41ef8cd2e50a877f18",
			"public class AsyncBufferedImage extends BufferedImage", "public synchronized void onLoaded(Runnable r)"},
		{C + "game/SpriteManager.java", "5920682dd795a34a445e5d31ed7b5738a16dd2d2",
			"public void getSpriteAsync(int archive, int file, Consumer<BufferedImage> user)"},
		{C + "game/ItemManager.java", "6b28e4b038da8ee0bff676a3e0a68939f30b624a",
			"public BufferedImage getItemOutline(final int itemId, final int itemQuantity, final Color outlineColor)",
			"public ItemComposition getItemComposition(int itemId)", "public AsyncBufferedImage getImage(int itemId, int quantity, boolean stackable)",
			"public long getItemPrice(int itemID)",
			"SpritePixels sprite = client.createItemSprite(itemId, quantity, 1, SpritePixels.DEFAULT_SHADOW_COLOR,",
			"stackable ? ItemQuantityMode.ALWAYS : ItemQuantityMode.NEVER, false, CLIENT_DEFAULT_ZOOM);"},
		{C + "callback/ClientThread.java", "29f88cb0c92fe2a3a00f1c35c77def0a11c7f70a", "public void invokeLater(Runnable r)"},
		// Fact: saved Jagex accounts live in RUNELITE_DIR (so in the isolated profile), loaded by the developer Jagex Auth plugin.
		{C + "rs/auth/SessionStore.java", "c65082d265ed74948ff8adc3175394cda8c789cb",
			"private static final Path SESSIONS_FILE = RuneLite.RUNELITE_DIR.toPath().resolve(\"jagex-accounts.dat\");"},
		// Fact (ordinary-account launch): SessionStore loads nothing and touches no credential when the profile has no
		// jagex-accounts.dat (the launcher refuses a profile that has one); the key is read or created only on Windows,
		// through WindowsCredentialStore, which reads before it creates and has no delete call (the blob pins the file).
		{C + "rs/auth/SessionStore.java", "c65082d265ed74948ff8adc3175394cda8c789cb",
			"if (!Files.exists(SESSIONS_FILE))", "return WindowsCredentialStore.getOrCreateKey();"},
		{C + "rs/auth/WindowsCredentialStore.java", "08d50462494d352766ee14616cdeff1f5836cad4",
			"private static final String TARGET = \"RuneLite SessionStore\";",
			"if (Advapi32.INSTANCE.CredReadW(new WString(TARGET), CRED_TYPE_GENERIC, 0, credentialRef))",
			"boolean CredReadW(WString target, int type, int flags, PointerByReference credential);",
			"boolean CredWriteW(Credential credential, int flags);",
			"void CredFree(Pointer credential);"},
		{C + "plugins/jagexauth/JagexAuthPlugin.java", "7e9ee7c6e375cbef595dc945b4dfd05793591edf", "developerPlugin = true,", "jagexAuthService.loadFromStore()"},
		{A + "ItemComposition.java", "517c3949b6d4cdd995cef42af407042bf68a251e", "String getName();", "String[] getInventoryActions();"},
		{A + "GameState.java", "526c89f06e936d1f5a563486e3724d60fcee5a88",
			"UNKNOWN(-1),", "STARTING(0),", "LOGIN_SCREEN(10),", "LOGIN_SCREEN_AUTHENTICATOR(11),", "LOGGING_IN(20),", "LOADING(25),", "LOGGED_IN(30),",
			"CONNECTION_LOST(40),", "HOPPING(45);"},
		{A + "Client.java", "ea4b666781d07d5974ec639708504c405c47ce6b", "GameState getGameState();", "Point getMouseCanvasPosition();", "int getMouseCurrentButton();",
			"SpritePixels createItemSprite(int itemId, int quantity, int border, int shadowColor, @MagicConstant(valuesFromClass = ItemQuantityMode.class) int stackable, boolean noted, int scale);", "boolean isMenuOpen();", "Widget getDraggedWidget();"},
		{A + "GameEngine.java", "c37befbdfb79139d7ff9a1e6f744d71f138b8e86", "boolean isClientThread();"},
		{A + "Constants.java", "407831d491b39afd1230552f7475f86ce9e79be2", "public static final int CLIENT_DEFAULT_ZOOM = 512;",
			"public static final int ITEM_SPRITE_WIDTH = 36;", "public static final int ITEM_SPRITE_HEIGHT = 32;"},
		{A + "SpritePixels.java", "c5e99a6432254365a9e138670a23c4c1ec40c950", "int DEFAULT_SHADOW_COLOR = 3153952;",
			"void toBufferedImage(BufferedImage img) throws IllegalArgumentException;"},
		{A + "widgets/ItemQuantityMode.java", "7992558284ce6c4205a091b0cdc1abeb5ba55b68", "public static final int NEVER = 0;"},
		{A + "events/GameStateChanged.java", "f62ee5547ee669c2017e9124bbbad2fef48c96d9", "private GameState gameState;"},
		// PLAY mode live readings (owner repair 27 Nov 2026): only these read-only client calls and events are used.
		{A + "Client.java", "ea4b666781d07d5974ec639708504c405c47ce6b", "Player getLocalPlayer();", "int getRealSkillLevel(Skill skill);",
			"int getSkillExperience(Skill skill);", "ItemContainer getItemContainer(int id);", "public interface Client extends OAuthApi, GameEngine"},
		{"runelite-api/src/main/java/com/jagex/oldscape/pub/OAuthApi.java", "80e1313f897ba1581cf285058f730457c1398b09", "long getAccountHash();"},
		{A + "Actor.java", "5a9b379d76fd7e404252752704a83f782dbbc8c0", "String getName();"},
		{A + "Player.java", "06e2c93432e507cb8c47b54eb650e418f16e9dd3", "public interface Player extends Actor"},
		{A + "Skill.java", "3537692066be8c3cc25648139b7c44ffcbd854e8", "ATTACK(\"Attack\", false),", "CONSTRUCTION(\"Construction\", true),",
			"SAILING(\"Sailing\", true),", "public static final Skill OVERALL = null;"},
		{A + "Item.java", "4f8d3c32d6eafa33d6f48bd5fb2ae6b3ebcc97f2", "private final int id;", "private final int quantity;"},
		{A + "ItemContainer.java", "87d91cee05cd518cb1eaf7ab5bcd533887ca2472", "Item[] getItems();"},
		{A + "gameval/InventoryID.java", "596c6f022200ce5bda47f2d09406f0001d694852", "public static final int INV = 93;",
			"public static final int WORN = 94;", "public static final int BANK = 95;"},
		{A + "events/StatChanged.java", "b5fd373731eba0ec77bc06a8f192a898c726261e", "private final Skill skill;"},
		// P0-01 round 2: re-poll worn items and inventory each tick until the client has them (Burrow's pattern).
		// Bank capture gate (Solis review of PR #14): bank root, item widget and PIN visibility, bank-tab counts.
		{A + "Client.java", "ea4b666781d07d5974ec639708504c405c47ce6b", "Widget getWidget(@Component int componentId);", "int getVarbitValue(@Varbit int varbit);"},
		// Owner native: nothing worn stayed Pending (the server sends no worn container); appearance confirms it.
		{A + "Player.java", "06e2c93432e507cb8c47b54eb650e418f16e9dd3", "PlayerComposition getPlayerComposition();"},
		{A + "PlayerComposition.java", "db11206d57e19a16ef893645deaffb0a7bc47dee", "int ITEM_OFFSET = 2048;", "int[] getEquipmentIds();"},
		// R02 Current Activity (Burrow's engine): game messages, XP from the game's own skill totals (display names), the
		// tile, animation and map regions, and the varbits/varps Burrow's rule adapters read; read-only.
		{A + "events/ChatMessage.java", "91ddf32ed267f3355ae2aa3137b0f79a8ea85995", "@Data", "private MessageNode messageNode;",
			"private ChatMessageType type;", "private String message;"},
		{A + "ChatMessageType.java", "3a190c7e32b95fdd621b90beb8fccd103a7fbf0e", "GAMEMESSAGE(0),", "PUBLICCHAT(2),", "SPAM(105),", "MESBOX(115),"},
		{A + "MessageNode.java", "e1f96bf4aa80ec10eacf43652683545654f33217", "int getId();"},
		{A + "Actor.java", "5a9b379d76fd7e404252752704a83f782dbbc8c0", "WorldPoint getWorldLocation();", "int getAnimation();"},
		{A + "coords/WorldPoint.java", "36c3e7ea98ebd87a5b90ef91717a24da51db90f8", "@Value", "private final int x;", "private final int y;",
			"private final int plane;"},
		{A + "Client.java", "ea4b666781d07d5974ec639708504c405c47ce6b", "int[] getMapRegions();", "int getVarpValue(@Varp int varpId);"},
		{A + "Client.java", "ea4b666781d07d5974ec639708504c405c47ce6b", "EnumSet<WorldType> getWorldType();"},
		{A + "WorldType.java", "58d96b0260be02f659c45d2f994d239393bf2c80", "public enum WorldType", "MEMBERS(1),"},
		// PVP-001 (owner, 2026-12-12): the PvP page reads the local player's own fight signals; read-only, nothing sent.
		{A + "Actor.java", "5a9b379d76fd7e404252752704a83f782dbbc8c0", "Actor getInteracting();", "boolean hasSpotAnim(int spotAnimId);"},
		{A + "Player.java", "06e2c93432e507cb8c47b54eb650e418f16e9dd3", "int getSkullIcon();"},
		{A + "Client.java", "ea4b666781d07d5974ec639708504c405c47ce6b", "int getBoostedSkillLevel(Skill skill);",
			"boolean isPrayerActive(Prayer prayer);", "WorldView getTopLevelWorldView();"},
		{A + "Hitsplat.java", "7c287d5bb2f599017c942d6276c7f04512d0d401", "int getHitsplatType();", "int getAmount();", "default boolean isMine()"},
		{A + "HitsplatID.java", "dbc955b34cb520ff0f5b8f5a5447c466243c296c", "public static final int HEAL = 6;"},
		{A + "SkullIcon.java", "baa1114893518196082e624027b42b915b04387b", "public static final int SKULL = 0;"},
		{A + "Prayer.java", "e6488a86ce4c2c7f2ae5d354195492c72883c7d5", "public enum Prayer", "PROTECT_ITEM(VarbitID.PRAYER_PROTECTITEM),",
			"PROTECT_FROM_MAGIC(VarbitID.PRAYER_PROTECTFROMMAGIC),", "PROTECT_FROM_MISSILES(VarbitID.PRAYER_PROTECTFROMMISSILES),",
			"PROTECT_FROM_MELEE(VarbitID.PRAYER_PROTECTFROMMELEE),"},
		{A + "WorldView.java", "bbff760fb09a0e063e99cddc5910e16768265fee", "IndexedObjectSet<? extends Player> players();"},
		{A + "IndexedObjectSet.java", "2cff6704fb27439bdf3087d20c52904ce05aae87", "public interface IndexedObjectSet<T> extends Iterable<T>"},
		{A + "WorldType.java", "58d96b0260be02f659c45d2f994d239393bf2c80", "PVP(1 << 2),", "PVP_ARENA(1 << 6),", "LAST_MAN_STANDING(1 << 14),"},
		{A + "events/HitsplatApplied.java", "705667ae322e91cedc8a2e0dc699e332c70b04a6", "@Data", "private Actor actor;", "private Hitsplat hitsplat;"},
		{A + "events/ActorDeath.java", "e721be6eab0729e23f269981c7d56885028fdbfd", "@Value", "private final Actor actor;"},
		{A + "events/GraphicChanged.java", "554ccf4afbcb10fa73e52ad8b2cd217897b1a206", "@Data", "private Actor actor;"},
		{A + "gameval/VarbitID.java", "1eb59156bd138d1348141fcaade77906d43f6e29", "public static final int TELEBLOCK_CYCLES = 4163;",
			"public static final int BR_INGAME = 5314;", "public static final int INSIDE_WILDERNESS = 5963;", "public static final int PVP_AREA_CLIENT = 8121;"},
		{A + "gameval/SpotanimID.java", "4459da859acf8a3b650a122b6c386e79d16daf4e", "public static final int FAILEDSPELL_IMPACT = 85;",
			"public static final int ENTANGLE_IMPACT = 179;", "public static final int SNARE_IMPACT = 180;", "public static final int BIND_IMPACT = 181;",
			"public static final int ICE_RUSH_IMPACT = 361;", "public static final int ICE_BLITZ_IMPACT = 363;", "public static final int ICE_BURST_IMPACT = 367;",
			"public static final int ICE_BARRAGE_IMPACT = 369;", "public static final int ICE_BARRAGE_IMPACT_LONG = 2375;",
			"public static final int ICE_BARRAGE_IMPACT_SHORT = 2376;"},
		{A + "SpriteID.java", "bb4c974e0c2fe68999c91b983262c5a695de0e0f", "public static final int PLAYER_KILLER_SKULL = 439;"},
		{A + "Skill.java", "3537692066be8c3cc25648139b7c44ffcbd854e8", "@Getter", "private final String name;", "WOODCUTTING(\"Woodcutting\", false),"},
		{A + "widgets/Widget.java", "a3ac71e448a3186879fd38981a9a14e7996ad255", "boolean isHidden();"},
		{A + "gameval/InterfaceID.java", "b7f43f1ddc9f10fe86abe72026f26f2a4cbcc414", "public static final int UNIVERSE = 0x000c_0001;", "public static final int FRAME = 0x000c_0002;",
			"public static final int ITEMS = 0x000c_000c;", "public static final int UNIVERSE = 0x00d5_0000;"},
		{A + "gameval/VarbitID.java", "1eb59156bd138d1348141fcaade77906d43f6e29", "public static final int BANK_TAB_1 = 4171;", "public static final int BANK_TAB_9 = 4179;"},
		{A + "events/GameTick.java", "aefa7fc3e4bcb2c0da75c17ddc9a10df81707c86", "public class GameTick"},
		{A + "events/ItemContainerChanged.java", "f2ff89a6794c21097a80261eddd7c22a19752d09", "private final int containerId;",
			"private final ItemContainer itemContainer;"},
		// BIB-001.4 (PAR-05): the player's own bank preparation controls. Two client-only header text widgets (our own
		// children, identity-checked), one temporary Bank Tags view through its public API (non-persisted membership).
		{A + "widgets/Widget.java", "a3ac71e448a3186879fd38981a9a14e7996ad255",
			"int getType();", "int getClickMask();", "Widget getParent();", "int getRelativeX();", "int getRelativeY();", "int getWidth();",
			"int getHeight();", "int getScrollX();", "int getOriginalX();", "int getOriginalY();", "int getOriginalWidth();", "int getOriginalHeight();",
			"String[] getActions();", "boolean hasListener();", "int getXPositionMode();", "int getYPositionMode();", "int getXTextAlignment();", "int getWidthMode();", "int getHeightMode();"},
		{A + "widgets/Widget.java", "a3ac71e448a3186879fd38981a9a14e7996ad255", "Rectangle getBounds();", "int getScrollY();", "Widget[] getChildren();", "Widget[] getDynamicChildren();", "int getItemId();",
			"void setChildren(Widget[] children);", "int getIndex();", "Widget createChild(int index, @MagicConstant(valuesFromClass = WidgetType.class) int type);",
			"String getText();", "FontTypeFace getFont();", "Widget setText(String text);", "Widget setTextColor(int textColor);", "Widget setName(String name);",
			"Widget setHidden(boolean hidden);", "Widget setPos(int x, int y,", "Widget setSize(int width, int height,", "void setAction(int index, String option);",
			"void clearActions();", "void setOnOpListener(Object... args);", "Widget setHasListener(boolean hasListener);",
			"Widget setClickMask(@MagicConstant(flagsFromClass = WidgetConfig.class) int mask);", "void setNoClickThrough(boolean noClickThrough);",
			"void revalidate();", "Widget setFontId(int id);", "Widget setTextShadowed(boolean shadowed);",
			"Widget setXTextAlignment(@MagicConstant(valuesFromClass = WidgetTextAlignment.class) int xta);",
			"Widget setYTextAlignment(@MagicConstant(valuesFromClass = WidgetTextAlignment.class) int yta);"},
		{A + "FontTypeFace.java", "5f0f740622151daed3ec96af251ba11ad6d6ee0b", "int getTextWidth(String text);"},
		{A + "ScriptEvent.java", "31fef9081f953ef45009ef3cdca5b41e1b55f806", "Widget getSource();", "int getOp();"},
		{A + "widgets/JavaScriptCallback.java", "5a505a46b11193515f6c53a3ab8a4718c132b1dc", "void run(ScriptEvent event);"},
		{A + "widgets/WidgetType.java", "b3ef6758b6b8952b6675b93e9ce5d2bf6c45f2dc", "public static final int TEXT = 4;"},
		{A + "widgets/WidgetPositionMode.java", "7ebfdf3c61bd5d79b19ebea688cee433dc352d80", "public static final int ABSOLUTE_LEFT = 0;", "public static final int ABSOLUTE_TOP = 0;"},
		{A + "widgets/WidgetSizeMode.java", "f468491d811b1316e926661d6c1e4af82d56b986", "public static final int ABSOLUTE = 0;"},
		{A + "widgets/WidgetTextAlignment.java", "1b47301f0291227c46aea3cfcccbfd3df1619334", "public static final int CENTER = 1;"},
		{A + "events/ScriptPostFired.java", "1337dcead17e8c07f45b8ac5625b3bedcb0407e6", "@Value", "private final int scriptId;"},
		{A + "ScriptID.java", "0067ea2f568e1cd829056ea2e192388fbd0a1468", "public static final int BANKMAIN_FINISHBUILDING = 505;", "public static final int BANKMAIN_SEARCH_REFRESH = 283;"},
		{A + "gameval/InterfaceID.java", "b7f43f1ddc9f10fe86abe72026f26f2a4cbcc414", "public static final int TITLE = 0x000c_0003;",
			"public static final int BANK_TUT = 0x000c_0004;", "public static final int MENU_BUTTON = 0x000c_006a;"},
		{C + "plugins/Plugin.java", "1e17cbb4c9f2d2f19cba7ed06d0242ede952e5c7", "protected Injector injector;", "public final Injector getInjector()"},
		{C + "plugins/PluginManager.java", "d7ee2a375aab56aacc093819b3c223d0667a2a30", "public boolean isPluginEnabled(Plugin plugin)", "public Collection<Plugin> getPlugins()", "public void setPluginEnabled(Plugin plugin, boolean enabled)",
			"public boolean stopPlugin(Plugin plugin) throws PluginInstantiationException"},
		{C + "config/ConfigProfile.java", "7cd4ecff73cb398caf01d7c861b98a98b14da68c", "@Getter", "private final long id;"},
		{C + "config/ConfigManager.java", "6bdd1cf40c47252d35e05217ffc3089d569fc8b8", "@Getter", "private ConfigProfile profile;",
			"public void switchProfile(ConfigProfile newProfile)", "synchronized (this)", "eventBus.post(new ProfileChanged());",
			"public <T extends Config> T getConfig(Class<T> clazz)", "public String getConfiguration(String groupName, String key)", "public void setConfiguration(String groupName, String key, String value)"},
		{C + "ui/ClientUI.java", "a4b7f13f45710d1aaab11e713a32cfe79b049c8f",
			"sidebar.putClientProperty(FlatClientProperties.STYLE, \"tabInsets: 2,5,2,5; variableSize: true;",
			"? sidebar.getPreferredSize().width"},
		{C + "ui/laf/RuneLiteTabbedPaneUI.java", "7773f575905d77732378a4034c35dcd4230e4b68",
			"Component component = tabPane.getSelectedComponent();", ": component.getPreferredSize();"},
		{C + "plugins/banktags/BankTag.java", "a0a56fedec56883f2ac094f9213cf64b9c8ffde9", "boolean contains(int itemId);"},
		{C + "plugins/banktags/BankTagsConfig.java", "0b673c8735cff0c9a4a97b795c7e9fbb02e6efdd", "default String tab()", "void tab(String tab);", "default boolean tabs()"},
		{C + "plugins/banktags/TagManager.java", "5afa4bb2708985acfcc06202ab936e79dde611cf", "public List<Integer> getItemsForTag(String tag)",
			"public void registerTag(String name, BankTag tag)", "public void unregisterTag(String name)", "public boolean isHidden(String tag)"},
		{C + "plugins/banktags/BankTagsPlugin.java", "73892c06b8ec2b7becf0039670440e2fa79a4bfd", "public class BankTagsPlugin extends Plugin implements BankTagsService",
			"public static final int BANK_ITEM_HEIGHT = 32;", "public static final int BANK_ITEM_Y_PADDING = 4;",
			"public static final int BANK_ITEMS_PER_ROW = 8;", "public static final int BANK_ITEM_START_X = 51;",
			"private String activeTag;", "private Layout activeLayout;", "public void openTag(String tag, Layout layout, int options)", "public void closeBankTag()"},
		{C + "plugins/banktags/BankTagsService.java", "cca7f39509d9a88948d4fbac8e2746d961a25a0a", "int OPTION_HIDE_TAG_NAME = 0x2;",
			"int OPTION_ALLOW_MODIFICATIONS = 0x1;", "void openBankTag(String tag, int options);", "String getActiveTag();", "void closeBankTag();"},
		{C + "plugins/banktags/tabs/Layout.java", "98912df77f2a1c10cb530e277ffd273fe49af624", "private final String tag;", "public Layout(String tag, @NonNull int[] layout)",
			"public int[] getLayout()", "public void setItemAtPos(int itemId, int pos)"},
		{C + "plugins/banktags/tabs/LayoutManager.java", "7f0720abc0fc805e7863d685597557d2ed086599", "public Layout loadLayout(String tag)", "public void removeLayout(String tag)", "public void saveLayout(Layout layout)"},
		{C + "util/Text.java", "217384baad449bf4d14d8078d85f9723cf3bc9e0", "public static String standardize(String str)", "public static String removeTags(String str)",
			"public static List<String> fromCSV(final String input)", "public static String toCSV(final Collection<String> input)"},
		{C + "config/Config.java", "6c95e9941a011c8b977c008caafd125d9a15f461", "public interface Config"},
		{C + "config/ConfigGroup.java", "5495ec3b4425c2780f4cf20d41e0076c9107474d", "public @interface ConfigGroup", "String value();"},
		{C + "config/ConfigItem.java", "a9a511cc08b21b9fda6e3eb7780f6e6b9e2a4ea0", "public @interface ConfigItem", "String keyName();",
			"String name();", "String description();", "int position() default -1;"},
		{C + "events/ConfigChanged.java", "9f7762d8833b0e1ff2750d1b3894bf01d5bedb62", "@Data", "private String group;", "private String key;"},
		{C + "plugins/PluginInstantiationException.java", "46f443028bf25e4b1c22e69cc881904bce827041", "public class PluginInstantiationException extends Exception"},
		{C + "plugins/bank/BankSearch.java", "10fb55186825fd5281490656b3d2c7a265c8ffc3", "public void layoutBank()"},
		{C + "plugins/banktags/tabs/TabManager.java", "8f85e5cffd4b2a280f1020a39bd8f21a4681c1f4", "@Getter",
			"private final List<TagTab> tabs = new ArrayList<>();", "public void save()"},
		{C + "plugins/banktags/tabs/TagTab.java", "7755924a340ca368207493136cb28fd196814547", "@Data", "private String tag;"},
		{C + "plugins/banktags/tabs/TabInterface.java", "ac7a2f3ba56b70165a906061d4feb009e6f6cae4",
			"tabManager.loadAllTabNames().forEach(this::loadTab);", "tagTab.setTag(newTag);", "tabManager.add(tagTab);",
			"tabManager.save();", "private static final String NEW_TAB = \"New tag tab\";", "private static final String VIEW_TAB = \"View tag tab\";"},
		// Fact (PLAY mode sign-in): the developer client's own Jagex Accounts panel runs Jagex's sign-in helper
		// (--prompt=login), keeps the session encrypted in RUNELITE_DIR/jagex-accounts.dat and logs in via switchJagexAccount.
		{C + "plugins/jagexauth/JagexAuthPanel.java", "88ff96382bf17671b3af82ece6e30836f3e37713", "jagexAuthService.performJagexAuthFlow();"},
		{C + "rs/auth/JagexAuthService.java", "3a529dac75e5a72018709014b035dbe65f9d7718", "public void performJagexAuthFlow() throws IOException, InterruptedException",
			"temp = Files.createTempFile(\"runelite_jagexauth\", \"\");", "\"--prompt=login\"",
			"clientThread.invoke(() -> client.switchJagexAccount(sessionId, sub, displayName));"},
	};

	public static void main(String[] args) throws Exception {
		Path root = Paths.get(args[0]);
		Check t = new Check("HostStubCheck");
		for (String[] row : TABLE) {
			Path f = root.resolve(row[0]);
			if (!Files.isRegularFile(f)) { t.that("present " + row[0], false); continue; }
			byte[] raw = Files.readAllBytes(f);
			String text = new String(raw, StandardCharsets.UTF_8).replace("\r\n", "\n");
			t.that("blob " + row[0], row[1].equals(blob(text.getBytes(StandardCharsets.UTF_8))));
			for (int i = 2; i < row.length; i++)
				t.that(row[0] + ": " + row[i], Pattern.compile("(?m)^\\s*" + Pattern.quote(row[i])).matcher(text).find());
		}
		System.exit(t.finish());
	}

	private static String blob(byte[] content) throws Exception {
		MessageDigest d = MessageDigest.getInstance("SHA-1");
		d.update(("blob " + content.length + "\0").getBytes(StandardCharsets.UTF_8));
		d.update(content);
		StringBuilder s = new StringBuilder();
		for (byte b : d.digest()) s.append(String.format("%02x", b));
		return s.toString();
	}
}
