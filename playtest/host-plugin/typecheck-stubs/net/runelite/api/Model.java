package net.runelite.api;

/** Signature double: the posed, lit model (Model extends Mesh in RuneLite; only the members the host reads). */
public interface Model {
	int getVerticesCount();
	float[] getVerticesX();
	float[] getVerticesY();
	float[] getVerticesZ();
	int getFaceCount();
	int[] getFaceIndices1();
	int[] getFaceIndices2();
	int[] getFaceIndices3();
	byte[] getFaceTransparencies();
	short[] getFaceTextures();
	int[] getFaceColors1();
	int[] getFaceColors2();
	int[] getFaceColors3();
}
