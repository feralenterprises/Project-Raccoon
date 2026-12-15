package com.feralenterprises.raccoon.production;

public final class WaystationPackageTest {
    public static void main(String[] args) {
        if (System.getProperty("tpt.waystation") != null)
            throw new AssertionError("Test requires default startup properties");
        var kit = BundledLook.waystation();
        if (kit == null || !kit.ready()) throw new AssertionError("Silent fallback on default startup");
        System.setProperty("tpt.waystation", "false");
        try {
            if (BundledLook.waystation() != null) throw new AssertionError("Comparison switch ignored");
        } finally {
            System.clearProperty("tpt.waystation");
        }
        System.out.println("PASS default packaged Waystation and explicit comparison switch");
    }
}
