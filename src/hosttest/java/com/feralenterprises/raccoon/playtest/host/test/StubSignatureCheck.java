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
		{C + "eventbus/Subscribe.java", "dae4eb4597e2008c11bfeebba35ee97d7ec753c3", "public @interface Subscribe"},
		{C + "eventbus/EventBus.java", "2786e619472d2aaa3e8011c4d9ce348f02dbf610",
			"public synchronized void register(@Nonnull final Object object)", "public synchronized void unregister(@Nonnull final Object object)"},
		{C + "ui/PluginPanel.java", "b6997171427803825dc30f2fcbf76bcffab7e97a",
			"public abstract class PluginPanel extends JPanel implements Activatable", "public static final int PANEL_WIDTH = 225;", "protected PluginPanel(boolean wrap)"},
		{C + "ui/NavigationButton.java", "f5cacf1a28886ecd0f7d9a1fa019ada61ce6f7b8",
			"@Builder", "private final BufferedImage icon;", "private final String tooltip = \"\";", "private final PluginPanel panel;", "private final int priority;"},
		{C + "ui/ClientToolbar.java", "9ca1ab2380fe61080ccf19cd5f13615ee1218105",
			"public void addNavigation(NavigationButton button)", "public void removeNavigation(final NavigationButton button)"},
		{C + "ui/FontManager.java", "eb78b816ba091adf6b3845a6c0343c3a66d9176b",
			"private static final Font runescapeFont;", "private static final Font runescapeSmallFont;", "private static final Font runescapeBoldFont;"},
		{C + "util/AsyncBufferedImage.java", "c805fee45dd033d8ded1fd41ef8cd2e50a877f18",
			"public class AsyncBufferedImage extends BufferedImage", "public synchronized void onLoaded(Runnable r)"},
		{C + "game/SpriteManager.java", "5920682dd795a34a445e5d31ed7b5738a16dd2d2",
			"public void getSpriteAsync(int archive, int file, Consumer<BufferedImage> user)"},
		{C + "game/ItemManager.java", "6b28e4b038da8ee0bff676a3e0a68939f30b624a",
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
		{A + "Client.java", "ea4b666781d07d5974ec639708504c405c47ce6b", "GameState getGameState();",
			"SpritePixels createItemSprite(int itemId, int quantity, int border, int shadowColor, @MagicConstant(valuesFromClass = ItemQuantityMode.class) int stackable, boolean noted, int scale);"},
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
		{A + "Skill.java", "3537692066be8c3cc25648139b7c44ffcbd854e8", "@Getter", "private final String name;", "WOODCUTTING(\"Woodcutting\", false),"},
		{A + "widgets/Widget.java", "a3ac71e448a3186879fd38981a9a14e7996ad255", "boolean isHidden();"},
		{A + "gameval/InterfaceID.java", "b7f43f1ddc9f10fe86abe72026f26f2a4cbcc414", "public static final int UNIVERSE = 0x000c_0001;",
			"public static final int ITEMS = 0x000c_000c;", "public static final int UNIVERSE = 0x00d5_0000;"},
		{A + "gameval/VarbitID.java", "1eb59156bd138d1348141fcaade77906d43f6e29", "public static final int BANK_TAB_1 = 4171;", "public static final int BANK_TAB_9 = 4179;"},
		{A + "events/GameTick.java", "aefa7fc3e4bcb2c0da75c17ddc9a10df81707c86", "public class GameTick"},
		{A + "events/ItemContainerChanged.java", "f2ff89a6794c21097a80261eddd7c22a19752d09", "private final int containerId;",
			"private final ItemContainer itemContainer;"},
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
