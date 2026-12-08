package com.feralenterprises.raccoon.playtest.r02.runelite;

import java.awt.image.BufferedImage;
import net.runelite.client.game.ItemManager;
import net.runelite.client.util.AsyncBufferedImage;

/** Count requests at the TPT/RuneLite seam using a backend that returns a shared image. */
public final class IconVariantProbe {
    public static void main(String[] args) {
        AsyncBufferedImage image = new AsyncBufferedImage(36, 32, BufferedImage.TYPE_INT_ARGB);
        image.loaded();
        int[] calls = {0};
        ItemManager manager = new ItemManager() {
            @Override public AsyncBufferedImage getImage(int id, int quantity, boolean annotated) {
                calls[0]++;
                return image;
            }
        };
        NativeAssets assets = new NativeAssets(null, manager);
        for (int i = 0; i < 5000; i++) assets.itemIcon(561, 1, null);
        System.out.printf("same quantity n=5000 backend_calls=%d entries=%d%n", calls[0], assets.itemImageCount());
        for (int q = 2; q <= 5000; q++) assets.itemIcon(561, q, null);
        System.out.printf("one item changing quantity variants=5000 backend_calls=%d entries=%d%n", calls[0], assets.itemImageCount());
        assets.itemIcon(561, 1, null);
        System.out.printf("first quantity revisited backend_calls=%d entries=%d%n", calls[0], assets.itemImageCount());
        if (calls[0] != 5001 || assets.itemImageCount() != 4096) throw new AssertionError("unexpected variant counts");
    }
}
