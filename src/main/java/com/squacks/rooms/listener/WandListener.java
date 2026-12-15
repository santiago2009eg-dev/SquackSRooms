package com.squacks.rooms.listener;

import com.squacks.rooms.SquackSRooms;
import com.squacks.rooms.util.Util;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

public class WandListener implements Listener {
    private final SquackSRooms plugin;

    public WandListener(SquackSRooms plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Block b = e.getClickedBlock();
        if (b == null || !plugin.rooms().isWand(e.getItem())) return;
        Player p = e.getPlayer();
        if (!p.hasPermission("squackrooms.admin")) return;
        e.setCancelled(true);
        int idx;
        if (e.getAction() == Action.LEFT_CLICK_BLOCK) idx = 0;
        else if (e.getAction() == Action.RIGHT_CLICK_BLOCK) idx = 1;
        else return;
        plugin.rooms().setPos(p, idx, b.getLocation());
        plugin.messages().send(p, "pos-set", "%n%", String.valueOf(idx + 1), "%pos%", Util.fmtPos(b.getLocation()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (plugin.rooms().isWand(e.getPlayer().getInventory().getItemInMainHand())) e.setCancelled(true);
    }
}
