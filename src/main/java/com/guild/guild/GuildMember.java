package com.guild.guild;
import java.util.UUID;

public class GuildMember
{
    private final UUID uuid;

    private volatile GuildRole role;

    private volatile String nickname;

    private final long joinedTime;

    private volatile long totalContribution;

    private volatile long dailyContribution;

    private volatile boolean muted;

    private volatile long mutedUntil;

    public GuildMember(UUID uuid, GuildRole role)
    {
        this(uuid, role, System.currentTimeMillis());
    }

    public GuildMember(UUID uuid, GuildRole role, long joinedTime)
    {
        this.uuid = uuid;
        this.role = role;
        this.joinedTime = joinedTime > 0L ? joinedTime : System.currentTimeMillis();
        this.totalContribution = 0L;
        this.dailyContribution = 0L;
        this.muted = false;
        this.mutedUntil = 0L;
    }

    public synchronized void addContribution(long amount)
    {
        totalContribution += amount;
        dailyContribution += amount;
    }

    public boolean isMuted()
    {
        return muted && System.currentTimeMillis() < mutedUntil;
    }

    public long getMutedUntil()
    {
        return mutedUntil;
    }

    public void mute(long durationMs)
    {
        muted = true;
        mutedUntil = System.currentTimeMillis() + durationMs;
    }

    public void unmute()
    {
        muted = false;
        mutedUntil = 0L;
    }

    public UUID getUuid()
    {
        return uuid;
    }

    public GuildRole getRole()
    {
        return role;
    }

    public void setRole(GuildRole role)
    {
        this.role = role;
    }

    public long getJoinedTime()
    {
        return joinedTime;
    }

    public long getTotalContribution()
    {
        return totalContribution;
    }

    public synchronized void setTotalContribution(long totalContribution)
    {
        this.totalContribution = totalContribution;
    }

    public long getDailyContribution()
    {
        return dailyContribution;
    }

    public synchronized void setDailyContribution(long dailyContribution)
    {
        this.dailyContribution = dailyContribution;
    }

    public String getNickname()
    {
        return nickname;
    }

    public void setNickname(String nickname)
    {
        this.nickname = nickname;
    }}
