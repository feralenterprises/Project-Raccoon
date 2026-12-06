package net.runelite.client.plugins.banktags;
public interface BankTagsService {
	int OPTION_ALLOW_MODIFICATIONS = 1;
	void openBankTag(String tag, int options);
	void closeBankTag();
	String getActiveTag();
}
