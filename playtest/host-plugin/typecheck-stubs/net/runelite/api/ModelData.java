package net.runelite.api;

public interface ModelData {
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
	short[] getFaceColors();
	Model light();
	ModelData shallowCopy();
	ModelData cloneColors();
	ModelData recolor(short colorToReplace, short colorToReplaceWith);
}
