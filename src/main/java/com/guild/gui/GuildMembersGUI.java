package com.guild.gui;
import com.guild.GuildPlugin;
import com.guild.guild.Guild;
import com.guild.guild.GuildMember;
import com.guild.utils.VersionCompat;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class GuildMembersGUI
{
    public static final int PAGE_SIZE = 28;

    private static final int[] SLOTS = { 10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43 };

    private static final Map<UUID, Integer> pages = new ConcurrentHashMap<>();

    public static void openGUI(GuildPlugin plugin, Player player, Guild guild)
    {
        openGUI(plugin, player, guild, 0);
    }

    public static void openGUI(GuildPlugin plugin, Player player, Guild guild, int page)
    {
        if (!plugin.getFeatureConfig().isGuiEnabled())
        {
            player.sendMessage(plugin.getMessage("guild.feature-disabled"));
            return;
        }
        if (guild == null)
        {
            return;
        }
        List<UUID> ids = new ArrayList<>(guild.getMembers().keySet());
        int totalPages = Math.max(1, (ids.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        if (page < 0) page = 0;
        if (page >= totalPages) page = totalPages - 1;
        pages.put(player.getUniqueId(), page);
        Inventory inv = Bukkit.createInventory(new SimpleGuildGUIHolder("members"), 54,
            GuiBuilder.color("&6&l公会成员 &7(" + (page + 1) + "/" + totalPages + ")"));
        GuiBuilder.drawBorder(inv, 6, GuiBuilder.DECORATION_MATERIAL);
        int start = page * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE && start + i < ids.size(); i++)
        {
            UUID uuid = ids.get(start + i);
            GuildMember member = guild.getMember(uuid);
            if (member == null) continue;
            String name = plugin.getGuildManager().getPlayerNameCached(uuid);
            String display = member.getNickname() != null && !member.getNickname().isEmpty() ? member.getNickname() : name;
            inv.setItem(SLOTS[i], VersionCompat.createPlayerHead(uuid, member.getRole().getColor() + display,
                GuiBuilder.color(GuiBuilder.COLOR_INFO + "职位: " + member.getRole().getDisplayName()),
                GuiBuilder.color(GuiBuilder.COLOR_INFO + "总贡献: &e" + member.getTotalContribution()),
                GuiBuilder.color(GuiBuilder.COLOR_INFO + "今日贡献: &e" + member.getDailyContribution()),
                "",
                GuiBuilder.color("&e点击管理该成员")));
        }
        if (page > 0)
        {
            inv.setItem(45, GuiBuilder.createItem(VersionCompat.getArrowMaterial(), GuiBuilder.COLOR_SUCCESS + "上一页",
                GuiBuilder.COLOR_INFO + "点击查看上一页"));
        }
        inv.setItem(48, GuiBuilder.backButton());
        inv.setItem(49, GuiBuilder.createItem(VersionCompat.getBookMaterial(), GuiBuilder.COLOR_PRIMARY + "成员列表",
            GuiBuilder.COLOR_INFO + "第 " + (page + 1) + "/" + totalPages + " 页",
            GuiBuilder.COLOR_INFO + "共 " + ids.size() + " 名成员"));
        if (page < totalPages - 1)
        {
            inv.setItem(53, GuiBuilder.createItem(VersionCompat.getArrowMaterial(), GuiBuilder.COLOR_SUCCESS + "下一页",
                GuiBuilder.COLOR_INFO + "点击查看下一页"));
        }
        player.openInventory(inv);
    }

    public static int getPage(Player player)
    {
        Integer page = pages.get(player.getUniqueId());
        return page != null ? page : 0;
    }

    public static void remove(Player player)
    {
        pages.remove(player.getUniqueId());
    }
}
