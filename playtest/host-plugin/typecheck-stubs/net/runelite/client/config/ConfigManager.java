package net.runelite.client.config;
public class ConfigManager {
    public <T extends Config> T getConfig(Class<T> type) { return null; }
    public String getConfiguration(String groupName, String key) { return null; }
    public void setConfiguration(String groupName, String key, String value) { }
    public void unsetConfiguration(String groupName, String key) { }
    public ConfigProfile getProfile() { return null; }
    public String getRSProfileKey() { return null; }
    public java.util.List<RuneScapeProfile> getRSProfiles() { return java.util.List.of(); }
    public java.util.List<String> getRSProfileConfigurationKeys(String group, String profile, String prefix) { return java.util.List.of(); }
    public String getConfiguration(String group, String profile, String key) { return null; }
}
