package net.runelite.api.coords;

/** Signature double of RuneLite 1.13.8's lombok @Value tile (pinned by StubSignatureCheck). */
public final class WorldPoint {
	private final int x, y, plane;
	public WorldPoint(int x, int y, int plane) { this.x = x; this.y = y; this.plane = plane; }
	public int getX() { return x; }
	public int getY() { return y; }
	public int getPlane() { return plane; }
}
