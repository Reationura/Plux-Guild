package com.guild.guild;

public class GuildLogEntry
{
    private final long time;

    private final String type;

    private final String actor;

    private final String detail;

    public GuildLogEntry(long time, String type, String actor, String detail)
    {
        this.time = time;
        this.type = type == null ? "" : type;
        this.actor = actor == null ? "" : actor;
        this.detail = detail == null ? "" : detail;
    }

    public long getTime()
    {
        return time;
    }

    public String getType()
    {
        return type;
    }

    public String getActor()
    {
        return actor;
    }

    public String getDetail()
    {
        return detail;
    }
}
