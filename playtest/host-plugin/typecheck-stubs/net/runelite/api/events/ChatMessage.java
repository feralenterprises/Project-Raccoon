package net.runelite.api.events;

/** Signature double of RuneLite 1.13.8's lombok @Data event (pinned by StubSignatureCheck). */
public class ChatMessage {
	private net.runelite.api.MessageNode messageNode;
	private net.runelite.api.ChatMessageType type;
	private String message;
	public ChatMessage() { }
	public ChatMessage(net.runelite.api.MessageNode messageNode, net.runelite.api.ChatMessageType type, String message) {
		this.messageNode = messageNode; this.type = type; this.message = message;
	}
	public net.runelite.api.MessageNode getMessageNode() { return messageNode; }
	public net.runelite.api.ChatMessageType getType() { return type; }
	public String getMessage() { return message; }
}
