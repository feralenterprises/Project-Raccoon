package com.feralenterprises.raccoon.production;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;
import net.runelite.client.plugins.PluginDescriptor;

/** Developer entry only. Kept outside the plugin source set. */
public final class PlayRaccoon {
    public static void main(String[] args) throws Exception {
        boolean check = args.length == 1 && "--check".equals(args[0]);
        if (!check && args.length != 0) throw new IllegalArgumentException("Unexpected arguments");
        // Guard both the Windows preflight and real client, before either initializes Java2D.
        if (System.getProperty("os.name", "").startsWith("Windows")
                && (!"false".equals(System.getProperty("sun.java2d.d3d"))
                    || !"false".equals(System.getProperty("sun.java2d.opengl"))))
            throw new IllegalStateException("Missing Windows Java2D compatibility flags; use PLAY-RACCOON.cmd.");
        PluginDescriptor descriptor = RaccoonPlugin.class.getAnnotation(PluginDescriptor.class);
        if (!"trash-panda-tracker".equals(descriptor.internalName())
                || !PlayRaccoon.class.getProtectionDomain().getCodeSource().getLocation()
                .equals(RaccoonPlugin.class.getProtectionDomain().getCodeSource().getLocation()))
            throw new IllegalStateException("Unexpected plugin on classpath");
        ExternalPluginManager.loadBuiltin(RaccoonPlugin.class);
        if (check) {
            Class.forName("net.runelite.client.plugins.jagexauth.JagexAuthPlugin", false, PlayRaccoon.class.getClassLoader());
            Class.forName("net.runelite.client.plugins.jagexauth.JagexAuthPanel", false, PlayRaccoon.class.getClassLoader());
            if (BundledLook.waystation() == null || BundledSidebar.Catalogs.load().routes.isEmpty())
                throw new IllegalStateException("Missing Waystation kit or routes");
            System.out.println("PASS developer registration, bundled Gate C and routes");
            return;
        }
        System.out.println("Trash Panda Tracker | Q1 16c925e + Waystation Gate C | RuneLite developer playtest");
        RuneLite.main(new String[]{"--developer-mode", "--disable-telemetry"});
    }
}
