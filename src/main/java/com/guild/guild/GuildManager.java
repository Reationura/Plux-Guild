package com.guild.guild;
import com.guild.GuildPlugin;
import com.guild.api.event.GuildCreateEvent;
import com.guild.api.event.GuildDisbandEvent;
import com.guild.api.event.GuildJoinEvent;
import com.guild.api.event.GuildKickEvent;
import com.guild.api.event.GuildLeaveEvent;
import com.guild.api.event.GuildLevelUpEvent;
import com.guild.currency.GuildCurrency;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.LongAdder;

public class GuildManager
{
    private final GuildPlugin plugin;
    private final Map<String, Guild> guilds = new ConcurrentHashMap<>();
    private final Map<String, Guild> guildsByTag = new ConcurrentHashMap<>();
    private final Map<String, Guild> guildsView = Collections.unmodifiableMap(guilds);
    private final Map<UUID, String> playerGuilds = new ConcurrentHashMap<>();
    private final Map<String, List<GuildRequest>> requests = new ConcurrentHashMap<>();
    private final Map<UUID, GuildInvite> invites = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerSettings> playerSettings = new ConcurrentHashMap<>();
    private final Map<UUID, Long> playerGuildCurrency = new ConcurrentHashMap<>();

    private final Map<UUID, long[]> dailyBankUsage = new ConcurrentHashMap<>();
    private final Map<UUID, String> playerNameCache = new ConcurrentHashMap<>();
    private final LongAdder totalCacheHits = new LongAdder();
    private final LongAdder totalCacheMisses = new LongAdder();
    private volatile long lastCacheCleanup = System.currentTimeMillis();
    private static final long CACHE_CLEANUP_INTERVAL = 300000L;
    private static final long INVITE_EXPIRE_TIME = 600000L;
    private static final long REQUEST_EXPIRE_TIME = 600000L;
    private final Queue<Guild> pendingSaves = new ConcurrentLinkedQueue<>();

    private final Queue<String> pendingDeletes = new ConcurrentLinkedQueue<>();
    private final Queue<String[]> pendingRenames = new ConcurrentLinkedQueue<>();

    private final Set<Guild> queuedSaves = Collections.newSetFromMap(new ConcurrentHashMap<Guild, Boolean>());
    private final AtomicBoolean saveRunning = new AtomicBoolean(false);
    private final Object drainLock = new Object();
    private final Set<UUID> dirtyCurrency = ConcurrentHashMap.newKeySet();
    private final Set<UUID> dirtySettings = ConcurrentHashMap.newKeySet();
    private final List<Integer> taskIds = Collections.synchronizedList(new ArrayList<>());
    private volatile long cachedWeekendDay = -1L;
    private volatile boolean cachedWeekend = false;
    private volatile long lastInterestDay = -1L;

    private final Map<UUID, Long> joinCooldownUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> inviteCooldownUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> disbandCooldownUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> promoteCooldownUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> demoteCooldownUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> kickCooldownUntil = new ConcurrentHashMap<>();
    private final Map<Guild, Long> renameCooldownUntil = new ConcurrentHashMap<>();
    private final Map<Guild, Long> tagCooldownUntil = new ConcurrentHashMap<>();

    public GuildManager(GuildPlugin plugin)
    {
        this.plugin = plugin;
        startSaveQueue();
        startInviteCleanup();
        startInactiveKickTask();
        startDirtyFlush();
        startInterestTask();
    }

    private void startInterestTask()
    {
        int id = plugin.getServer().getScheduler().runTaskTimerAsynchronously(plugin, this::runInterestCheck, 1200L, 1200L).getTaskId();
        taskIds.add(id);
    }

    private void runInterestCheck()
    {
        if (plugin.getFeatureConfig() == null || !plugin.getFeatureConfig().isBankEnabled()) return;
        com.guild.config.BankConfig cfg = plugin.getBankConfig();
        if (cfg == null || !cfg.isInterestEnabled()) return;
        long today = java.time.LocalDate.now().toEpochDay();
        if (lastInterestDay == today) return;
        java.time.LocalTime target;
        try
        {
            target = java.time.LocalTime.parse(cfg.getInterestTime().trim());
        }
        catch (Exception e)
        {
            target = java.time.LocalTime.of(4, 0);
        }
        if (java.time.LocalTime.now().isBefore(target)) return;
        double rate = cfg.getInterestRate();
        if (rate <= 0.0) return;
        long cap = cfg.getMaxInterest();
        int paid = 0;
        for (Guild guild : guilds.values())
        {
            long balance = guild.getBank().getBalance();
            if (balance <= 0L) continue;
            long interest = (long) Math.floor(balance * rate);
            if (interest <= 0L) continue;
            if (cap > 0L && interest > cap) interest = cap;
            if (guild.getBank().deposit(interest))
            {
                guild.getBank().addDepositRecord("利息", interest);
                logActivity(guild, "INTEREST", null, "银行利息 +" + interest);
                scheduleSave(guild, true);
                paid++;
            }
        }
        lastInterestDay = today;
        if (paid > 0)
        {
            plugin.getLogger().info("已为 " + paid + " 个公会发放银行利息");
        }
    }

