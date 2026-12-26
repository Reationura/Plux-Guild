package com.guild.config;
import com.guild.GuildPlugin;
import java.util.List;

public class GuildConfig extends SimpleFileConfig
{
    private int cachedMaxLevel;

    private int cachedBaseMembers;

    private int cachedMembersPerLevel;

    private int cachedMaxOfficers;

    private String cachedDefaultTagColor;

    public GuildConfig(GuildPlugin plugin)
    {
        super(plugin, "guild.yml");
    }

    @Override
    protected void onLoad()
    {
        cachedMaxLevel = config.getInt("max-level", 100);
        cachedBaseMembers = config.getInt("base-members", 10);
        cachedMembersPerLevel = config.getInt("members-per-level", 5);
        cachedMaxOfficers = config.getInt("max-officers", 3);
        cachedDefaultTagColor = config.getString("default-tag-color", "&f");
    }

    public int getMaxLevel() { return cachedMaxLevel; }
    public int getMembersPerLevel() { return cachedMembersPerLevel; }
    public int getBaseMembers() { return cachedBaseMembers; }
    public int getMinNameLength() { return config.getInt("min-name-length", 3); }
    public int getMaxNameLength() { return config.getInt("max-name-length", 16); }
    public int getMaxTagLength() { return config.getInt("max-tag-length", 4); }
    public String getDefaultTagColor() { return cachedDefaultTagColor; }
    public String getNameRegex() { return config.getString("name-regex", "[a-zA-Z0-9_]+"); }
    public List<String> getBannedNames() { return config.getStringList("banned-names"); }
    public List<String> getAllowedTagColors() { return config.getStringList("allowed-tag-colors"); }
    public long getDisbandCooldown() { return config.getLong("disband-cooldown", 86400L); }
    public long getInviteCooldown() { return config.getLong("invite-cooldown", 300L); }
    public long getJoinCooldown() { return config.getLong("join-cooldown", 600L); }
    public long getPromoteCooldown() { return config.getLong("promote-cooldown", 60L); }
    public long getDemoteCooldown() { return config.getLong("demote-cooldown", 60L); }
    public long getKickCooldown() { return config.getLong("kick-cooldown", 30L); }
    public long getRenameCooldown() { return config.getLong("rename-cooldown", 3600L); }
    public long getTagChangeCooldown() { return config.getLong("tag-change-cooldown", 3600L); }
    public int getMaxOfficers() { return cachedMaxOfficers; }
    public boolean isAllowSelfDemote() { return config.getBoolean("allow-self-demote", false); }
    public int getAutoKickInactiveDays() { return config.getInt("auto-kick-inactive-days", 0); }
    public int getAutoDormantDays() { return config.getInt("auto-dormant-days", 0); }
    public int getMaxMotdLength() { return Math.max(1, config.getInt("max-motd-length", 100)); }
    public int getMaxNicknameLength() { return Math.max(1, config.getInt("max-nickname-length", 16)); }
    public boolean isActivityLogEnabled() { return config.getBoolean("activity-log.enabled", true); }
    public int getActivityLogMaxRecords() { return Math.max(10, config.getInt("activity-log.max-records", 200)); }

    public String getChatFormat() { return config.getString("chat.format", "&6[公会] &f[{tag}] {player}: {message}"); }

    public String getOfficerChatFormat() { return config.getString("chat.officer-format", "&9[管理] &f{player}: {message}"); }
}
