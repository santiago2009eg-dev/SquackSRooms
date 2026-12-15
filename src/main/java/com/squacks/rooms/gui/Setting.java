package com.squacks.rooms.gui;

import com.squacks.rooms.manager.ConfigManager;
import com.squacks.rooms.util.Util;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** Un ajuste editable desde la GUI (se guarda directo en el .yml correspondiente). */
public final class Setting {
    public enum Type { BOOL, INT, DOUBLE, CHOICE }

    public final String file, path, label;
    public final Material icon;
    public final Type type;
    public final double step, min, max;
    public final List<String> options;

    private Setting(String file, String path, String label, Material icon, Type type, double step, double min, double max, List<String> options) {
        this.file = file; this.path = path; this.label = label; this.icon = icon; this.type = type;
        this.step = step; this.min = min; this.max = max; this.options = options;
    }

    public static Setting bool(String file, String path, String label, Material icon) {
        return new Setting(file, path, label, icon, Type.BOOL, 0, 0, 0, List.of());
    }

    public static Setting integer(String file, String path, String label, Material icon, int step, int min, int max) {
        return new Setting(file, path, label, icon, Type.INT, step, min, max, List.of());
    }

    public static Setting decimal(String file, String path, String label, Material icon, double step, double min, double max) {
        return new Setting(file, path, label, icon, Type.DOUBLE, step, min, max, List.of());
    }

    public static Setting choice(String file, String path, String label, Material icon, String... opts) {
        return new Setting(file, path, label, icon, Type.CHOICE, 0, 0, 0, List.of(opts));
    }

    private String display(YamlConfiguration y) {
        switch (type) {
            case BOOL: return y.getBoolean(path) ? "&aActivado" : "&cDesactivado";
            case INT: return String.valueOf(y.getInt(path));
            case DOUBLE: return String.valueOf(y.getDouble(path));
            default: return y.getString(path, options.get(0));
        }
    }

    public ItemStack item(ConfigManager cm) {
        YamlConfiguration y = cm.get(file);
        ItemStack it = new ItemStack(icon);
        ItemMeta m = it.getItemMeta();
        m.setDisplayName(Util.color("&e" + label));
        List<String> lore = new ArrayList<>();
        lore.add(Util.color("&7Valor: &f" + display(y)));
        switch (type) {
            case BOOL: lore.add(Util.color("&8Clic: alternar")); break;
            case CHOICE: lore.add(Util.color("&8Clic izq: siguiente | Clic der: anterior")); break;
            default: lore.add(Util.color("&8Izq +" + step + " | Der -" + step + " | Shift x5"));
        }
        lore.add(Util.color("&8" + file + ".yml > " + path));
        m.setLore(lore);
        it.setItemMeta(m);
        return it;
    }

    public void click(ConfigManager cm, ClickType ct) {
        YamlConfiguration y = cm.get(file);
        boolean left = ct.isLeftClick();
        double mult = ct.isShiftClick() ? 5 : 1;
        switch (type) {
            case BOOL: y.set(path, !y.getBoolean(path)); break;
            case INT: {
                double v = y.getInt(path) + (left ? 1 : -1) * step * mult;
                y.set(path, (int) Math.max(min, Math.min(max, v)));
                break;
            }
            case DOUBLE: {
                double v = y.getDouble(path) + (left ? 1 : -1) * step * mult;
                v = Math.max(min, Math.min(max, v));
                y.set(path, Math.round(v * 100.0) / 100.0);
                break;
            }
            default: {
                int i = options.indexOf(y.getString(path, options.get(0)));
                i = left ? i + 1 : i - 1;
                if (i >= options.size()) i = 0;
                if (i < 0) i = options.size() - 1;
                y.set(path, options.get(i));
            }
        }
        cm.save(file);
    }
}