    public void logActivity(Guild guild, String type, UUID actorUuid, String detail)
    {
        if (guild == null) return;
        if (plugin.getGuildConfig() == null || !plugin.getGuildConfig().isActivityLogEnabled()) return;
        String actor = actorUuid == null ? "系统" : getPlayerNameCached(actorUuid);
        final GuildLogEntry entry = new GuildLogEntry(System.currentTimeMillis(), type, actor, detail);
        guild.addLog(entry, plugin.getGuildConfig().getActivityLogMaxRecords());
        final String guildName = guild.getName();
        try
        {
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> plugin.getDatabaseManager().insertGuildLog(guildName, entry));
        }
        catch (IllegalStateException ignored)
        {
        }
    }

    private void startDirtyFlush()
    {
        int id = plugin.getServer().getScheduler().runTaskTimerAsynchronously(plugin, this::flushDirtyData, 100L, 100L).getTaskId();
        taskIds.add(id);
    }

    private void flushDirtyData()
    {
        if (plugin.getDatabaseManager() == null) return;
        Iterator<UUID> currencyIt = dirtyCurrency.iterator();
        while (currencyIt.hasNext())
        {
            UUID uuid = currencyIt.next();
            currencyIt.remove();
            Long balance = playerGuildCurrency.get(uuid);
            if (balance == null) continue;
            try
            {
                plugin.getDatabaseManager().savePlayerCurrency(uuid, balance);
            }
            catch (Exception e)
            {
                plugin.getLogger().warning("Failed to save guild currency for " + uuid + ": " + e.getMessage());
            }
        }
        Iterator<UUID> settingsIt = dirtySettings.iterator();
        while (settingsIt.hasNext())
        {
            UUID uuid = settingsIt.next();
            settingsIt.remove();
            PlayerSettings settings = playerSettings.get(uuid);
            if (settings == null) continue;
            try
            {
                plugin.getDatabaseManager().savePlayerSettings(uuid, settings.isAllowInvites(), settings.isNotifyOnlineStatus());
            }
            catch (Exception e)
            {
                plugin.getLogger().warning("Failed to save player settings for " + uuid + ": " + e.getMessage());
            }
        }
    }

    public void cancelTasks()
    {
        synchronized (taskIds)
        {
            for (Integer id : taskIds)
            {
                plugin.getServer().getScheduler().cancelTask(id);
            }
            taskIds.clear();
        }
    }

    private void startInactiveKickTask()
    {
        if (plugin.getGuildConfig() == null) return;
        final int days = plugin.getGuildConfig().getAutoKickInactiveDays();
        if (days <= 0) return;
        final long threshold = days * 86400000L;
        int taskId = plugin.getServer().getScheduler().runTaskTimerAsynchronously(plugin, () ->
        {
            long now = System.currentTimeMillis();
            int removed = 0;
            for (Guild guild : guilds.values())
            {
                for (GuildMember member : new ArrayList<>(guild.getMembers().values()))
                {
                    UUID memberUuid = member.getUuid();
                    if (memberUuid.equals(guild.getOwner())) continue;
                    if (Bukkit.getPlayer(memberUuid) != null) continue;
                    long lastPlayed = plugin.getServer().getOfflinePlayer(memberUuid).getLastPlayed();
                    if (lastPlayed <= 0L || now - lastPlayed < threshold) continue;
                    guild.removeMember(memberUuid);
                    playerGuilds.remove(memberUuid);
                    removed++;
                    scheduleSave(guild, true);
                    logActivity(guild, "KICK_INACTIVE", null, "自动踢出不活跃成员 " + getPlayerNameCached(memberUuid));
                }
            }
            if (removed > 0)
            {
                plugin.getLogger().info("Auto-kicked " + removed + " inactive member(s) (inactive over " + days + " days)");
            }
        }, 12000L, 72000L).getTaskId();
        taskIds.add(taskId);
    }

    public String getPlayerNameCached(UUID uuid)
    {
        com.guild.cache.PlayerNameCache cache = plugin.getPlayerNameCache();
        if (cache != null)
        {
            return cache.getPlayerName(uuid);
        }
        String cached = playerNameCache.get(uuid);
        if (cached != null)
        {
            totalCacheHits.increment();
            return cached;
        }
        totalCacheMisses.increment();
        String name = plugin.getServer().getOfflinePlayer(uuid).getName();
        if (name != null && !name.isEmpty())
        {
            if (playerNameCache.size() >= 8192) playerNameCache.clear();
            playerNameCache.put(uuid, name);
        }
        cleanupCacheIfNeeded();
        return name != null ? name : "未知";
    }

    private void cleanupCacheIfNeeded()
    {
        long now = System.currentTimeMillis();
        if (now - lastCacheCleanup > CACHE_CLEANUP_INTERVAL)
        {
            lastCacheCleanup = now;
            playerNameCache.clear();
        }
    }

    private void startSaveQueue()
    {
        int taskId = plugin.getServer().getScheduler().runTaskTimerAsynchronously(plugin, () ->
        {
            if (saveRunning.compareAndSet(false, true))
            {
                try
                {
                    drainSaveQueue();
                }
                finally
                {
                    saveRunning.set(false);
                }
            }
        }, 100L, 200L).getTaskId();
        taskIds.add(taskId);
    }

    private void drainSaveQueue()
    {
        synchronized (drainLock)
        {
            String[] rename;
            while ((rename = pendingRenames.poll()) != null)
            {
                try
                {
                    plugin.getDatabaseManager().migrateGuildName(rename[0], rename[1]);
                }
                catch (Exception e)
                {
                    plugin.getLogger().warning("Failed to migrate guild name " + rename[0] + " -> " + rename[1] + ": " + e.getMessage());
                }
            }
            Guild guild;
            while ((guild = pendingSaves.poll()) != null)
            {
                queuedSaves.remove(guild);
                try
                {
                    plugin.getDatabaseManager().saveGuild(guild);
                }
                catch (Exception e)
                {
                    plugin.getLogger().warning("Failed to save guild " + guild.getName() + ": " + e.getMessage());
                }
            }
            String guildName;
            while ((guildName = pendingDeletes.poll()) != null)
            {
                try
                {
                    plugin.getDatabaseManager().deleteGuild(guildName);
                }
                catch (Exception e)
                {
                    plugin.getLogger().warning("Failed to delete guild " + guildName + ": " + e.getMessage());
                }
            }
        }
    }

    public void shutdown()
    {
        for (Guild guild : guilds.values())
        {
            scheduleSave(guild, true);
        }
        drainSaveQueue();
        flushDirtyData();
    }

    public void prepareReload()
    {
        drainSaveQueue();
        flushDirtyData();
        guilds.clear();
        guildsByTag.clear();
        playerGuilds.clear();
        playerGuildCurrency.clear();
        playerSettings.clear();
        requests.clear();
        invites.clear();
        dirtyCurrency.clear();
        dirtySettings.clear();
        queuedSaves.clear();
        joinCooldownUntil.clear();
        inviteCooldownUntil.clear();
        disbandCooldownUntil.clear();
        promoteCooldownUntil.clear();
        demoteCooldownUntil.clear();
        kickCooldownUntil.clear();
        renameCooldownUntil.clear();
        tagCooldownUntil.clear();
        dailyBankUsage.clear();
        lastInterestDay = -1L;
        cachedWeekendDay = -1L;
    }

    public void deleteGuildData(String guildName)
    {
        pendingDeletes.offer(guildName);
    }

    public void scheduleSavePublic(Guild guild) { scheduleSave(guild); }

    private void scheduleSave(Guild guild)
    {
        scheduleSave(guild, false);
    }

    private void scheduleSave(Guild guild, boolean force)
    {
        if (guild == null) return;
        if (!force && plugin.getFeatureConfig() != null && !plugin.getFeatureConfig().isAutoSaveEnabled()) return;
        if (guilds.get(guild.getName().toLowerCase()) != guild) return;
        if (!queuedSaves.add(guild)) return;
        pendingSaves.offer(guild);
    }

    private static long remainingSeconds(Long until)
    {
        if (until == null) return 0L;
        long left = until - System.currentTimeMillis();
        return left > 0L ? (left + 999L) / 1000L : 0L;
    }

    public long getJoinCooldownRemaining(UUID playerUuid)
    {
        return remainingSeconds(joinCooldownUntil.get(playerUuid));
    }

    public long getInviteCooldownRemaining(UUID playerUuid)
    {
        return remainingSeconds(inviteCooldownUntil.get(playerUuid));
    }

    public long getRenameCooldownRemaining(Guild guild)
    {
        return guild == null ? 0L : remainingSeconds(renameCooldownUntil.get(guild));
    }

    public long getTagCooldownRemaining(Guild guild)
    {
        return guild == null ? 0L : remainingSeconds(tagCooldownUntil.get(guild));
    }

    private void applyJoinCooldown(UUID playerUuid)
    {
        long seconds = plugin.getGuildConfig().getJoinCooldown();
        if (seconds <= 0L) return;
        joinCooldownUntil.put(playerUuid, System.currentTimeMillis() + seconds * 1000L);
    }

    private void clearJoinCooldown(UUID playerUuid)
    {
        joinCooldownUntil.remove(playerUuid);
    }

    private void startInviteCleanup()
    {
        int taskId = plugin.getServer().getScheduler().runTaskTimerAsynchronously(plugin, () ->
        {
            long now = System.currentTimeMillis();
            invites.entrySet().removeIf(entry -> now - entry.getValue().getInviteTime() > INVITE_EXPIRE_TIME);

            for (List<GuildRequest> requestList : requests.values())
            {
                requestList.removeIf(r -> now - r.getRequestTime() > REQUEST_EXPIRE_TIME);
            }
            requests.entrySet().removeIf(entry -> entry.getValue().isEmpty());

            joinCooldownUntil.entrySet().removeIf(entry -> entry.getValue() <= now);
            inviteCooldownUntil.entrySet().removeIf(entry -> entry.getValue() <= now);
            disbandCooldownUntil.entrySet().removeIf(entry -> entry.getValue() <= now);
            promoteCooldownUntil.entrySet().removeIf(entry -> entry.getValue() <= now);
            demoteCooldownUntil.entrySet().removeIf(entry -> entry.getValue() <= now);
            kickCooldownUntil.entrySet().removeIf(entry -> entry.getValue() <= now);
            renameCooldownUntil.entrySet().removeIf(entry -> entry.getValue() <= now);
            tagCooldownUntil.entrySet().removeIf(entry -> entry.getValue() <= now);
            long today = java.time.LocalDate.now().toEpochDay();
            dailyBankUsage.entrySet().removeIf(entry -> entry.getValue()[0] != today);
        }, 60000L, 60000L).getTaskId();
        taskIds.add(taskId);
    }

    public Guild createGuild(String name, Player player)
    {
        return createGuild(name, player, null);
    }

    public Guild createGuild(String name, Player player, String tag)
    {
        if (!player.hasPermission("guild.create"))
        {
            player.sendMessage(plugin.getMessage("guild.no-permission"));
            return null;
        }
        if (!isValidGuildName(name))
        {
            player.sendMessage(plugin.getMessage("guild.name-chars-invalid"));
            return null;
        }

        GuildCreateEvent createEvent = new GuildCreateEvent(player, name, tag);
        Bukkit.getPluginManager().callEvent(createEvent);
        if (createEvent.isCancelled()) return null;
        name = createEvent.getGuildName();
        if (!isValidGuildName(name)) return null;
        String key = name.toLowerCase();
        if (guilds.containsKey(key)) return null;
        if (playerGuilds.containsKey(player.getUniqueId())) return null;

        long disbandLeft = getDisbandCooldownRemaining(player.getUniqueId());
        if (disbandLeft > 0L)
        {
            player.sendMessage(plugin.getMessage("guild.cooldown-disband", "%seconds%", String.valueOf(disbandLeft)));
            return null;
        }
        boolean requiresMoney = plugin.getCurrencyConfig().isCreateRequiresMoney();
        long createCost = plugin.getCurrencyConfig().getCreateCost();
        if (requiresMoney && createCost > 0)
        {
            GuildCurrency.CurrencyType currencyType = plugin.getCurrencyConfig().getCurrencyType();
            if (!plugin.getGuildCurrency().withdraw(player.getUniqueId(), createCost, currencyType))
            {
                String currencyName = plugin.getGuildCurrency().formatAmount(createCost, currencyType);
                player.sendMessage(ChatColor.RED + "创建公会需要 " + currencyName);
                return null;
            }
        }
        Guild guild = new Guild(name, player.getUniqueId(), plugin);
        String eventTag = createEvent.getGuildTag();
        if (eventTag != null && !eventTag.trim().isEmpty())
        {
            String maxTag = sanitizeTag(eventTag);
            if (!maxTag.isEmpty()) guild.setTag(maxTag);
        }
        guilds.put(key, guild);
        indexTag(guild);
        playerGuilds.put(player.getUniqueId(), key);
        scheduleSave(guild, true);
        logActivity(guild, "CREATE", player.getUniqueId(), "创建公会");
        return guild;
    }

    public boolean isValidGuildName(String name)
    {
        if (name == null) return false;
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return false;
        com.guild.config.GuildConfig cfg = plugin.getGuildConfig();
        int min = cfg.getMinNameLength();
        int max = cfg.getMaxNameLength();
        if (trimmed.length() < min || trimmed.length() > max) return false;
        String regex = cfg.getNameRegex();
        if (regex != null && !regex.isEmpty())
        {
            try
            {
                if (!trimmed.matches(regex)) return false;
            }
            catch (Exception ignored)
            {
            }
        }
        for (String banned : cfg.getBannedNames())
        {
            if (banned != null && !banned.isEmpty() && trimmed.toLowerCase().contains(banned.toLowerCase())) return false;
        }
        return true;
    }

    private String sanitizeTag(String tag)
    {
        if (tag == null) return "";
        String clean = tag.replace("&", "").replace("\u00a7", "").trim();
        int maxLen = plugin.getGuildConfig().getMaxTagLength();
        if (clean.length() > maxLen) clean = clean.substring(0, maxLen);
        return clean;
    }

    private void indexTag(Guild guild)
    {
        String tag = guild.getTag();
        if (tag == null || tag.isEmpty()) return;
        guildsByTag.put(tag.toLowerCase(), guild);
    }

    private void unindexTag(Guild guild)
    {
        String tag = guild.getTag();
        if (tag == null || tag.isEmpty()) return;
        guildsByTag.remove(tag.toLowerCase(), guild);
    }

    public boolean renameGuild(String oldName, String newName, UUID operatorUuid)
    {
        if (oldName == null) return false;
        String oldKey = oldName.toLowerCase();
        Guild guild = guilds.get(oldKey);
        if (guild == null) return false;
        if (!guild.getOwner().equals(operatorUuid)) return false;
        String safeName = newName == null ? "" : newName.replace("&", "").replace("\u00a7", "").trim();
        if (!isValidGuildName(safeName)) return false;
        String newKey = safeName.toLowerCase();
        Guild occupied = guilds.get(newKey);
        if (occupied != null && occupied != guild) return false;
        if (safeName.equals(guild.getName())) return false;
        String storedOldName = guild.getName();

        long renameLeft = getRenameCooldownRemaining(guild);
        if (renameLeft > 0L)
        {
            Player operator = Bukkit.getPlayer(operatorUuid);
            if (operator != null) operator.sendMessage(plugin.getMessage("guild.cooldown-rename", "%seconds%", String.valueOf(renameLeft)));
            return false;
        }
        guilds.remove(oldKey);
        guild.setName(safeName);
        guilds.put(newKey, guild);
        indexTag(guild);
        for (UUID memberUuid : guild.getMembers().keySet())
        {
            playerGuilds.put(memberUuid, newKey);
        }

        List<GuildRequest> pendingRequests = requests.remove(oldKey);
        if (pendingRequests != null && !pendingRequests.isEmpty())
        {
            requests.put(newKey, pendingRequests);
        }
        for (Map.Entry<UUID, GuildInvite> entry : invites.entrySet())
        {
            GuildInvite inv = entry.getValue();
            if (inv.getGuildName().equalsIgnoreCase(oldKey))
            {
                entry.setValue(new GuildInvite(newKey, inv.getInviterUuid(), inv.getTargetUuid(), inv.getTargetName()));
            }
        }

        pendingRenames.offer(new String[]
        { storedOldName, safeName });

        long renameCooldown = plugin.getGuildConfig().getRenameCooldown();
        if (renameCooldown > 0L)
        {
            renameCooldownUntil.put(guild, System.currentTimeMillis() + renameCooldown * 1000L);
        }
        scheduleSave(guild, true);
        logActivity(guild, "RENAME", operatorUuid, storedOldName + " -> " + safeName);
        return true;
    }

    public int changeTag(Guild guild, String tag, UUID operatorUuid)
    {
        if (guild == null || !guild.hasPermission(operatorUuid, "settings")) return 1;
        if (!plugin.getFeatureConfig().isTagEnabled()) return 3;
        String sanitized = sanitizeTag(tag);
        if (sanitized.isEmpty()) return 4;
        long left = getTagCooldownRemaining(guild);
        if (left > 0L)
        {
            Player operator = Bukkit.getPlayer(operatorUuid);
            if (operator != null) operator.sendMessage(plugin.getMessage("guild.cooldown-tag", "%seconds%", String.valueOf(left)));
            return 2;
        }
        unindexTag(guild);
        guild.setTag(sanitized);
        indexTag(guild);
        long cooldown = plugin.getGuildConfig().getTagChangeCooldown();
        if (cooldown > 0L)
        {
            tagCooldownUntil.put(guild, System.currentTimeMillis() + cooldown * 1000L);
        }
        scheduleSave(guild);
        logActivity(guild, "TAG", operatorUuid, "标签修改为 " + sanitized);
        return 0;
    }

    public int changeTagColor(Guild guild, String color, UUID operatorUuid)
    {
        if (guild == null || !guild.hasPermission(operatorUuid, "settings")) return 1;
        if (!plugin.getFeatureConfig().isTagEnabled()) return 3;
        if (color == null) return 4;
        String normalized = color.startsWith("&") ? color.toLowerCase() : ("&" + color).toLowerCase();
        if (normalized.length() != 2) return 4;
        char code = normalized.charAt(1);
        if (!"0123456789abcdefklmnor".contains(String.valueOf(code))) return 4;
        List<String> allowed = plugin.getGuildConfig().getAllowedTagColors();
        if (allowed != null && !allowed.isEmpty())
        {
            boolean ok = false;
            for (String entry : allowed)
            {
                if (entry == null) continue;
                String trimmed = entry.trim().toLowerCase();
                if (trimmed.equals(normalized) || trimmed.equals(String.valueOf(code))) { ok = true; break; }
            }
            if (!ok) return 4;
        }
        guild.setTagColor(normalized);
        scheduleSave(guild);
        logActivity(guild, "TAG_COLOR", operatorUuid, "标签颜色修改为 " + normalized);
        return 0;
    }

    public boolean setMotd(Guild guild, String motd, UUID operatorUuid)
    {
        if (guild == null || !guild.hasPermission(operatorUuid, "settings")) return false;
        if (!plugin.getFeatureConfig().isMotdEnabled()) return false;
        if (motd == null) return false;
        String clean = motd.replace("\u00a7", "&").trim();
        if (clean.length() > plugin.getGuildConfig().getMaxMotdLength()) return false;
        guild.setMotd(clean);
        scheduleSave(guild);
        logActivity(guild, "MOTD", operatorUuid, clean.isEmpty() ? "清空公告" : "更新公告");
        return true;
    }

    public boolean disbandGuild(String name, UUID playerUuid)
    {
        if (name == null) return false;
        String key = name.toLowerCase();
        Guild guild = guilds.get(key);
        if (guild == null) return false;
        if (!guild.getOwner().equals(playerUuid)) return false;
        guilds.remove(key);
        unindexTag(guild);
        for (UUID memberUuid : guild.getMembers().keySet())
        {
            playerGuilds.remove(memberUuid);
        }

        recordDisbandCooldown(playerUuid);
        requests.remove(key);

        invites.entrySet().removeIf(entry -> entry.getValue().getGuildName().equals(key));

        queuedSaves.remove(guild);
        pendingSaves.removeIf(pending -> pending == guild);
        renameCooldownUntil.remove(guild);
        tagCooldownUntil.remove(guild);
        final String guildName = guild.getName();

        deleteGuildData(guildName);
        final GuildDisbandEvent event = new GuildDisbandEvent(guildName, Bukkit.getOfflinePlayer(playerUuid));
        dispatchEvent(event);
        return true;
    }

    private void dispatchEvent(org.bukkit.event.Event event)
    {
        if (Bukkit.isPrimaryThread())
        {
            Bukkit.getPluginManager().callEvent(event);
        }
        else
        {
            try
            {
                Bukkit.getScheduler().runTask(plugin, () -> Bukkit.getPluginManager().callEvent(event));
            }
            catch (IllegalStateException ignored)
            {
            }
        }
    }

    public Guild getGuild(String name)
    {
        if (name == null) return null;
        return guilds.get(name.toLowerCase());
    }

    public Guild getGuildByTag(String tag)
    {
        if (tag == null || tag.isEmpty()) return null;
        return guildsByTag.get(tag.toLowerCase());
    }

    public Guild getPlayerGuild(UUID playerUuid)
    {
        String guildName = playerGuilds.get(playerUuid);
        return guildName != null ? guilds.get(guildName) : null;
    }

    public boolean isInGuild(UUID playerUuid)
    {
        return playerGuilds.containsKey(playerUuid);
    }

    public void removePlayerFromGuild(UUID playerUuid)
    {
        playerGuilds.remove(playerUuid);
    }

    public boolean joinGuild(String name, Player player)
    {
        if (name == null) return false;
        Guild guild = guilds.get(name.toLowerCase());
        if (guild == null || !guild.canAddMember()) return false;

        if (playerGuilds.containsKey(player.getUniqueId())) return false;

        long joinLeft = getJoinCooldownRemaining(player.getUniqueId());
        if (joinLeft > 0L)
        {
            player.sendMessage(plugin.getMessage("guild.cooldown-join", "%seconds%", String.valueOf(joinLeft)));
            return false;
        }
        GuildJoinEvent joinEvent = new GuildJoinEvent(player, guild.getName());
        Bukkit.getPluginManager().callEvent(joinEvent);
        if (joinEvent.isCancelled()) return false;
        guild.addMember(player.getUniqueId(), GuildRole.MEMBER);
        playerGuilds.put(player.getUniqueId(), name.toLowerCase());
        invites.remove(player.getUniqueId());
        clearJoinCooldown(player.getUniqueId());
        inviteCooldownUntil.remove(player.getUniqueId());
        scheduleSave(guild);
        logActivity(guild, "JOIN", player.getUniqueId(), "加入公会");
        return true;
    }

    public boolean leaveGuild(UUID playerUuid)
    {
        String guildName = playerGuilds.get(playerUuid);
        if (guildName == null) return false;
        Guild guild = guilds.get(guildName);
        if (guild == null || guild.getOwner().equals(playerUuid)) return false;
        Player player = Bukkit.getPlayer(playerUuid);
        if (player != null)
        {
            GuildLeaveEvent leaveEvent = new GuildLeaveEvent(player, guild.getName());
            Bukkit.getPluginManager().callEvent(leaveEvent);
            if (leaveEvent.isCancelled()) return false;
        }
        guild.removeMember(playerUuid);
        playerGuilds.remove(playerUuid);

        applyJoinCooldown(playerUuid);
        scheduleSave(guild);
        logActivity(guild, "LEAVE", playerUuid, "离开公会");
        return true;
    }

    private void recordDisbandCooldown(UUID ownerUuid)
    {
        long seconds = plugin.getGuildConfig().getDisbandCooldown();
        if (seconds <= 0L) return;
        disbandCooldownUntil.put(ownerUuid, System.currentTimeMillis() + seconds * 1000L);
    }

    public long getDisbandCooldownRemaining(UUID ownerUuid)
    {
        return remainingSeconds(disbandCooldownUntil.get(ownerUuid));
    }

    public boolean kickMember(String guildName, UUID targetUuid, UUID operatorUuid)
    {
        Guild guild = guilds.get(guildName.toLowerCase());
        if (guild == null || operatorUuid == null || !guild.hasPermission(operatorUuid, "kick")) return false;
        GuildMember targetMember = guild.getMember(targetUuid);
        GuildMember operatorMember = guild.getMember(operatorUuid);
        if (targetMember == null || operatorMember == null) return false;

        if (targetUuid.equals(operatorUuid)) return false;
        if (targetMember.getRole() == GuildRole.OWNER) return false;
        if (!guild.getOwner().equals(operatorUuid)
            && targetMember.getRole().getLevel() >= operatorMember.getRole().getLevel()) return false;

        long kickLeft = remainingSeconds(kickCooldownUntil.get(operatorUuid));
        if (kickLeft > 0L)
        {
            Player operator = Bukkit.getPlayer(operatorUuid);
            if (operator != null) operator.sendMessage(plugin.getMessage("guild.cooldown-kick", "%seconds%", String.valueOf(kickLeft)));
            return false;
        }
        GuildKickEvent kickEvent = new GuildKickEvent(guild.getName(), targetUuid, Bukkit.getOfflinePlayer(operatorUuid));
        Bukkit.getPluginManager().callEvent(kickEvent);
        if (kickEvent.isCancelled()) return false;
        guild.removeMember(targetUuid);
        playerGuilds.remove(targetUuid);

        applyJoinCooldown(targetUuid);
        long kickCooldown = plugin.getGuildConfig().getKickCooldown();
        if (kickCooldown > 0L)
        {
            kickCooldownUntil.put(operatorUuid, System.currentTimeMillis() + kickCooldown * 1000L);
        }
        scheduleSave(guild);
        logActivity(guild, "KICK", operatorUuid, "踢出 " + getPlayerNameCached(targetUuid));
        return true;
    }

    public boolean promoteMember(String guildName, UUID targetUuid, UUID operatorUuid)
    {
        Guild guild = guilds.get(guildName.toLowerCase());
        if (guild == null || !guild.hasPermission(operatorUuid, "promote")) return false;
        GuildMember member = guild.getMember(targetUuid);
        if (member == null) return false;
        GuildRole newRole = member.getRole().promote();

        if (newRole == member.getRole()) return false;
        Player operator = Bukkit.getPlayer(operatorUuid);

        long left = remainingSeconds(promoteCooldownUntil.get(targetUuid));
        if (left > 0L)
        {
            if (operator != null) operator.sendMessage(plugin.getMessage("guild.cooldown-promote", "%seconds%", String.valueOf(left)));
            return false;
        }

        int maxOfficers = plugin.getGuildConfig().getMaxOfficers();
        if (maxOfficers > 0 && newRole == GuildRole.OFFICER && countOfficers(guild) >= maxOfficers)
        {
            if (operator != null) operator.sendMessage(plugin.getMessage("guild.officer-limit", "%max%", String.valueOf(maxOfficers)));
            return false;
        }
        member.setRole(newRole);
        long promoteCooldown = plugin.getGuildConfig().getPromoteCooldown();
        if (promoteCooldown > 0L)
        {
            promoteCooldownUntil.put(targetUuid, System.currentTimeMillis() + promoteCooldown * 1000L);
        }
        scheduleSave(guild);
        logActivity(guild, "PROMOTE", operatorUuid, "提升 " + getPlayerNameCached(targetUuid) + " 为 " + newRole.name());
        return true;
    }

    public boolean demoteMember(String guildName, UUID targetUuid, UUID operatorUuid)
    {
        Guild guild = guilds.get(guildName.toLowerCase());
        if (guild == null || !guild.hasPermission(operatorUuid, "demote")) return false;
        GuildMember member = guild.getMember(targetUuid);
        if (member == null) return false;
        GuildRole newRole = member.getRole().demote();

        if (newRole == member.getRole()) return false;
        Player operator = Bukkit.getPlayer(operatorUuid);

        long left = remainingSeconds(demoteCooldownUntil.get(targetUuid));
        if (left > 0L)
        {
            if (operator != null) operator.sendMessage(plugin.getMessage("guild.cooldown-demote", "%seconds%", String.valueOf(left)));
            return false;
        }

        if (targetUuid.equals(operatorUuid) && !plugin.getGuildConfig().isAllowSelfDemote())
        {
            if (operator != null) operator.sendMessage(plugin.getMessage("guild.self-demote"));
            return false;
        }
        GuildMember operatorMember = guild.getMember(operatorUuid);
        if (operatorMember != null && !guild.getOwner().equals(operatorUuid)
            && member.getRole().getLevel() >= operatorMember.getRole().getLevel())
        {
            if (operator != null) operator.sendMessage(plugin.getMessage("error.cannot-demote-higher-role"));
            return false;
        }
        member.setRole(newRole);
        long demoteCooldown = plugin.getGuildConfig().getDemoteCooldown();
        if (demoteCooldown > 0L)
        {
            demoteCooldownUntil.put(targetUuid, System.currentTimeMillis() + demoteCooldown * 1000L);
        }
        scheduleSave(guild);
        logActivity(guild, "DEMOTE", operatorUuid, "降级 " + getPlayerNameCached(targetUuid) + " 为 " + newRole.name());
        return true;
    }

    private static int countOfficers(Guild guild)
    {
        int count = 0;
        for (GuildMember member : guild.getMembers().values())
        {
            if (member.getRole() == GuildRole.OFFICER) count++;
        }
        return count;
    }

    public boolean transferOwnership(String guildName, UUID targetUuid, UUID ownerUuid)
    {
        if (guildName == null) return false;
        Guild guild = guilds.get(guildName.toLowerCase());
        if (guild == null || !guild.getOwner().equals(ownerUuid)) return false;
        if (targetUuid == null || targetUuid.equals(ownerUuid)) return false;
        GuildMember targetMember = guild.getMember(targetUuid);
        if (targetMember == null) return false;
        GuildMember ownerMember = guild.getMember(ownerUuid);
        if (ownerMember != null) ownerMember.setRole(GuildRole.OFFICER);
        targetMember.setRole(GuildRole.OWNER);
        guild.setOwner(targetUuid);
        scheduleSave(guild);
        logActivity(guild, "TRANSFER", ownerUuid, "转让会长给 " + getPlayerNameCached(targetUuid));
        return true;
    }

    public void addRequest(String guildName, UUID playerUuid, String playerName)
    {
        List<GuildRequest> requestList = requests.computeIfAbsent(guildName.toLowerCase(), k -> new CopyOnWriteArrayList<>());

        for (GuildRequest existing : requestList)
        {
            if (existing.getPlayerUuid().equals(playerUuid)) return;
        }
        requestList.add(new GuildRequest(playerUuid, playerName));
    }

    public List<GuildRequest> getRequests(String guildName)
    {
        return requests.getOrDefault(guildName.toLowerCase(), Collections.emptyList());
    }

    public boolean acceptRequest(String guildName, UUID playerUuid)
    {
        Guild guild = guilds.get(guildName.toLowerCase());
        if (guild == null || !guild.canAddMember()) return false;

        if (playerGuilds.containsKey(playerUuid)) return false;
        List<GuildRequest> requestList = requests.get(guildName.toLowerCase());
        if (requestList == null) return false;
        GuildRequest foundRequest = null;
        for (GuildRequest r : requestList)
        {
            if (r.getPlayerUuid().equals(playerUuid))
            {
                foundRequest = r;
                break;
            }
        }
        if (foundRequest == null) return false;

        long joinLeft = remainingSeconds(joinCooldownUntil.get(playerUuid));
        if (joinLeft > 0L)
        {
            Player applicant = Bukkit.getPlayer(playerUuid);
            if (applicant != null) applicant.sendMessage(plugin.getMessage("guild.cooldown-join", "%seconds%", String.valueOf(joinLeft)));
            return false;
        }

        requestList.remove(foundRequest);
        if (requestList.isEmpty())
        {
            requests.remove(guildName.toLowerCase());
        }
        Player player = Bukkit.getPlayer(playerUuid);
        if (player != null)
        {
            GuildJoinEvent joinEvent = new GuildJoinEvent(player, guild.getName());
            Bukkit.getPluginManager().callEvent(joinEvent);
            if (joinEvent.isCancelled())
            {
                requestList.add(foundRequest);
                requests.putIfAbsent(guildName.toLowerCase(), requestList);
                return false;
            }
        }
        guild.addMember(playerUuid, GuildRole.MEMBER);
        playerGuilds.put(playerUuid, guildName.toLowerCase());
        invites.remove(playerUuid);
        clearJoinCooldown(playerUuid);
        scheduleSave(guild);
        logActivity(guild, "JOIN", playerUuid, "申请通过加入公会");
        return true;
    }

    public boolean sendInvite(String guildName, UUID inviterUuid, UUID targetUuid, String targetName)
    {
        Guild guild = getGuild(guildName);
        if (guild == null || !guild.hasPermission(inviterUuid, "invite")) return false;
        Player inviter = Bukkit.getPlayer(inviterUuid);
        if (!guild.canAddMember())
        {
            if (inviter != null) inviter.sendMessage(plugin.getMessage("guild.invite-full"));
            return false;
        }
        if (playerGuilds.containsKey(targetUuid))
        {
            if (inviter != null) inviter.sendMessage(plugin.getMessage("guild.invite-already-in-guild"));
            return false;
        }
        PlayerSettings targetSettings = playerSettings.get(targetUuid);
        if (targetSettings != null && !targetSettings.isAllowInvites())
        {
            if (inviter != null) inviter.sendMessage(plugin.getMessage("guild.invite-disabled"));
            return false;
        }
        if (invites.containsKey(targetUuid))
        {
            if (inviter != null) inviter.sendMessage(plugin.getMessage("guild.invite-pending"));
            return false;
        }

        long left = remainingSeconds(inviteCooldownUntil.get(targetUuid));
        if (left > 0L)
        {
            if (inviter != null)
            {
                inviter.sendMessage(plugin.getMessage("guild.cooldown-invite", "%seconds%", String.valueOf(left))
                    .replace("%player%", targetName));
            }
            return false;
        }
        invites.put(targetUuid, new GuildInvite(guildName.toLowerCase(), inviterUuid, targetUuid, targetName));
        return true;
    }

    public boolean acceptInvite(UUID playerUuid)
    {
        GuildInvite invite = invites.get(playerUuid);
        if (invite == null) return false;
        long now = System.currentTimeMillis();
        if (now - invite.getInviteTime() > INVITE_EXPIRE_TIME)
        {
            invites.remove(playerUuid);
            return false;
        }
        if (playerGuilds.containsKey(playerUuid)) return false;
        Guild guild = getGuild(invite.getGuildName());
        if (guild == null || !guild.canAddMember()) return false;
        Player player = Bukkit.getPlayer(playerUuid);
        long joinLeft = remainingSeconds(joinCooldownUntil.get(playerUuid));
        if (joinLeft > 0L)
        {
            if (player != null) player.sendMessage(plugin.getMessage("guild.cooldown-join", "%seconds%", String.valueOf(joinLeft)));
            return false;
        }
        if (player != null)
        {
            GuildJoinEvent joinEvent = new GuildJoinEvent(player, guild.getName());
            Bukkit.getPluginManager().callEvent(joinEvent);
            if (joinEvent.isCancelled()) return false;
        }
        invites.remove(playerUuid);
        guild.addMember(playerUuid, GuildRole.MEMBER);
        playerGuilds.put(playerUuid, invite.getGuildName());
        clearJoinCooldown(playerUuid);
        scheduleSave(guild);
        logActivity(guild, "JOIN", playerUuid, "接受邀请加入公会");
        return true;
    }

    public boolean declineInvite(UUID playerUuid)
    {
        GuildInvite removed = invites.remove(playerUuid);
        if (removed == null) return false;

        long seconds = plugin.getGuildConfig().getInviteCooldown();
        if (seconds > 0L)
        {
            inviteCooldownUntil.put(playerUuid, System.currentTimeMillis() + seconds * 1000L);
        }
        return true;
    }

    public GuildInvite getInvite(UUID playerUuid)
    {
        return invites.get(playerUuid);
    }

    public Map<UUID, GuildInvite> getInvites()
    {
        return invites;
    }

    public void addExperience(UUID playerUuid, long amount)
    {
        if (amount <= 0) return;
        if (!plugin.getFeatureConfig().isExperienceEnabled() || !plugin.getFeatureConfig().isLevelEnabled()) return;
        String guildName = playerGuilds.get(playerUuid);
        if (guildName == null) return;
        Guild guild = guilds.get(guildName);
        if (guild == null) return;
        long finalAmount = amount;

        if (isWeekend())
        {
            double multiplier = plugin.getExperienceConfig().getWeekendMultiplier();
            if (multiplier > 1.0)
            {
                finalAmount = (long) (finalAmount * multiplier);
            }
        }
        double holidayMultiplier = plugin.getExperienceConfig().getHolidayMultiplier();
        if (holidayMultiplier != 1.0)
        {
            finalAmount = (long) (finalAmount * holidayMultiplier);
        }
        if (finalAmount <= 0) return;
        GuildMember member = guild.getMember(playerUuid);
        synchronized (guild)
        {
            long expLimit = plugin.getExperienceConfig().getDailyExpLimit();
            long granted = finalAmount;
            if (expLimit > 0)
            {
                long remaining = expLimit - guild.getDailyExperience();
                if (remaining <= 0) return;
                if (granted > remaining) granted = remaining;
            }
            if (granted <= 0) return;
            guild.addExperience(granted);
            if (member != null)
            {
                long contributionLimit = plugin.getExperienceConfig().getDailyContributionLimit();
                long contribution = granted;
                if (contributionLimit > 0)
                {
                    long remaining = contributionLimit - member.getDailyContribution();
                    contribution = remaining <= 0 ? 0L : Math.min(contribution, remaining);
                }
                if (contribution > 0) member.addContribution(contribution);
            }
        }
        scheduleSave(guild);
    }

    private boolean isWeekend()
    {
        long today = java.time.LocalDate.now().toEpochDay();
        if (today != cachedWeekendDay)
        {
            java.time.DayOfWeek day = java.time.LocalDate.now().getDayOfWeek();
            cachedWeekend = day == java.time.DayOfWeek.SATURDAY || day == java.time.DayOfWeek.SUNDAY;
            cachedWeekendDay = today;
        }
        return cachedWeekend;
    }

    public long getGuildBalance(String guildName)
    {
        Guild guild = getGuild(guildName);
        return guild != null ? guild.getBank().getBalance() : 0L;
    }

    private boolean hasRequiredBankRole(Guild guild, UUID playerUuid, String requiredRole)
    {
        if (requiredRole == null) return true;
        String key = requiredRole.trim().toUpperCase();
        if (key.isEmpty()) return true;
        GuildRole required;
        try
        {
            required = GuildRole.valueOf(key);
        }
        catch (IllegalArgumentException ignored)
        {
            return true;
        }
        GuildMember member = guild.getMember(playerUuid);
        if (member != null && member.getRole().getLevel() >= required.getLevel()) return true;
        Player player = Bukkit.getPlayer(playerUuid);
        if (player != null)
        {
            player.sendMessage(plugin.getMessage("bank.permission-required", "%role%", required.getDisplayName()));
        }
        return false;
    }

    private boolean reserveDailyBankUsage(UUID playerUuid, int index, long amount, long limit)
    {
        long today = java.time.LocalDate.now().toEpochDay();
        final boolean[] allowed = { false };
        dailyBankUsage.compute(playerUuid, (uuid, usage) ->
        {
            long[] current = usage;
            if (current == null || current[0] != today)
            {
                current = new long[]
                { today, 0L, 0L };
            }
            if (current[index] + amount <= limit)
            {
                current[index] += amount;
                allowed[0] = true;
            }
            return current;
        });
        return allowed[0];
    }

    private void releaseDailyBankUsage(UUID playerUuid, int index, long amount)
    {
        dailyBankUsage.computeIfPresent(playerUuid, (uuid, usage) ->
        {
            usage[index] = Math.max(0L, usage[index] - amount);
            return usage;
        });
    }

    public boolean depositToBank(String guildName, UUID playerUuid, long amount)
    {
        if (amount <= 0L) return false;
        if (!plugin.getFeatureConfig().isBankEnabled()) return false;
        Guild guild = getGuild(guildName);
        if (guild == null || !guild.isMember(playerUuid)) return false;
        com.guild.config.BankConfig bankConfig = plugin.getBankConfig();
        if (bankConfig == null) return false;

        if (!hasRequiredBankRole(guild, playerUuid, bankConfig.getDepositPermission())) return false;

        long maxDeposit = bankConfig.getMaxDeposit();
        if (maxDeposit > 0 && amount > maxDeposit) return false;

        long maxBalance = bankConfig.getMaxBalance();
        if (maxBalance > 0 && guild.getBank().getBalance() + amount > maxBalance) return false;

        long dailyLimit = bankConfig.getDailyDepositLimit();
        if (dailyLimit > 0 && !reserveDailyBankUsage(playerUuid, 1, amount, dailyLimit)) return false;

        GuildCurrency.CurrencyType currencyType = plugin.getCurrencyConfig().getCurrencyType();
        if (!plugin.getGuildCurrency().withdraw(playerUuid, amount, currencyType))
        {
            if (dailyLimit > 0) releaseDailyBankUsage(playerUuid, 1, amount);
            return false;
        }

        double tax = bankConfig.getDepositTax();
        long net = amount;
        if (tax > 0)
        {
            net = (long) (amount * (1.0 - Math.min(tax, 1.0)));
        }
        if (net <= 0 || !guild.getBank().deposit(net))
        {
            plugin.getGuildCurrency().deposit(playerUuid, amount, currencyType);
            if (dailyLimit > 0) releaseDailyBankUsage(playerUuid, 1, amount);
            return false;
        }
        guild.getBank().addDepositRecord(getPlayerNameCached(playerUuid), net);
        logLargeTransaction(bankConfig, playerUuid, guild.getName(), "DEPOSIT", amount, net);
        scheduleSave(guild);
        logActivity(guild, "BANK_DEPOSIT", playerUuid, "存入 " + net);
        return true;
    }

    public boolean withdrawFromBank(String guildName, UUID playerUuid, long amount)
    {
        if (amount <= 0L) return false;
        if (!plugin.getFeatureConfig().isBankEnabled()) return false;
        Guild guild = getGuild(guildName);
        if (guild == null || !guild.isMember(playerUuid) || !guild.hasPermission(playerUuid, "withdraw")) return false;
        com.guild.config.BankConfig bankConfig = plugin.getBankConfig();
        if (bankConfig == null) return false;

        if (!hasRequiredBankRole(guild, playerUuid, bankConfig.getWithdrawPermission())) return false;

        long maxWithdraw = bankConfig.getMaxWithdraw();
        if (maxWithdraw > 0 && amount > maxWithdraw) return false;

        long minBalance = bankConfig.getMinBalance();
        if (guild.getBank().getBalance() - amount < minBalance) return false;

        long dailyLimit = bankConfig.getDailyWithdrawLimit();
        if (dailyLimit > 0 && !reserveDailyBankUsage(playerUuid, 2, amount, dailyLimit)) return false;

        double tax = bankConfig.getWithdrawTax();
        long net = amount;
        if (tax > 0)
        {
            net = (long) (amount * (1.0 - Math.min(tax, 1.0)));
        }
        if (net <= 0 || !guild.getBank().withdraw(amount))
        {
            if (dailyLimit > 0) releaseDailyBankUsage(playerUuid, 2, amount);
            return false;
        }
        boolean paid = plugin.getGuildCurrency().deposit(playerUuid, net, plugin.getCurrencyConfig().getCurrencyType());
        if (!paid)
        {
            guild.getBank().deposit(amount);
            if (dailyLimit > 0) releaseDailyBankUsage(playerUuid, 2, amount);
            return false;
        }
        guild.getBank().addWithdrawRecord(getPlayerNameCached(playerUuid), amount);
        logLargeTransaction(bankConfig, playerUuid, guildName, "WITHDRAW", amount, net);
        scheduleSave(guild);
        logActivity(guild, "BANK_WITHDRAW", playerUuid, "取出 " + amount);
        return true;
    }

    public long getPlayerGuildCurrency(UUID playerUuid)
    {
        return playerGuildCurrency.getOrDefault(playerUuid, 0L);
    }

    private void logLargeTransaction(com.guild.config.BankConfig bankConfig, UUID playerUuid, String guildName, String action, long gross, long net)
    {
        if (bankConfig == null || !bankConfig.isLogLargeTransactions()) return;
        long threshold = bankConfig.getLargeTransactionThreshold();
        if (threshold <= 0L || gross < threshold) return;
        plugin.getLogger().info("[GuildBank] " + action + " " + getPlayerNameCached(playerUuid)
            + " guild=" + guildName + " amount=" + gross + " actual=" + net);
    }

    public boolean depositPlayerGuildCurrency(UUID playerUuid, long amount)
    {
        if (amount <= 0L) return false;
        final long maxBalance = plugin.getCurrencyConfig().getMaxBalance();

        playerGuildCurrency.compute(playerUuid, (uuid, current) ->
        {
            long base = current == null ? 0L : current;
            long next = base + amount;
            if (maxBalance > 0 && next > maxBalance)
            {
                next = Math.max(base, maxBalance);
            }
            return next;
        });
        markCurrencyDirty(playerUuid);
        return true;
    }

    public boolean withdrawPlayerGuildCurrency(UUID playerUuid, long amount)
    {
        if (amount <= 0L) return false;
        while (true)
        {
            Long current = playerGuildCurrency.get(playerUuid);
            long cur = current != null ? current : 0L;
            if (cur < amount) return false;
            if (playerGuildCurrency.replace(playerUuid, cur, cur - amount)) break;
        }
        markCurrencyDirty(playerUuid);
        return true;
    }

    public boolean setPlayerGuildCurrency(UUID playerUuid, long amount)
    {
        if (amount < 0L) return false;
        playerGuildCurrency.put(playerUuid, amount);
        markCurrencyDirty(playerUuid);
        return true;
    }

    private void markCurrencyDirty(UUID playerUuid)
    {
        dirtyCurrency.add(playerUuid);
    }

    public void loadPlayerCurrencyBalances(Map<UUID, Long> balances)
    {
        playerGuildCurrency.putAll(balances);
    }

    public void ensurePlayerCurrencyRow(UUID playerUuid)
    {
        if (playerGuildCurrency.containsKey(playerUuid)) return;
        try
        {
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () ->
            {
                long initial = plugin.getCurrencyConfig().getInitialBalance();
                long balance = plugin.getDatabaseManager().ensurePlayerCurrency(playerUuid, initial);
                if (playerGuildCurrency.putIfAbsent(playerUuid, balance) != null)
                {
                    markCurrencyDirty(playerUuid);
                }
            });
        }
        catch (IllegalStateException ignored)
        {
        }
    }

    public boolean upgradeGuild(String guildName, UUID playerUuid)
    {
        if (guildName == null) return false;
        if (!plugin.getFeatureConfig().isLevelEnabled()) return false;
        Guild guild = guilds.get(guildName.toLowerCase());

        int maxLevel = plugin.getGuildConfig().getMaxLevel();
        if (guild == null || !guild.getOwner().equals(playerUuid) || guild.getLevel() >= maxLevel) return false;
        GuildCurrency.CurrencyType currencyType = plugin.getCurrencyConfig().getCurrencyType();
        long cost = plugin.getCurrencyConfig().getLevelUpCost(guild.getLevel());
        if (!plugin.getGuildCurrency().withdraw(playerUuid, cost, currencyType)) return false;
        int oldLevel = guild.getLevel();
        guild.setLevel(oldLevel + 1);

        dispatchEvent(new GuildLevelUpEvent(guild.getName(), oldLevel, guild.getLevel()));
        scheduleSave(guild);
        logActivity(guild, "UPGRADE", playerUuid, "公会升级 Lv." + oldLevel + " -> Lv." + guild.getLevel());
        return true;
    }

    public long getUpgradeCost(String guildName)
    {
        Guild guild = getGuild(guildName);
        if (guild == null) return -1L;
        return plugin.getCurrencyConfig().getLevelUpCost(guild.getLevel());
    }

    public boolean addExperienceWithCurrency(String guildName, UUID playerUuid)
    {
        if (guildName == null) return false;
        if (!plugin.getFeatureConfig().isLevelEnabled()) return false;
        Guild guild = guilds.get(guildName.toLowerCase());
        if (guild == null || !guild.isMember(playerUuid)) return false;
        GuildCurrency.CurrencyType currencyType = plugin.getCurrencyConfig().getCurrencyType();
        long cost = plugin.getCurrencyConfig().getExperienceCost();
        int expAmount = plugin.getCurrencyConfig().getExperienceAmount();
        if (expAmount <= 0 || !plugin.getGuildCurrency().withdraw(playerUuid, cost, currencyType)) return false;
        guild.addExperience(expAmount);
        GuildMember member = guild.getMember(playerUuid);
        if (member != null)
        {
            member.addContribution(expAmount);
        }
        logActivity(guild, "EXP_BUY", playerUuid, "购买公会经验 +" + expAmount);
        scheduleSave(guild);
        return true;
    }

    public PlayerSettings getPlayerSettings(UUID playerUuid)
    {
        return playerSettings.computeIfAbsent(playerUuid, PlayerSettings::new);
    }

    public boolean togglePlayerInvites(UUID playerUuid)
    {
        PlayerSettings settings = getPlayerSettings(playerUuid);
        settings.toggleInvites();
        dirtySettings.add(playerUuid);
        return settings.isAllowInvites();
    }

    public boolean togglePlayerNotify(UUID playerUuid)
    {
        PlayerSettings settings = getPlayerSettings(playerUuid);
        settings.toggleNotify();
        dirtySettings.add(playerUuid);
        return settings.isNotifyOnlineStatus();
    }

    public void loadPlayerSettings(Map<UUID, boolean[]> data)
    {
        data.forEach((uuid, flags) ->
        {
            PlayerSettings settings = new PlayerSettings(uuid);
            settings.setAllowInvites(flags[0]);
            settings.setNotifyOnlineStatus(flags[1]);
            playerSettings.put(uuid, settings);
        });
    }

    public Map<String, Guild> getGuilds()
    {
        return guildsView;
    }

    public void addGuild(Guild guild)
    {
        guilds.put(guild.getName().toLowerCase(), guild);
        indexTag(guild);
        for (UUID memberUuid : guild.getMembers().keySet())
        {
            playerGuilds.put(memberUuid, guild.getName().toLowerCase());
        }
    }

    public Map<UUID, String> getPlayerGuilds()
    {
        return Collections.unmodifiableMap(playerGuilds);
    }

    public void clearAllDailyData()
    {
        for (Guild guild : guilds.values())
        {
            guild.setDailyExperience(0L);
            for (GuildMember member : guild.getMembers().values())
            {
                member.setDailyContribution(0L);
            }
            scheduleSave(guild);
        }
        dailyBankUsage.clear();
    }

    public static class GuildRequest
    {
        private final UUID playerUuid;
        private final String playerName;
        private final long requestTime;

        public GuildRequest(UUID playerUuid, String playerName)
        {
            this.playerUuid = playerUuid;
            this.playerName = playerName;
            this.requestTime = System.currentTimeMillis();
        }

        public UUID getPlayerUuid() { return playerUuid; }
        public String getPlayerName() { return playerName; }
        public long getRequestTime() { return requestTime; }
    }

    public static class GuildInvite
    {
        private final String guildName;
        private final UUID inviterUuid;
        private final UUID targetUuid;
        private final String targetName;
        private final long inviteTime;

        public GuildInvite(String guildName, UUID inviterUuid, UUID targetUuid, String targetName)
        {
            this.guildName = guildName;
            this.inviterUuid = inviterUuid;
            this.targetUuid = targetUuid;
            this.targetName = targetName;
            this.inviteTime = System.currentTimeMillis();
        }

        public String getGuildName() { return guildName; }
        public UUID getInviterUuid() { return inviterUuid; }
        public UUID getTargetUuid() { return targetUuid; }
        public String getTargetName() { return targetName; }
        public long getInviteTime() { return inviteTime; }
    }
}
