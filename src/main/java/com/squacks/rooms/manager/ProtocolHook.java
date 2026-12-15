package com.squacks.rooms.manager;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.wrappers.WrappedDataValue;
import com.comphenix.protocol.wrappers.WrappedDataWatcher;
import com.squacks.rooms.SquackSRooms;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Aislado en su propia clase para que el plugin cargue aunque ProtocolLib no este instalado. */
final class ProtocolHook {
    private final SquackSRooms plugin;
    private final GlowManager glow;
    private final ProtocolManager pm;
    private PacketAdapter adapter;

    ProtocolHook(SquackSRooms plugin, GlowManager glow) {
        this.plugin = plugin;
        this.glow = glow;
        this.pm = ProtocolLibrary.getProtocolManager();
    }

    void register() {
        adapter = new PacketAdapter(plugin, ListenerPriority.HIGH, PacketType.Play.Server.ENTITY_METADATA) {
            @Override
            public void onPacketSending(PacketEvent e) {
                try {
                    Player viewer = e.getPlayer();
                    if (viewer == null) return;
                    UUID target = glow.playerForEntity(e.getPacket().getIntegers().read(0));
                    if (target == null || target.equals(viewer.getUniqueId())) return;
                    String tg = glow.groupOf(target);
                    if (tg == null || !tg.equals(glow.groupOf(viewer.getUniqueId()))) return;
                    PacketContainer pk = e.getPacket().deepClone();
                    List<WrappedDataValue> list = new ArrayList<>(pk.getDataValueCollectionModifier().read(0));
                    boolean changed = false;
                    for (int i = 0; i < list.size(); i++) {
                        WrappedDataValue v = list.get(i);
                        if (v.getIndex() == 0 && v.getValue() instanceof Byte) {
                            byte b = (Byte) v.getValue();
                            list.set(i, new WrappedDataValue(0, v.getSerializer(), (byte) (b | 0x40)));
                            changed = true;
                        }
                    }
                    if (!changed) return;
                    pk.getDataValueCollectionModifier().write(0, list);
                    e.setPacket(pk);
                } catch (Exception ignored) {
                }
            }
        };
        pm.addPacketListener(adapter);
    }

    void unregister() {
        if (adapter != null) pm.removePacketListener(adapter);
    }

    private static byte baseFlags(Player t) {
        byte f = 0;
        if (t.getFireTicks() > 0) f |= 0x01;
        if (t.isSneaking()) f |= 0x02;
        if (t.isSprinting()) f |= 0x08;
        if (t.isSwimming()) f |= 0x10;
        if (t.isInvisible()) f |= 0x20;
        if (t.isGliding()) f |= (byte) 0x80;
        return f;
    }

    /** Envia SOLO a 'viewer' el estado de brillo de 'target'. */
    void send(Player viewer, Player target, boolean glowOn) {
        if (!viewer.isOnline() || !target.isOnline()) return;
        try {
            PacketContainer pk = pm.createPacket(PacketType.Play.Server.ENTITY_METADATA);
            pk.getIntegers().write(0, target.getEntityId());
            byte flags = baseFlags(target);
            if (glowOn) flags |= 0x40;
            List<WrappedDataValue> vals = new ArrayList<>();
            vals.add(new WrappedDataValue(0, WrappedDataWatcher.Registry.get(Byte.class), flags));
            pk.getDataValueCollectionModifier().write(0, vals);
            pm.sendServerPacket(viewer, pk);
        } catch (Exception ex) {
            plugin.getLogger().warning("Error enviando paquete de brillo: " + ex.getMessage());
        }
    }
}
