package com.guild.commands;
import com.guild.GuildPlugin;
import com.guild.currency.GuildCurrency;
import com.guild.gui.GuildBankGUI;
import com.guild.gui.GuildGUI;
import com.guild.guild.Guild;
import com.guild.guild.GuildManager;
import com.guild.guild.GuildMember;
import com.guild.guild.GuildPermission;
import com.guild.guild.GuildRole;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import java.util.*;
import java.util.stream.Collectors;

public class GuildCommand implements CommandExecutor
{
    private final GuildPlugin plugin;

    private final GuildManager guildManager;

    private final Map<UUID, String> pendingDeleteConfirm = new HashMap<>();

    public GuildCommand(GuildPlugin guildPlugin)
    {
        this.plugin = guildPlugin;
        this.guildManager = guildPlugin.getGuildManager();
    }

@Override
public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args)
    {
        if (args.length > 0 && "reload".equalsIgnoreCase(args[0]))
        {
            if (!sender.hasPermission("guild.admin"))
            {
                sender.sendMessage(ChatColor.RED + "你没有权限使用此命令");
                return true;
            }
            String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
            if (subArgs.length >= 1 && "database".equalsIgnoreCase(subArgs[0]))
            {
                plugin.reloadAll();
                plugin.getDatabaseManager().reload();
                sender.sendMessage(ChatColor.GREEN + "配置文件及数据库已全部重载");
            }
            else
            {
                plugin.reloadAll();
                sender.sendMessage(ChatColor.GREEN + "插件已完整重载（配置、语言、货币系统、GUI设置）");
                sender.sendMessage(ChatColor.GRAY + "提示: 如修改了数据库连接信息，请使用 /guild reload database");
            }
            return true;
        }
        if (!(sender instanceof Player))
        {
            sender.sendMessage("此命令只能由玩家执行");
            return true;
        }
        Player player = (Player) sender;
        if (args.length == 0)
        {
            sendHelp(player);
            return true;
        }
        String subCmd = args[0].toLowerCase();
        String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
        switch (subCmd)
        {
            case "help": sendHelp(player);
            break;
            case "create": handleCreate(player, subArgs);
            break;
            case "join": handleJoin(player, subArgs);
            break;
            case "leave": handleLeave(player);
            break;
            case "info": handleInfo(player);
            break;
            case "list": handleList(player);
            break;
            case "listguilds": handleListGuilds(player);
            break;
            case "online": handleOnline(player);
            break;
            case "invite": handleInvite(player, subArgs);
            break;
            case "accept": handleAccept(player, subArgs);
            break;
            case "decline": handleDecline(player);
            break;
            case "kick": handleKick(player, subArgs);
            break;
            case "promote": handlePromote(player, subArgs);
            break;
            case "demote": handleDemote(player, subArgs);
            break;
            case "transfer": handleTransfer(player, subArgs);
            break;
            case "disband": handleDisband(player);
            break;
            case "tag": handleTag(player, subArgs);
            break;
            case "tagcolor": handleTagColor(player, subArgs);
            break;
            case "motd": handleMotd(player, subArgs);
            break;
            case "chat": handleChat(player, subArgs);
            break;
            case "officerchat":handleOfficerChat(player, subArgs);
            break;
            case "top": handleTop(player, subArgs);
            break;
            case "log": handleLog(player, subArgs);
            break;
            case "version": handleVersion(player);
            break;
            case "checkupdate": handleCheckUpdate(player);
            break;
            case "requests": handleRequests(player, subArgs);
            break;
            case "member": handleMember(player, subArgs);
            break;
            case "settings": handleSettings(player, subArgs);
            break;
            case "permission": handlePermission(player, subArgs);
            break;
            case "party": handleParty(player);
            break;
            case "rename": handleRename(player, subArgs);
            break;
            case "gexp": handleGExp(player, subArgs);
            break;
            case "slevel": handleSLevel(player, subArgs);
            break;
            case "clxplev": handleClxpLev(player, subArgs);
            break;
            case "delete": handleDelete(player, subArgs);
            break;
            case "reload": handleReload(player, subArgs);
            break;
            case "balance": handleBalance(player);
            break;
            case "bank": handleOpenBank(player);
            break;
            case "deposit": handleDeposit(player, subArgs);
            break;
            case "withdraw": handleWithdraw(player, subArgs);
            break;
            case "upgrade": handleUpgrade(player, subArgs);
            break;
            case "mute": handleMute(player, subArgs);
            break;
            case "unmute": handleUnmute(player, subArgs);
            break;
            default: sendHelp(player);
            break;
        }
        return true;
    }

    private int parseIntOrDefault(String input, int def)
    {
        if (input == null) return def;
        try
        {
            int value = Integer.parseInt(input);
            return value > 0 ? value : def;
        }
        catch (NumberFormatException e)
        {
            return def;
        }
    }

    private UUID findMemberUuid(Guild guild, String name)
    {
        if (guild == null || name == null) return null;
        Player online = Bukkit.getPlayerExact(name);
        if (online != null && guild.isMember(online.getUniqueId())) return online.getUniqueId();
        for (Map.Entry<UUID, GuildMember> entry : guild.getMembers().entrySet())
        {
            UUID uuid = entry.getKey();
            GuildMember member = entry.getValue();
            String cached = guildManager.getPlayerNameCached(uuid);
            if (cached != null && cached.equalsIgnoreCase(name)) return uuid;
            if (member.getNickname() != null && member.getNickname().equalsIgnoreCase(name)) return uuid;
            Player p = Bukkit.getPlayer(uuid);
            if (p != null && p.getName().equalsIgnoreCase(name)) return uuid;
        }
        return null;
    }

    private void sendHelp(Player player)
    {
        player.sendMessage(ChatColor.GOLD + "--------------------公会---------------------");
        player.sendMessage(ChatColor.WHITE + "/guild leave" + ChatColor.GRAY + " - 离开你的公会");
        player.sendMessage(ChatColor.WHITE + "/guild list" + ChatColor.GRAY + " - 查看公会中的成员");
        player.sendMessage(ChatColor.WHITE + "/guild listguilds" + ChatColor.GRAY + " - 查看所有公会");
        player.sendMessage(ChatColor.WHITE + "/guild create <公会> [标签]" + ChatColor.GRAY + " - 创建公会");
        player.sendMessage(ChatColor.WHITE + "/guild tag <标签>" + ChatColor.GRAY + " - 设置公会标签");
        player.sendMessage(ChatColor.WHITE + "/guild join <公会>" + ChatColor.GRAY + " - 请求加入一个公会");
        player.sendMessage(ChatColor.WHITE + "/guild info" + ChatColor.GRAY + " - 查看你的公会信息");
        player.sendMessage(ChatColor.WHITE + "/guild motd help" + ChatColor.GRAY + " - 显示公会公告帮助");
        player.sendMessage(ChatColor.WHITE + "/guild settings <属性> <值>" + ChatColor.GRAY + " - 修改公会设置");
        player.sendMessage(ChatColor.WHITE + "/guild tagcolor <颜色序号>" + ChatColor.GRAY + " - 设置公会标签颜色");
        player.sendMessage(ChatColor.WHITE + "/guild accept <玩家>" + ChatColor.GRAY + " - 接受公会邀请/申请");
        player.sendMessage(ChatColor.WHITE + "/guild transfer <成员>" + ChatColor.GRAY + " - 转让公会会长");
        player.sendMessage(ChatColor.WHITE + "/guild party" + ChatColor.GRAY + " - 向公会在线玩家发起组队邀请");
        player.sendMessage(ChatColor.WHITE + "/guild role help" + ChatColor.GRAY + " - 显示公会职位帮助");
        player.sendMessage(ChatColor.WHITE + "/guild log <页码>" + ChatColor.GRAY + " - 查看公会日志");
        player.sendMessage(ChatColor.WHITE + "/guild version" + ChatColor.GRAY + " - 查看插件版本信息");
        player.sendMessage(ChatColor.WHITE + "/guild requests <页码>" + ChatColor.GRAY + " - 查看公会申请列表");
        player.sendMessage(ChatColor.WHITE + "/guild promote <玩家>" + ChatColor.GRAY + " - 提升公会成员职位");
        player.sendMessage(ChatColor.WHITE + "/guildofficerchat <聊天>" + ChatColor.GRAY + " - 发送聊天信息至公会管理频道");
        player.sendMessage(ChatColor.WHITE + "/guild top <页码>" + ChatColor.GRAY + " - 查看今天公会经验贡献排行榜");
        player.sendMessage(ChatColor.WHITE + "/guild member <成员>" + ChatColor.GRAY + " - 查看公会成员信息");
        player.sendMessage(ChatColor.WHITE + "/guild disband" + ChatColor.GRAY + " - 解散公会");
        player.sendMessage(ChatColor.WHITE + "/guild chat <聊天>" + ChatColor.GRAY + " - 公会聊天");
        player.sendMessage(ChatColor.WHITE + "/guild permission" + ChatColor.GRAY + " - 设置公会权限");
        player.sendMessage(ChatColor.WHITE + "/guild demote <玩家>" + ChatColor.GRAY + " - 降低公会成员职位");
        player.sendMessage(ChatColor.WHITE + "/guild kick <玩家> <原因>" + ChatColor.GRAY + " - 从公会中踢出一名玩家");
        player.sendMessage(ChatColor.WHITE + "/guild rename <新名称>" + ChatColor.GRAY + " - 重命名你的公会名称(需审核)");
        player.sendMessage(ChatColor.WHITE + "/guildonline" + ChatColor.GRAY + " - 查看公会中在线的成员");
        player.sendMessage(ChatColor.WHITE + "/guild invite <玩家>" + ChatColor.GRAY + " - 邀请玩家加入到你的公会");
        player.sendMessage(ChatColor.WHITE + "/guild upgrade <bexp50 | upgrade>" + ChatColor.GRAY + " - 购买经验或直接升级公会");
        player.sendMessage(ChatColor.WHITE + "/guild mute <玩家> <时间>" + ChatColor.GRAY + " - 禁言公会成员(管理员以上)");
        player.sendMessage(ChatColor.WHITE + "/guild unmute <玩家>" + ChatColor.GRAY + " - 解除公会成员禁言(管理员以上)");
        player.sendMessage(ChatColor.WHITE + "/guild bank" + ChatColor.GRAY + " - 打开公会银行GUI");
        player.sendMessage(ChatColor.WHITE + "/guildgui bank" + ChatColor.GRAY + " - 打开公会银行GUI");
        player.sendMessage(ChatColor.WHITE + "/guild balance" + ChatColor.GRAY + " - 查看公会银行余额");
        player.sendMessage(ChatColor.WHITE + "/guild deposit <金额>" + ChatColor.GRAY + " - 向公会银行存入资金");
        player.sendMessage(ChatColor.WHITE + "/guild withdraw <金额>" + ChatColor.GRAY + " - 从公会银行取出资金");
        if (player.hasPermission("guild.admin"))
        {
            player.sendMessage(ChatColor.RED + "-----------------公会ADMIN------------------");
            player.sendMessage(ChatColor.WHITE + "/guild gexp <公会> <数量>" + ChatColor.GRAY + " - 给予指定公会经验");
            player.sendMessage(ChatColor.WHITE + "/guild slevel <公会> <数量>" + ChatColor.GRAY + " - 设置指定公会等级");
            player.sendMessage(ChatColor.WHITE + "/guild clxplev <公会>" + ChatColor.GRAY + " - 将公会等级和经验清0");
            player.sendMessage(ChatColor.WHITE + "/guild delete <公会>" + ChatColor.GRAY + " - 强制删除一个公会(需确认操作)");
            player.sendMessage(ChatColor.WHITE + "/guild delete confirm" + ChatColor.GRAY + " - 确认删除");
            player.sendMessage(ChatColor.WHITE + "/guild checkupdate" + ChatColor.GRAY + " - 立即检查插件更新");
            player.sendMessage(ChatColor.WHITE + "/guild reload" + ChatColor.GRAY + " - 重载插件配置文件");
            player.sendMessage(ChatColor.WHITE + "/guild reload database" + ChatColor.GRAY + " - 重载数据库");
        }
        player.sendMessage(ChatColor.GOLD + "--------------------------------------------");
    }

    private void handleCreate(Player player, String[] args)
    {
        if (args.length < 2)
        {
            player.sendMessage(ChatColor.RED + "用法: /guild create <公会名称> [标签]");
            return;
        }
        if (!player.hasPermission("guild.create"))
        {
            player.sendMessage(ChatColor.RED + "你没有权限创建公会");
            return;
        }
        if (guildManager.isInGuild(player.getUniqueId()))
        {
            player.sendMessage(ChatColor.RED + "你已经在一个公会中了");
            return;
        }
        String name = args[1];
        int minLen = plugin.getGuildConfig().getMinNameLength();
        int maxLen = plugin.getGuildConfig().getMaxNameLength();
        if (name.length() < minLen || name.length() > maxLen)
        {
            player.sendMessage(ChatColor.RED + "公会名称长度必须在 " + minLen + " 到 " + maxLen + " 之间");
            return;
        }

        String regex = plugin.getGuildConfig().getNameRegex();
        if (regex != null && !regex.isEmpty() && !name.matches(regex))
        {
            player.sendMessage(ChatColor.RED + "公会名称包含非法字符");
            return;
        }
        for (String banned : plugin.getGuildConfig().getBannedNames())
        {
            if (name.toLowerCase().contains(banned.toLowerCase()))
            {
                player.sendMessage(ChatColor.RED + "该公会名称不被允许");
                return;
            }
        }
        String tag = "";
        if (args.length >= 3)
        {
            tag = args[2];
            int maxTagLen = plugin.getGuildConfig().getMaxTagLength();
            if (tag.length() > maxTagLen)
            {
                player.sendMessage(ChatColor.RED + "标签长度不能超过 " + maxTagLen + " 个字符");
                return;
            }
        }

        Guild guild = guildManager.createGuild(name, player, tag.isEmpty() ? null : tag);
        if (guild == null)
        {
            if (guildManager.getGuild(name) != null)
            {
                player.sendMessage(plugin.getMessage("guild.name-exists"));
            }
            else
            {
                player.sendMessage(plugin.getMessage("guild.create-failed"));
            }
            return;
        }
        player.sendMessage(plugin.getMessage("guild.created").replace("%name%", guild.getName()));
        if (!tag.isEmpty())
        {
            player.sendMessage(plugin.getMessage("guild.tag-updated").replace("%tag%", guild.getTag()));
        }
    }

    private void handleJoin(Player player, String[] args)
                        {
                            if (args.length < 2)
                            {
                                player.sendMessage(ChatColor.RED + "用法: /guild join <公会名称>");
                                return;
                            }
                            if (guildManager.isInGuild(player.getUniqueId()))
                            {
                                player.sendMessage(ChatColor.RED + "你已经在一个公会中了");
                                return;
                            }
                            String name = args[1];
                            Guild guild = guildManager.getGuild(name);
                            if (guild == null || (!guild.isPublicGuild() && !player.hasPermission("guild.admin")))
                            {
                                player.sendMessage(plugin.getMessage("guild.guild-not-found"));
                                return;
                            }
                            if (!guild.canAddMember())
                            {
                                player.sendMessage(plugin.getMessage("guild.invite-full"));
                                return;
                            }
                            guildManager.addRequest(guild.getName(), player.getUniqueId(), player.getDisplayName());
                            player.sendMessage(plugin.getMessage("guild.request-sent").replace("%name%", guild.getName()));
                            for (UUID memberUuid : guild.getMembers().keySet())
                            {
                                Player onlineMember = Bukkit.getPlayer(memberUuid);
                                if (onlineMember == null || !onlineMember.isOnline()) continue;
                                GuildMember gm = guild.getMember(memberUuid);
                                if (gm == null || (gm.getRole() != GuildRole.OFFICER && gm.getRole() != GuildRole.OWNER)) continue;
                                onlineMember.sendMessage(plugin.getMessage("guild.join-request").replace("%player%", player.getDisplayName()).replace("%name%", guild.getName()));
                            }
                        }

                            private void handleLeave(Player player)
                            {
                                if (!guildManager.leaveGuild(player.getUniqueId()))
                                {
                                    player.sendMessage(ChatColor.RED + "你不在任何公会中，或者你是会长无法离开");
                                    return;
                                }
                                player.sendMessage(ChatColor.GREEN + "你已离开公会");
                            }

                            private void handleInfo(Player player)
                            {
                                Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                if (guild == null)
                                {
                                    player.sendMessage(ChatColor.RED + "你不在任何公会中");
                                    return;
                                }
                                player.sendMessage(ChatColor.GOLD + "========== 公会信息 ==========");
                                player.sendMessage(ChatColor.YELLOW + "名称: " + ChatColor.WHITE + guild.getName());
                                player.sendMessage(ChatColor.YELLOW + "标签: " + ChatColor.WHITE + guild.getTagColor() + guild.getTag());
                                player.sendMessage(ChatColor.YELLOW + "等级: " + ChatColor.WHITE + guild.getLevel());
                                player.sendMessage(ChatColor.YELLOW + "经验: " + ChatColor.WHITE + guild.getExperience() + "/" + guild.getRequiredExperience());
                                player.sendMessage(ChatColor.YELLOW + "成员数: " + ChatColor.WHITE + guild.getMembers().size() + "/" + guild.getMaxMembers());
                                player.sendMessage(ChatColor.YELLOW + "会长: " + ChatColor.WHITE + guildManager.getPlayerNameCached(guild.getOwner()));
                                player.sendMessage(ChatColor.YELLOW + "公告: " + ChatColor.WHITE + guild.getMotd());
                                player.sendMessage(ChatColor.GOLD + "=================================");
                            }

                            private void handleList(Player player)
                            {
                                Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                if (guild == null)
                                {
                                    player.sendMessage(ChatColor.RED + "你不在任何公会中");
                                    return;
                                }
                                player.sendMessage(ChatColor.GOLD + "========== 成员列表 ==========");
                                List<GuildMember> sortedMembers = guild.getMembers().values().stream() .sorted((a, b) -> b.getRole().getLevel() - a.getRole().getLevel()) .collect(Collectors.toList());
                                for (GuildMember member : sortedMembers)
                                {
                                    String roleName = member.getRole().getDisplayName();
                                    String playerName = guildManager.getPlayerNameCached(member.getUuid());
                                    ChatColor roleColor = member.getRole() == GuildRole.OWNER ? ChatColor.GOLD : member.getRole() == GuildRole.OFFICER ? ChatColor.BLUE : ChatColor.WHITE;
                                    player.sendMessage(roleColor + "[" + roleName + "] " + ChatColor.WHITE + playerName + ChatColor.GRAY + " - 贡献: " + member.getTotalContribution());
                                }
                                player.sendMessage(ChatColor.GOLD + "=================================");
                            }

                            private void handleListGuilds(Player player)
                            {
                                Map<String, Guild> allGuilds = guildManager.getGuilds();
                                if (allGuilds.isEmpty())
                                {
                                    player.sendMessage(ChatColor.RED + "当前没有公会");
                                    return;
                                }
                                boolean admin = player.hasPermission("guild.admin");
                                player.sendMessage(ChatColor.GOLD + "========== 公会列表 ==========");
                                allGuilds.values().stream()
                                    .filter(g -> admin || g.isPublicGuild())
                                    .sorted(Comparator.comparingInt(Guild::getLevel).reversed())
                                    .forEach(g -> player.sendMessage(ChatColor.YELLOW + g.getName() + ChatColor.GRAY + " [Lv." + g.getLevel() + "] " + ChatColor.WHITE + "(" + g.getMembers().size() + "人)"));
                                player.sendMessage(ChatColor.GOLD + "==================================");
                            }

                            private void handleOnline(Player player)
                            {
                                Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                if (guild == null)
                                {
                                    player.sendMessage(ChatColor.RED + "你不在任何公会中");
                                    return;
                                }
                                long onlineCount = guild.getMembers().keySet().stream() .map(Bukkit::getPlayer) .filter(p -> p != null && p.isOnline()) .count();
                                player.sendMessage(ChatColor.GREEN + "在线成员 (" + onlineCount + "/" + guild.getMembers().size() + "):");
                                for (UUID uuid : guild.getMembers().keySet())
                                {
                                    Player online = Bukkit.getPlayer(uuid);
                                    if (online != null && online.isOnline())
                                    {
                                        player.sendMessage(ChatColor.GREEN + "- " + online.getDisplayName());
                                    }}

                                }

                                private void handleInvite(Player player, String[] args)
                                {
                                    if (args.length < 2)
                                    {
                                        player.sendMessage(ChatColor.RED + "用法: /guild invite <玩家名>");
                                        return;
                                    }
                                    Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                    if (guild == null || !guild.hasPermission(player.getUniqueId(), "invite"))
                                    {
                                        player.sendMessage(ChatColor.RED + "你没有权限邀请成员");
                                        return;
                                    }
                                    Player target = Bukkit.getPlayer(args[1]);
                                    if (target == null || !target.isOnline())
                                    {
                                        player.sendMessage(ChatColor.RED + "玩家不在线");
                                        return;
                                    }
                                    if (guildManager.isInGuild(target.getUniqueId()))
                                    {
                                        player.sendMessage(ChatColor.RED + "该玩家已经在公会中了");
                                        return;
                                    }
                                    if (guildManager.sendInvite(guild.getName(), player.getUniqueId(), target.getUniqueId(), target.getDisplayName()))
                                    {
                                        player.sendMessage(ChatColor.GREEN + "已向 " + target.getDisplayName() + " 发送邀请");
                                        target.sendMessage(ChatColor.GREEN + "你收到了来自公会 [" + guild.getName() + "] 的邀请！");
                                        target.sendMessage(ChatColor.YELLOW + "输入 /guild accept 接受邀请");
                                    }
                                }

                                    private void handleAccept(Player player, String[] args)
                                    {
                                        GuildManager.GuildInvite invite = guildManager.getInvite(player.getUniqueId());
                                        if (invite != null)
                                        {
                                            if (guildManager.acceptInvite(player.getUniqueId()))
                                            {
                                                player.sendMessage(ChatColor.GREEN + "你已加入公会: " + invite.getGuildName());
                                            }
                                            else
                                            {
                                                player.sendMessage(ChatColor.RED + "接受邀请失败，公会可能已满员");
                                            }
                                            return;
                                        }
                                        if (args.length < 2)
                                        {
                                            player.sendMessage(ChatColor.RED + "用法: /guild accept <玩家名>");
                                            return;
                                        }
                                        Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                        if (guild == null || !guild.hasPermission(player.getUniqueId(), "invite"))
                                        {
                                            player.sendMessage(ChatColor.RED + "你没有权限批准申请");
                                            return;
                                        }
                                        UUID targetUuid = findMemberUuid(guild, args[1]);
                                        if (targetUuid == null)
                                        {
                                            GuildRequestLookup:
                                            {
                                                for (GuildManager.GuildRequest request : guildManager.getRequests(guild.getName()))
                                                {
                                                    if (request.getPlayerName() != null && ChatColor.stripColor(request.getPlayerName()).equalsIgnoreCase(args[1]))
                                                    {
                                                        targetUuid = request.getPlayerUuid();
                                                        break GuildRequestLookup;
                                                    }
                                                }
                                            }
                                        }
                                        if (targetUuid == null)
                                        {
                                            for (GuildManager.GuildRequest request : guildManager.getRequests(guild.getName()))
                                            {
                                                String reqName = guildManager.getPlayerNameCached(request.getPlayerUuid());
                                                if (reqName.equalsIgnoreCase(args[1]))
                                                {
                                                    targetUuid = request.getPlayerUuid();
                                                    break;
                                                }
                                            }
                                        }
                                        if (targetUuid == null)
                                        {
                                            player.sendMessage(plugin.getMessage("guild.player-not-found"));
                                            return;
                                        }
                                        String targetDisplay = guildManager.getPlayerNameCached(targetUuid);
                                        if (guildManager.acceptRequest(guild.getName(), targetUuid))
                                        {
                                            player.sendMessage(ChatColor.GREEN + "已批准 " + targetDisplay + " 的加入申请");
                                            Player target = Bukkit.getPlayer(targetUuid);
                                            if (target != null) target.sendMessage(ChatColor.GREEN + "你已被批准加入公会: " + guild.getName());
                                        }
                                        else
                                        {
                                            player.sendMessage(ChatColor.RED + "未找到该玩家的申请，或公会已满员");
                                        }}

                                        private void handleDecline(Player player)
                                        {
                                            if (guildManager.declineInvite(player.getUniqueId()))
                                            {
                                                player.sendMessage(ChatColor.YELLOW + "你拒绝了公会邀请");
                                            }
                                            else
                                            {
                                                player.sendMessage(ChatColor.RED + "没有待拒绝的邀请");
                                            }}

                                            private void handleKick(Player player, String[] args)
                                            {
                                                if (args.length < 2)
                                                {
                                                    player.sendMessage(ChatColor.RED + "用法: /guild kick <玩家名> [原因]");
                                                    return;
                                                }
                                                Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                if (guild == null || !guild.hasPermission(player.getUniqueId(), "kick"))
                                                {
                                                    player.sendMessage(ChatColor.RED + "你没有权限踢出成员");
                                                    return;
                                                }
                                                UUID targetUuid = findMemberUuid(guild, args[1]);
                                                if (targetUuid == null)
                                                {
                                                    player.sendMessage(plugin.getMessage("error.player-not-in-guild"));
                                                    return;
                                                }
                                                String reason = args.length > 2 ? String.join(" ", Arrays.copyOfRange(args, 2, args.length)) : "无";
                                                String targetDisplay = guildManager.getPlayerNameCached(targetUuid);
                                                if (guildManager.kickMember(guild.getName(), targetUuid, player.getUniqueId()))
                                                {
                                                    player.sendMessage(ChatColor.GREEN + "已踢出 " + targetDisplay + ": " + reason);
                                                    Player target = Bukkit.getPlayer(targetUuid);
                                                    if (target != null)
                                                    {
                                                        target.sendMessage(ChatColor.RED + "你被从公会 [" + guild.getName() + "] 踢出。原因: " + reason);
                                                        com.guild.gui.GuildGUI.openGUI(plugin, target);
                                                    }
                                                }
                                                else
                                                {
                                                    player.sendMessage(plugin.getMessage("error.cannot-kick-higher-role"));
                                                }}

                                                private void handlePromote(Player player, String[] args)
                                                {
                                                    modifyRole(player, args, true);
                                                }

                                                private void handleDemote(Player player, String[] args)
                                                {
                                                    modifyRole(player, args, false);
                                                }

                                                private void modifyRole(Player player, String[] args, boolean promote)
                                                {
                                                    if (args.length < 2)
                                                    {
                                                        player.sendMessage(ChatColor.RED + "用法: /guild " + (promote ? "promote" : "demote") + " <玩家名>");
                                                        return;
                                                    }
                                                    Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                    if (guild == null)
                                                    {
                                                        player.sendMessage(ChatColor.RED + "你不在任何公会中");
                                                        return;
                                                    }
                                                    String permKey = promote ? "promote" : "demote";
                                                    if (!guild.hasPermission(player.getUniqueId(), permKey))
                                                    {
                                                        player.sendMessage(ChatColor.RED + "你没有权限执行此操作");
                                                        return;
                                                    }
                                                    UUID targetUuid = findMemberUuid(guild, args[1]);
                                                    if (targetUuid == null)
                                                    {
                                                        player.sendMessage(plugin.getMessage("error.player-not-in-guild"));
                                                        return;
                                                    }
                                                    GuildMember targetMember = guild.getMember(targetUuid);
                                                    String targetDisplay = guildManager.getPlayerNameCached(targetUuid);
                                                    boolean success = promote ? guildManager.promoteMember(guild.getName(), targetUuid, player.getUniqueId()) : guildManager.demoteMember(guild.getName(), targetUuid, player.getUniqueId());
                                                    if (success)
                                                    {
                                                        GuildMember member = guild.getMember(targetUuid);
                                                        player.sendMessage(ChatColor.GREEN + (promote ? "已提升" : "已降低") + " " + targetDisplay + " 的职位至 " + member.getRole().getDisplayName());
                                                        Player target = Bukkit.getPlayer(targetUuid);
                                                        if (target != null) target.sendMessage(ChatColor.GREEN + "你的职位已被" + (promote ? "提升" : "降低") + " 至: " + member.getRole().getDisplayName());
                                                    }
                                                    else
                                                    {
                                                        if (targetMember == null)
                                                        {
                                                            player.sendMessage(plugin.getMessage("error.player-not-in-guild"));
                                                        }
                                                        else if (promote && (targetMember.getRole() == GuildRole.OFFICER || targetMember.getRole() == GuildRole.OWNER))
                                                        {
                                                            player.sendMessage(ChatColor.RED + "操作失败，目标已是最高级别");
                                                        }
                                                        else if (!promote && targetMember.getRole() == GuildRole.MEMBER)
                                                        {
                                                            player.sendMessage(ChatColor.RED + "操作失败，目标已是最低级别");
                                                        }
                                                    }}

                                                    private void handleTransfer(Player player, String[] args)
                                                    {
                                                        if (args.length < 2)
                                                        {
                                                            player.sendMessage(ChatColor.RED + "用法: /guild transfer <玩家名>");
                                                            return;
                                                        }
                                                        Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                        if (guild == null)
                                                        {
                                                            player.sendMessage(ChatColor.RED + "你不在任何公会中");
                                                            return;
                                                        }
                                                        UUID targetUuid = findMemberUuid(guild, args[1]);
                                                        if (targetUuid == null)
                                                        {
                                                            player.sendMessage(plugin.getMessage("error.player-not-in-guild"));
                                                            return;
                                                        }
                                                        if (targetUuid.equals(player.getUniqueId()))
                                                        {
                                                            player.sendMessage(plugin.getMessage("error.cannot-transfer-self"));
                                                            return;
                                                        }
                                                        String targetDisplay = guildManager.getPlayerNameCached(targetUuid);
                                                        if (guildManager.transferOwnership(guild.getName(), targetUuid, player.getUniqueId()))
                                                        {
                                                            player.sendMessage(ChatColor.GREEN + "你已将会长转让给 " + targetDisplay);
                                                            Player target = Bukkit.getPlayer(targetUuid);
                                                            if (target != null) target.sendMessage(ChatColor.GREEN + "你已成为公会 [" + guild.getName() + "] 的会长！");
                                                        }
                                                        else
                                                        {
                                                            player.sendMessage(ChatColor.RED + "转让失败");
                                                        }}

                                                        private void handleDisband(Player player)
                                                        {
                                                            Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                            if (guild == null || !guild.getOwner().equals(player.getUniqueId()))
                                                            {
                                                                player.sendMessage(ChatColor.RED + "只有会长才能解散公会");
                                                                return;
                                                            }
                                                            if (guildManager.disbandGuild(guild.getName(), player.getUniqueId()))
                                                            {
                                                                player.sendMessage(ChatColor.RED + "公会 [" + guild.getName() + "] 已解散");
                                                            }
                                                            else
                                                            {
                                                                player.sendMessage(ChatColor.RED + "解散失败");
                                                            }}

                                                            private void handleTag(Player player, String[] args)
                                                            {
                                                                if (args.length < 2)
                                                                {
                                                                    player.sendMessage(ChatColor.RED + "用法: /guild tag <标签>");
                                                                    return;
                                                                }
                                                                if (!plugin.getFeatureConfig().isTagEnabled())
                                                                {
                                                                    player.sendMessage(plugin.getMessage("guild.feature-disabled"));
                                                                    return;
                                                                }
                                                                Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                if (guild == null || !guild.hasPermission(player.getUniqueId(), "settings"))
                                                                {
                                                                    player.sendMessage(ChatColor.RED + "你没有权限修改标签");
                                                                    return;
                                                                }
                                                                int maxTagLen = plugin.getGuildConfig().getMaxTagLength();
                                                                if (args[1].length() < 1 || args[1].length() > maxTagLen)
                                                                {
                                                                    player.sendMessage(plugin.getMessage("guild.tag-length-invalid").replace("%max%", String.valueOf(maxTagLen)));
                                                                    return;
                                                                }

                                                                int result = guildManager.changeTag(guild, args[1], player.getUniqueId());
                                                                if (result == 0)
                                                                {
                                                                    player.sendMessage(plugin.getMessage("guild.tag-updated").replace("%tag%", guild.getTag()));
                                                                }
                                                                else if (result == 4)
                                                                {
                                                                    player.sendMessage(plugin.getMessage("guild.tag-length-invalid").replace("%max%", String.valueOf(maxTagLen)));
                                                                }
                                                            }

                                                            private void handleTagColor(Player player, String[] args)
                                                            {
                                                                if (args.length < 2)
                                                                {
                                                                    player.sendMessage(ChatColor.RED + "用法: /guild tagcolor <颜色代码>");
                                                                    return;
                                                                }
                                                                if (!plugin.getFeatureConfig().isTagEnabled())
                                                                {
                                                                    player.sendMessage(plugin.getMessage("guild.feature-disabled"));
                                                                    return;
                                                                }
                                                                Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                if (guild == null || !guild.hasPermission(player.getUniqueId(), "settings"))
                                                                {
                                                                    player.sendMessage(ChatColor.RED + "你没有权限修改标签颜色");
                                                                    return;
                                                                }
                                                                int result = guildManager.changeTagColor(guild, args[1], player.getUniqueId());
                                                                if (result == 0)
                                                                {
                                                                    player.sendMessage(plugin.getMessage("guild.tag-color-updated").replace("%color%", guild.getTagColor()));
                                                                }
                                                                else if (result == 4)
                                                                {
                                                                    player.sendMessage(plugin.getMessage("guild.tag-color-invalid"));
                                                                }
                                                            }

                                                            private void handleMotd(Player player, String[] args)
                                                            {
                                                                if (args.length >= 2 && "help".equalsIgnoreCase(args[1]))
                                                                {
                                                                    player.sendMessage(ChatColor.YELLOW + "/guild motd <公告内容> - 设置公会公告");
                                                                    player.sendMessage(ChatColor.YELLOW + "/guild motd clear - 清空公会公告");
                                                                    return;
                                                                }
                                                                if (args.length < 2)
                                                                {
                                                                    player.sendMessage(ChatColor.RED + "用法: /guild motd <内容> 或 /guild motd clear");
                                                                    return;
                                                                }
                                                                if (!plugin.getFeatureConfig().isMotdEnabled())
                                                                {
                                                                    player.sendMessage(plugin.getMessage("guild.feature-disabled"));
                                                                    return;
                                                                }
                                                                Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                if (guild == null || !guild.hasPermission(player.getUniqueId(), "motd"))
                                                                {
                                                                    player.sendMessage(ChatColor.RED + "你没有权限修改公告");
                                                                    return;
                                                                }
                                                                String content = "clear".equalsIgnoreCase(args[1]) ? "" : String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                                                                if (!guildManager.setMotd(guild, content, player.getUniqueId()))
                                                                {
                                                                    player.sendMessage(plugin.getMessage("guild.motd-too-long"));
                                                                    return;
                                                                }
                                                                if (content.isEmpty())
                                                                {
                                                                    player.sendMessage(ChatColor.YELLOW + "公告已清空");
                                                                }
                                                                else
                                                                {
                                                                    player.sendMessage(plugin.getMessage("guild.motd-updated"));
                                                                }
                                                            }

                                                            private void handleChat(Player player, String[] args)
                                                            {
                                                                if (args.length < 1)
                                                                {
                                                                    player.sendMessage(ChatColor.RED + "用法: /guild chat <消息>");
                                                                    return;
                                                                }
                                                                if (!plugin.getFeatureConfig().isChatEnabled())
                                                                {
                                                                    player.sendMessage(plugin.getMessage("guild.feature-disabled"));
                                                                    return;
                                                                }
                                                                Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                if (guild == null || !guild.hasPermission(player.getUniqueId(), "chat"))
                                                                {
                                                                    player.sendMessage(ChatColor.RED + "你不能在公会聊天频道发言");
                                                                    return;
                                                                }
                                                                GuildMember member = guild.getMember(player.getUniqueId());
                                                                if (member == null)
                                                                {
                                                                    player.sendMessage(ChatColor.RED + "数据异常，请重新加入公会");
                                                                    return;
                                                                }
                                                                if (member.isMuted())
                                                                {
                                                                    player.sendMessage(plugin.getMessage("chat.muted"));
                                                                    return;
                                                                }
                                                                String message = String.join(" ", args);

                                                                String format = plugin.getGuildConfig().getChatFormat();
                                                                format = format.replace("{tag_color}", guild.getTagColor())
                                                                    .replace("{tag}", guild.getTag())
                                                                    .replace("{player}", player.getDisplayName())
                                                                    .replace("{message}", message);
                                                                guild.broadcast(ChatColor.translateAlternateColorCodes('&', format));
                                                            }

                                                            private void handleOfficerChat(Player player, String[] args)
                                                            {
                                                                if (args.length < 1)
                                                                {
                                                                    player.sendMessage(ChatColor.RED + "用法: /guildofficerchat <消息>");
                                                                    return;
                                                                }
                                                                if (!plugin.getFeatureConfig().isChatEnabled())
                                                                {
                                                                    player.sendMessage(plugin.getMessage("guild.feature-disabled"));
                                                                    return;
                                                                }
                                                                Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                GuildMember self = guild != null ? guild.getMember(player.getUniqueId()) : null;
                                                                if (guild == null || self == null || (self.getRole() != GuildRole.OFFICER && self.getRole() != GuildRole.OWNER))
                                                                {
                                                                    player.sendMessage(ChatColor.RED + "只有管理员和会长可以使用管理频道");
                                                                    return;
                                                                }
                                                                if (self.isMuted())
                                                                {
                                                                    player.sendMessage(plugin.getMessage("chat.muted"));
                                                                    return;
                                                                }
                                                                String message = String.join(" ", args);

                                                                String format = plugin.getGuildConfig().getOfficerChatFormat();
                                                                format = format.replace("{player}", player.getDisplayName())
                                                                    .replace("{message}", message);
                                                                guild.broadcastToOfficers(ChatColor.translateAlternateColorCodes('&', format));
                                                            }

                                                            private void handleTop(Player player, String[] args)
                                                            {
                                                                int page = parseIntOrDefault(args.length > 1 ? args[1] : null, 1);
                                                                Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                if (guild == null)
                                                                {
                                                                    player.sendMessage(ChatColor.RED + "你不在任何公会中");
                                                                    return;
                                                                }
                                                                player.sendMessage(ChatColor.GOLD + "===== 今日贡献排行榜 (第" + page + "页) =====");
                                                                List<GuildMember> ranked = guild.getMembers().values().stream() .sorted(Comparator.comparingLong(GuildMember::getDailyContribution).reversed()) .collect(Collectors.toList());
                                                                int start = (page - 1) * 10;
                                                                int end = Math.min(start + 10, ranked.size());
                                                                for (int i = start;
                                                                i < end;
                                                                i++)
                                                                {
                                                                    GuildMember m = ranked.get(i);
                                                                    String name = guildManager.getPlayerNameCached(m.getUuid());
                                                                    player.sendMessage(ChatColor.YELLOW + String.valueOf(i + 1) + ". " + ChatColor.WHITE + name + ChatColor.GRAY + " - " + m.getDailyContribution() + " 经验");
                                                                }}

                                                                private void handleLog(Player player, String[] args)
                                                                {
                                                                    int page = parseIntOrDefault(args.length > 1 ? args[1] : null, 1);
                                                                    Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                    if (guild == null)
                                                                    {
                                                                        player.sendMessage(ChatColor.RED + "你不在任何公会中");
                                                                        return;
                                                                    }
                                                                    if (!plugin.getGuildConfig().isActivityLogEnabled())
                                                                    {
                                                                        player.sendMessage(plugin.getMessage("guild.feature-disabled"));
                                                                        return;
                                                                    }
                                                                    List<com.guild.guild.GuildLogEntry> logs = guild.getLogsNewestFirst();
                                                                    if (logs.isEmpty())
                                                                    {
                                                                        player.sendMessage(ChatColor.YELLOW + "暂无公会日志");
                                                                        return;
                                                                    }
                                                                    int pageSize = 10;
                                                                    int totalPages = Math.max(1, (logs.size() + pageSize - 1) / pageSize);
                                                                    if (page > totalPages) page = totalPages;
                                                                    int start = (page - 1) * pageSize;
                                                                    int end = Math.min(start + pageSize, logs.size());
                                                                    player.sendMessage(ChatColor.GOLD + "===== 公会日志 (第" + page + "/" + totalPages + "页) =====");
                                                                    java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("MM-dd HH:mm");
                                                                    for (int i = start; i < end; i++)
                                                                    {
                                                                        com.guild.guild.GuildLogEntry entry = logs.get(i);
                                                                        player.sendMessage(ChatColor.GRAY + "[" + fmt.format(new Date(entry.getTime())) + "] "
                                                                            + ChatColor.YELLOW + entry.getType() + ChatColor.WHITE + " " + entry.getActor()
                                                                            + ChatColor.GRAY + " - " + ChatColor.WHITE + entry.getDetail());
                                                                    }
                                                                    if (page < totalPages)
                                                                    {
                                                                        player.sendMessage(ChatColor.GRAY + "下一页: /guild log " + (page + 1));
                                                                    }
                                                                }

                                                                private void handleVersion(Player player)
                                                                {
                                                                    player.sendMessage(ChatColor.GOLD + "===== Guild 版本信息 =====");
                                                                    player.sendMessage(ChatColor.YELLOW + "插件版本: " + ChatColor.WHITE + plugin.getDescription().getVersion());
                                                                    player.sendMessage(ChatColor.YELLOW + "配置版本: " + ChatColor.WHITE + plugin.getConfig().getDouble("config-version", 0.0));
                                                                    player.sendMessage(ChatColor.YELLOW + "作者: " + ChatColor.WHITE + plugin.getDescription().getAuthors());
                                                                    com.guild.utils.UpdateChecker checker = plugin.getUpdateChecker();
                                                                    if (checker != null)
                                                                    {
                                                                        if (checker.isUpdateAvailable())
                                                                        {
                                                                            player.sendMessage(ChatColor.YELLOW + "最新版本: " + ChatColor.GREEN + checker.getLatestVersion() + ChatColor.GRAY + " (可更新)");
                                                                        }
                                                                        else if (checker.getLatestVersion() != null)
                                                                        {
                                                                            player.sendMessage(ChatColor.YELLOW + "最新版本: " + ChatColor.GREEN + checker.getLatestVersion());
                                                                        }
                                                                        else if (checker.isLastCheckFailed())
                                                                        {
                                                                            player.sendMessage(ChatColor.YELLOW + "更新检查: " + ChatColor.RED + "无法连接更新源");
                                                                        }
                                                                    }
                                                                }

                                                                private void handleCheckUpdate(Player player)
                                                                {
                                                                    if (!player.hasPermission("guild.admin"))
                                                                    {
                                                                        player.sendMessage(ChatColor.RED + "你没有权限执行此操作");
                                                                        return;
                                                                    }
                                                                    com.guild.utils.UpdateChecker checker = plugin.getUpdateChecker();
                                                                    if (checker == null)
                                                                    {
                                                                        player.sendMessage(ChatColor.RED + "更新检查器未初始化");
                                                                        return;
                                                                    }
                                                                    player.sendMessage(ChatColor.YELLOW + "正在检查更新...");
                                                                    Bukkit.getScheduler().runTaskAsynchronously(plugin, () ->
                                                                    {
                                                                        checker.checkNow();
                                                                        Bukkit.getScheduler().runTask(plugin, () ->
                                                                        {
                                                                            if (checker.isUpdateAvailable())
                                                                            {
                                                                                player.sendMessage(ChatColor.GREEN + "发现新版本: v" + checker.getLatestVersion() + ChatColor.GRAY + " (当前 v" + plugin.getDescription().getVersion() + ")");
                                                                                player.sendMessage(ChatColor.GRAY + "下载地址: https://github.com/Reationura/Plux-Guild/releases");
                                                                            }
                                                                            else if (checker.isLastCheckFailed())
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "更新检查失败: 所有更新源均无法访问");
                                                                            }
                                                                            else
                                                                            {
                                                                                player.sendMessage(ChatColor.GREEN + "当前已是最新版本 (v" + plugin.getDescription().getVersion() + ")");
                                                                            }
                                                                        });
                                                                    });
                                                                }

                                                                private void handleRequests(Player player, String[] args)
                                                                {
                                                                    int page = parseIntOrDefault(args.length > 1 ? args[1] : null, 1);
                                                                    Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                    if (guild == null || !guild.hasPermission(player.getUniqueId(), "invite"))
                                                                    {
                                                                        player.sendMessage(ChatColor.RED + "你没有权限查看申请列表");
                                                                        return;
                                                                    }
                                                                    List<GuildManager.GuildRequest> requests = guildManager.getRequests(guild.getName());
                                                                    if (requests.isEmpty())
                                                                    {
                                                                        player.sendMessage(ChatColor.YELLOW + "当前没有待处理的申请");
                                                                        return;
                                                                    }
                                                                    player.sendMessage(ChatColor.GOLD + "===== 申请列表 (第" + page + "页) =====");
                                                                    int start = (page - 1) * 10;
                                                                    int end = Math.min(start + 10, requests.size());
                                                                    for (int i = start;
                                                                    i < end;
                                                                    i++)
                                                                    {
                                                                        GuildManager.GuildRequest req = requests.get(i);
                                                                        player.sendMessage(ChatColor.WHITE + String.valueOf(i + 1) + ". " + req.getPlayerName());
                                                                    }}

                                                                    private void handleMember(Player player, String[] args)
                                                                    {
                                                                        if (args.length < 2)
                                                                        {
                                                                            player.sendMessage(ChatColor.RED + "用法: /guild member <玩家名>");
                                                                            return;
                                                                        }
                                                                        Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                        if (guild == null)
                                                                        {
                                                                            player.sendMessage(ChatColor.RED + "你不在任何公会中");
                                                                            return;
                                                                        }
                                                                        UUID targetUuid = findMemberUuid(guild, args[1]);
                                                                        if (targetUuid == null)
                                                                        {
                                                                            player.sendMessage(plugin.getMessage("error.player-not-in-guild"));
                                                                            return;
                                                                        }
                                                                        GuildMember member = guild.getMember(targetUuid);
                                                                        if (member == null)
                                                                        {
                                                                            player.sendMessage(plugin.getMessage("error.player-not-in-guild"));
                                                                            return;
                                                                        }
                                                                        String targetName = guildManager.getPlayerNameCached(targetUuid);
                                                                        player.sendMessage(ChatColor.GOLD + "====== 成员信息 ======");
                                                                        player.sendMessage(ChatColor.YELLOW + "玩家: " + ChatColor.WHITE + targetName);
                                                                        player.sendMessage(ChatColor.YELLOW + "职位: " + ChatColor.WHITE + member.getRole().getDisplayName());
                                                                        player.sendMessage(ChatColor.YELLOW + "总贡献: " + ChatColor.WHITE + member.getTotalContribution());
                                                                        player.sendMessage(ChatColor.YELLOW + "今日贡献: " + ChatColor.WHITE + member.getDailyContribution());
                                                                        player.sendMessage(ChatColor.YELLOW + "加入时间: " + ChatColor.WHITE + new Date(member.getJoinedTime()));
                                                                        player.sendMessage(ChatColor.GOLD + "========================");
                                                                    }

                                                                    private void handleSettings(Player player, String[] args)
                                                                    {
                                                                        if (args.length < 3)
                                                                        {
                                                                            player.sendMessage(ChatColor.RED + "用法: /guild settings <属性> <值>");
                                                                            player.sendMessage(ChatColor.YELLOW + "可用属性: public (true/false)");
                                                                            return;
                                                                        }
                                                                        Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                        if (guild == null || !guild.hasPermission(player.getUniqueId(), "settings"))
                                                                        {
                                                                            player.sendMessage(ChatColor.RED + "你没有权限修改设置");
                                                                            return;
                                                                        }
                                                                        switch (args[1].toLowerCase())
                                                                        {
                                                                            case "public":
                                                                                if (!"true".equalsIgnoreCase(args[2]) && !"false".equalsIgnoreCase(args[2]))
                                                                                {
                                                                                    player.sendMessage(plugin.getMessage("guild.settings-invalid"));
                                                                                    return;
                                                                                }
                                                                                guild.setPublicGuild(Boolean.parseBoolean(args[2]));
                                                                                player.sendMessage(ChatColor.GREEN + "公开状态已设置为: " + guild.isPublicGuild());
                                                                                break;
                                                                            default: player.sendMessage(ChatColor.RED + "未知属性: " + args[1]);
                                                                        }
                                                                        guildManager.scheduleSavePublic(guild);
                                                                    }

                                                                    private void handlePermission(Player player, String[] args)
                                                                    {
                                                                        if (args.length < 3)
                                                                        {
                                                                            player.sendMessage(ChatColor.RED + "用法: /guild permission <权限键> <角色等级>");
                                                                            player.sendMessage(ChatColor.YELLOW + "角色等级: MEMBER=1, OFFICER=2, OWNER=3");
                                                                            return;
                                                                        }
                                                                        Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                        if (guild == null || !guild.getOwner().equals(player.getUniqueId()))
                                                                        {
                                                                            player.sendMessage(ChatColor.RED + "只有会长可以修改权限配置");
                                                                            return;
                                                                        }
                                                                        String permKey = args[1].toLowerCase();
                                                                        int level;
                                                                        try
                                                                        {
                                                                            level = Integer.parseInt(args[2]);
                                                                        }
                                                                        catch (NumberFormatException e)
                                                                        {
                                                                            player.sendMessage(ChatColor.RED + "无效的等级数字");
                                                                            return;
                                                                        }
                                                                        GuildPermission perm = GuildPermission.fromLevel(level);
                                                                        guild.getPermissions().put(permKey, perm);
                                                                        guildManager.scheduleSavePublic(guild);
                                                                        player.sendMessage(ChatColor.GREEN + "权限 [" + permKey + "] 已设置为需要 " + perm.name() + " 级别");
                                                                    }

                                                                    private void handleParty(Player player)
                                                                    {
                                                                        Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                        if (guild == null)
                                                                        {
                                                                            player.sendMessage(ChatColor.RED + "你不在任何公会中");
                                                                            return;
                                                                        }
                                                                        for (UUID uuid : guild.getMembers().keySet())
                                                                        {
                                                                            Player member = Bukkit.getPlayer(uuid);
                                                                            if (member != null && member.isOnline() && !uuid.equals(player.getUniqueId()))
                                                                            {
                                                                                member.sendMessage(ChatColor.GREEN + player.getDisplayName() + " 想要组队！输入 /party accept " + player.getDisplayName() + " 接受");
                                                                            }}

                                                                            player.sendMessage(ChatColor.GREEN + "组队邀请已发送给公会在线成员");
                                                                        }

                                                                        private void handleRename(Player player, String[] args)
                                                                        {
                                                                            if (args.length < 2)
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "用法: /guild rename <新名称>");
                                                                                return;
                                                                            }
                                                                            Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                            if (guild == null || !guild.getOwner().equals(player.getUniqueId()))
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "只有会长可以重命名公会");
                                                                                return;
                                                                            }
                                                                            String newName = args[1];
                                                                            if (newName.equals(guild.getName()))
                                                                            {
                                                                                player.sendMessage(ChatColor.YELLOW + "新名称与当前名称相同");
                                                                                return;
                                                                            }
                                                                                Guild existing = guildManager.getGuild(newName);
                                                                                if (existing != null && existing != guild)
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "该名称已被占用");
                                                                                    return;
                                                                                }

                                                                                int minLen = plugin.getGuildConfig().getMinNameLength();
                                                                                int maxLen = plugin.getGuildConfig().getMaxNameLength();
                                                                                if (newName.length() < minLen || newName.length() > maxLen)
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "公会名称长度必须在 " + minLen + " 到 " + maxLen + " 之间");
                                                                                    return;
                                                                                }

                                                                                String regex = plugin.getGuildConfig().getNameRegex();
                                                                                if (regex != null && !regex.isEmpty() && !newName.matches(regex))
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "公会名称包含非法字符");
                                                                                    return;
                                                                                }
                                                                                for (String banned : plugin.getGuildConfig().getBannedNames())
                                                                                {
                                                                                    if (newName.toLowerCase().contains(banned.toLowerCase()))
                                                                                    {
                                                                                        player.sendMessage(ChatColor.RED + "该公会名称不被允许");
                                                                                        return;
                                                                                    }
                                                                                }

                                                                                if (guildManager.renameGuild(guild.getName(), newName, player.getUniqueId()))
                                                                                {
                                                                                    player.sendMessage(ChatColor.GREEN + "公会已重命名为: " + newName);
                                                                                }
                                                                                else
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "重命名失败");
                                                                                }
                                                                            }

                                                                        private void handleGExp(Player player, String[] subArgs)
                                                                        {
                                                                            if (!player.hasPermission("guild.admin"))
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "你没有权限使用此命令");
                                                                                return;
                                                                            }
                                                                            if (subArgs.length < 2)
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "用法: /guild gexp <公会名> <数量>");
                                                                                return;
                                                                            }
                                                                            Guild guild = guildManager.getGuild(subArgs[0]);
                                                                            if (guild == null)
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "公会不存在");
                                                                                return;
                                                                            }
                                                                            long amount;
                                                                            try
                                                                            {
                                                                                amount = Long.parseLong(subArgs[1]);
                                                                            }
                                                                            catch (NumberFormatException e)
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "无效的经验数量");
                                                                                return;
                                                                            }
                                                                            if (amount <= 0L)
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "经验数量必须大于 0");
                                                                                return;
                                                                            }
                                                                            guild.addExperience(amount);
                                                                            guildManager.scheduleSavePublic(guild);
                                                                            player.sendMessage(ChatColor.GREEN + "已给予 " + amount + " 经验到公会 " + guild.getName());
                                                                        }

                                                                        private void handleSLevel(Player player, String[] subArgs)
                                                                        {
                                                                            if (!player.hasPermission("guild.admin"))
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "你没有权限使用此命令");
                                                                                return;
                                                                            }
                                                                            if (subArgs.length < 2)
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "用法: /guild slevel <公会名> <等级>");
                                                                                return;
                                                                            }
                                                                            Guild guild = guildManager.getGuild(subArgs[0]);
                                                                            if (guild == null)
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "公会不存在");
                                                                                return;
                                                                            }
                                                                            int level;
                                                                            try
                                                                            {
                                                                                level = Integer.parseInt(subArgs[1]);
                                                                            }
                                                                            catch (NumberFormatException e)
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "无效的等级数字");
                                                                                return;
                                                                            }
                                                                            if (level < 0 || level > plugin.getGuildConfig().getMaxLevel())
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "等级必须在 0 到 " + plugin.getGuildConfig().getMaxLevel() + " 之间");
                                                                                return;
                                                                            }
                                                                            guild.setLevel(level);
                                                                            guildManager.scheduleSavePublic(guild);
                                                                            player.sendMessage(ChatColor.GREEN + "已设置公会 " + guild.getName() + " 的等级为 " + level);
                                                                        }

                                                                        private void handleClxpLev(Player player, String[] subArgs)
                                                                        {
                                                                            if (!player.hasPermission("guild.admin"))
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "你没有权限使用此命令");
                                                                                return;
                                                                            }
                                                                            if (subArgs.length < 1)
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "用法: /guild clxplev <公会名>");
                                                                                return;
                                                                            }
                                                                            Guild guild = guildManager.getGuild(subArgs[0]);
                                                                            if (guild == null)
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "公会不存在");
                                                                                return;
                                                                            }
                                                                            guild.setExperience(0L);
                                                                            guild.setLevel(0);
                                                                            guildManager.scheduleSavePublic(guild);
                                                                            player.sendMessage(ChatColor.GREEN + "已将公会 " + guild.getName() + " 的等级和经验清零");
                                                                        }

                                                                        private void handleUpgrade(Player player, String[] args)
                                                                        {
                                                                            if (args.length < 2)
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "用法: /guild upgrade <bexp50 | upgrade>");
                                                                                return;
                                                                            }
                                                                            Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                            if (guild == null)
                                                                            {
                                                                                player.sendMessage(ChatColor.RED + "你不在任何公会中");
                                                                                return;
                                                                            }
                                                                            if (!plugin.getFeatureConfig().isLevelEnabled())
                                                                            {
                                                                                player.sendMessage(plugin.getMessage("guild.feature-disabled"));
                                                                                return;
                                                                            }
                                                                            switch (args[1].toLowerCase())
                                                                            {
                                                                                case "bexp50": if (guildManager.addExperienceWithCurrency(guild.getName(), player.getUniqueId()))
                                                                                {
                                                                                    player.sendMessage(ChatColor.GREEN + "购买经验成功！+" + plugin.getCurrencyConfig().getExperienceAmount() + " EXP");
                                                                                }
                                                                                else
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "购买失败，余额不足");
                                                                                }
                                                                                break;
                                                                                case "upgrade": if (guildManager.upgradeGuild(guild.getName(), player.getUniqueId()))
                                                                                {
                                                                                    long cost = plugin.getCurrencyConfig().getLevelUpCost(guild.getLevel() - 1);
                                                                                    String costStr = plugin.getGuildCurrency().formatAmount(cost, plugin.getCurrencyConfig().getCurrencyType());
                                                                                    player.sendMessage(ChatColor.GREEN + "公会升级成功！消耗 " + costStr + "，当前等级: Lv." + guild.getLevel());
                                                                                }
                                                                                else
                                                                                {
                                                                                    long cost = plugin.getCurrencyConfig().getLevelUpCost(guild.getLevel());
                                                                                    String costStr = plugin.getGuildCurrency().formatAmount(cost, plugin.getCurrencyConfig().getCurrencyType());
                                                                                    player.sendMessage(ChatColor.RED + "升级失败，余额不足或已达上限 (需要 " + costStr + ")");
                                                                                }
                                                                                break;
                                                                                default: player.sendMessage(ChatColor.RED + "未知选项: " + args[1]);
                                                                            }}

                                                                            private void handleMute(Player player, String[] args)
                                                                            {
                                                                                if (args.length < 3)
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "用法: /guild mute <玩家名> <分钟>");
                                                                                    return;
                                                                                }
                                                                                Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                                if (guild == null || !guild.hasPermission(player.getUniqueId(), "kick"))
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "你需要管理员以上权限才能禁言");
                                                                                    return;
                                                                                }
                                                                                UUID targetUuid = findMemberUuid(guild, args[1]);
                                                                                if (targetUuid == null)
                                                                                {
                                                                                    player.sendMessage(plugin.getMessage("error.player-not-in-guild"));
                                                                                    return;
                                                                                }
                                                                                long minutes;
                                                                                try
                                                                                {
                                                                                    minutes = Long.parseLong(args[2]);
                                                                                }
                                                                                catch (NumberFormatException e)
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "无效的分钟数");
                                                                                    return;
                                                                                }

                                                                                if (minutes <= 0)
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "分钟数必须大于 0");
                                                                                    return;
                                                                                }
                                                                                if (minutes > 5256000L) minutes = 5256000L;
                                                                                GuildMember member = guild.getMember(targetUuid);
                                                                                if (member == null)
                                                                                {
                                                                                    player.sendMessage(plugin.getMessage("error.player-not-in-guild"));
                                                                                    return;
                                                                                }

                                                                                if (member.getRole() == GuildRole.OWNER)
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "不能禁言公会会长");
                                                                                    return;
                                                                                }
                                                                                GuildMember selfMember = guild.getMember(player.getUniqueId());
                                                                                if (selfMember != null && selfMember.getRole() != GuildRole.OWNER
                                                                                    && member.getRole().getLevel() >= selfMember.getRole().getLevel())
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "你不能禁言同级或更高级别的成员");
                                                                                    return;
                                                                                }
                                                                                member.mute(minutes * 60_000L);
                                                                                guildManager.scheduleSavePublic(guild);
                                                                                String targetName = guildManager.getPlayerNameCached(targetUuid);
                                                                                player.sendMessage(ChatColor.GREEN + "已禁言 " + targetName + " " + minutes + " 分钟");
                                                                                Player target = Bukkit.getPlayer(targetUuid);
                                                                                if (target != null) target.sendMessage(ChatColor.RED + "你被禁言 " + minutes + " 分钟");
                                                                            }

                                                                            private void handleUnmute(Player player, String[] args)
                                                                            {
                                                                                if (args.length < 2)
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "用法: /guild unmute <玩家名>");
                                                                                    return;
                                                                                }
                                                                                Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                                if (guild == null || !guild.hasPermission(player.getUniqueId(), "kick"))
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "你需要管理员以上权限才能解除禁言");
                                                                                    return;
                                                                                }
                                                                                UUID targetUuid = findMemberUuid(guild, args[1]);
                                                                                if (targetUuid == null)
                                                                                {
                                                                                    player.sendMessage(plugin.getMessage("error.player-not-in-guild"));
                                                                                    return;
                                                                                }
                                                                                GuildMember member = guild.getMember(targetUuid);
                                                                                if (member == null)
                                                                                {
                                                                                    player.sendMessage(plugin.getMessage("error.player-not-in-guild"));
                                                                                    return;
                                                                                }
                                                                                member.unmute();
                                                                                guildManager.scheduleSavePublic(guild);
                                                                                String targetName = guildManager.getPlayerNameCached(targetUuid);
                                                                                player.sendMessage(ChatColor.GREEN + "已解除 " + targetName + " 的禁言");
                                                                                Player target = Bukkit.getPlayer(targetUuid);
                                                                                if (target != null) target.sendMessage(ChatColor.GREEN + "你已被解除禁言");
                                                                            }

                                                                            private void handleBalance(Player player)
                                                                            {
                                                                                Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                                if (guild == null)
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "你不在任何公会中");
                                                                                    return;
                                                                                }
                                                                                long balance = guildManager.getGuildBalance(guild.getName());
                                                                                player.sendMessage(ChatColor.GOLD + "公会银行余额: " + ChatColor.WHITE + balance);
                                                                            }

                                                                            private void handleOpenBank(Player player)
                                                                            {
                                                                                if (!plugin.getFeatureConfig().isBankEnabled())
                                                                                {
                                                                                    player.sendMessage(plugin.getMessage("guild.feature-disabled"));
                                                                                    return;
                                                                                }
                                                                                Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                                if (guild == null)
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "你不在任何公会中");
                                                                                    return;
                                                                                }
                                                                                GuildBankGUI.openBankGUI(plugin, player, guild);
                                                                            }

                                                                            private void handleDeposit(Player player, String[] args)
                                                                            {
                                                                                if (args.length < 2)
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "用法: /guild deposit <金额>");
                                                                                    return;
                                                                                }
                                                                                Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                                if (guild == null)
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "你不在任何公会中");
                                                                                    return;
                                                                                }

                                                                                if (!plugin.getFeatureConfig().isBankEnabled())
                                                                                {
                                                                                    player.sendMessage(ChatColor.RED + "公会银行功能已关闭");
                                                                                    return;
                                                                                }
                                                                                try
                                                                                {
                                                                                    long amount = Long.parseLong(args[1]);
                                                                                    if (amount <= 0)
                                                                                    {
                                                                                        player.sendMessage(ChatColor.RED + "金额必须大于0");
                                                                                        return;
                                                                                    }
                                                                                    if (guildManager.depositToBank(guild.getName(), player.getUniqueId(), amount))
                                                                                    {
                                                                                        player.sendMessage(ChatColor.GREEN + "已存入 " + amount + " 到公会银行");
                                                                                    }
                                                                                    else
                                                                                    {
                                                                                        player.sendMessage(ChatColor.RED + "存款失败：余额不足或超出限额");
                                                                                    }}

                                                                                    catch (NumberFormatException e)
                                                                                    {
                                                                                        player.sendMessage(ChatColor.RED + "无效的金额");
                                                                                    }}

                                                                                    private void handleWithdraw(Player player, String[] args)
                                                                                    {
                                                                                        if (args.length < 2)
                                                                                        {
                                                                                            player.sendMessage(ChatColor.RED + "用法: /guild withdraw <金额>");
                                                                                            return;
                                                                                        }
                                                                                        Guild guild = guildManager.getPlayerGuild(player.getUniqueId());
                                                                                        if (guild == null)
                                                                                        {
                                                                                            player.sendMessage(ChatColor.RED + "你不在任何公会中");
                                                                                            return;
                                                                                        }

                                                                                        if (!plugin.getFeatureConfig().isBankEnabled())
                                                                                        {
                                                                                            player.sendMessage(ChatColor.RED + "公会银行功能已关闭");
                                                                                            return;
                                                                                        }
                                                                                        try
                                                                                        {
                                                                                            long amount = Long.parseLong(args[1]);
                                                                                            if (amount <= 0)
                                                                                            {
                                                                                                player.sendMessage(ChatColor.RED + "金额必须大于0");
                                                                                                return;
                                                                                            }
                                                                                            if (guildManager.withdrawFromBank(guild.getName(), player.getUniqueId(), amount))
                                                                                            {
                                                                                                player.sendMessage(ChatColor.GREEN + "已取出 " + amount + " 从公会银行");
                                                                                            }
                                                                                            else
                                                                                            {
                                                                                                player.sendMessage(ChatColor.RED + "取款失败，余额不足或无权限");
                                                                                            }}

                                                                                            catch (NumberFormatException e)
                                                                                            {
                                                                                                player.sendMessage(ChatColor.RED + "无效的金额");
                                                                                            }}

                                                                                            private void handleDelete(Player player, String[] subArgs)
                                                                                            {
                                                                                                if (!player.hasPermission("guild.admin"))
                                                                                                {
                                                                                                    player.sendMessage(ChatColor.RED + "你没有权限使用此命令");
                                                                                                    return;
                                                                                                }
                                                                                                if (subArgs.length < 1)
                                                                                                {
                                                                                                    player.sendMessage(ChatColor.RED + "用法: /guild delete <公会名>");
                                                                                                    return;
                                                                                                }
                                                                                                if ("confirm".equalsIgnoreCase(subArgs[0]))
                                                                                                {

                                                                                                    String pendingName = pendingDeleteConfirm.remove(player.getUniqueId());
                                                                                                    if (pendingName == null)
                                                                                                    {
                                                                                                        player.sendMessage(ChatColor.RED + "请先使用 /guild delete <公会名> 发起删除");
                                                                                                        return;
                                                                                                    }
                                                                                                    Guild confirmGuild = guildManager.getGuild(pendingName);
                                                                                                    if (confirmGuild == null)
                                                                                                    {
                                                                                                        player.sendMessage(ChatColor.RED + "公会不存在");
                                                                                                        return;
                                                                                                    }
                                                                                                    if (guildManager.disbandGuild(confirmGuild.getName(), confirmGuild.getOwner()))
                                                                                                    {
                                                                                                        player.sendMessage(ChatColor.RED + "公会 [" + confirmGuild.getName() + "] 已被强制删除");
                                                                                                    }
                                                                                                    else
                                                                                                    {
                                                                                                        player.sendMessage(ChatColor.RED + "删除失败");
                                                                                                    }
                                                                                                    return;
                                                                                                }

                                                                                                    Guild guild = guildManager.getGuild(subArgs[0]);
                                                                                                    if (guild == null)
                                                                                                    {
                                                                                                        player.sendMessage(ChatColor.RED + "公会不存在");
                                                                                                        return;
                                                                                                    }
                                                                                                    pendingDeleteConfirm.put(player.getUniqueId(), subArgs[0].toLowerCase());
                                                                                                    player.sendMessage(ChatColor.RED + "警告：即将强制删除公会 [" + guild.getName() + "]");
                                                                                                    player.sendMessage(ChatColor.YELLOW + "请输入 /guild delete confirm 确认操作");
                                                                                                }

                                                                                                private void handleReload(Player player, String[] subArgs)
                                                                                                {
                                                                                                    if (!player.hasPermission("guild.admin"))
                                                                                                    {
                                                                                                        player.sendMessage(ChatColor.RED + "你没有权限使用此命令");
                                                                                                        return;
                                                                                                    }
                                                                                                    if (subArgs.length >= 1 && "database".equalsIgnoreCase(subArgs[0]))
                                                                                                    {
                                                                                                        plugin.reloadAll();
                                                                                                        plugin.getDatabaseManager().reload();
                                                                                                        player.sendMessage(ChatColor.GREEN + "配置文件及数据库已全部重载");
                                                                                                    }
                                                                                                    else
                                                                                                    {
                                                                                                        plugin.reloadAll();
                                                                                                        player.sendMessage(ChatColor.GREEN + "插件已完整重载（配置、语言、货币系统、GUI设置）");
                                                                                                        player.sendMessage(ChatColor.GRAY + "提示: 如修改了数据库连接信息，请使用 /guild reload database");
                                                                                                    }}

                                                                                                }
