package mutestudio.mutestudio.menu;

import mutestudio.mutestudio.MuteAuction;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class MenuManager {

    private final MuteAuction pl;
    private final Map<String, MenuTemplate> defs = new HashMap<>();
    private final Map<UUID, MenuSession> current = new HashMap<>();

    public MenuManager(MuteAuction pl) {
        this.pl = pl;
    }

    public int load(File dir) {
        defs.clear();
        scan(dir);
        return defs.size();
    }

    private void scan(File dir) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) {
                scan(f);
                continue;
            }
            if (!f.getName().toLowerCase(Locale.ROOT).endsWith(".yml")) continue;
            try {
                MenuTemplate d = MenuTemplate.load(f);
                if (d != null && !d.id.isEmpty()) defs.put(d.id, d);
            } catch (Exception e) {
                pl.getLogger().warning("Меню " + f.getName() + " не загружено: " + e.getMessage());
            }
        }
    }

    public boolean exists(String id) {
        return id != null && defs.containsKey(MenuTemplate.normalize(id));
    }

    public MenuSession current(Player p) {
        return current.get(p.getUniqueId());
    }

    public MenuSession open(Player p, String id, Map<String, Object> args, MenuSession from) {
        MenuTemplate def = id == null ? null : defs.get(MenuTemplate.normalize(id));
        if (def == null) {
            pl.getLogger().warning("Меню не найдено: " + id);
            return null;
        }
        for (MenuSession a = from; a != null; a = a.parent) {
            if (a.def.id.equals(def.id)) {
                a.applyArgs(args);
                switchTo(p, a);
                return a;
            }
        }
        MenuSession s = new MenuSession(pl, p, def, args == null ? new LinkedHashMap<>() : args, from);
        switchTo(p, s);
        return s;
    }

    private void switchTo(Player p, MenuSession s) {
        MenuSession old = current.get(p.getUniqueId());
        if (old != null && old != s) {
            old.switching = true;
            old.leave();
        }
        current.put(p.getUniqueId(), s);
        s.switching = true;
        try {
            s.open();
        } finally {
            s.switching = false;
            if (old != null) old.switching = false;
        }
    }

    public void rawOpen(Player p, Inventory inv, MenuSession s) {
        p.openInventory(inv);
    }

    public void back(MenuSession s) {
        if (s.parent != null) switchTo(s.player, s.parent);
        else s.player.closeInventory();
    }

    public void openSeller(Player p, UUID seller, String name, MenuSession from) {
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("__seller", seller);
        a.put("__seller_name", name == null ? "?" : name);
        open(p, pl.settings().ahMenu, a, from);
    }

    public void visual(Player p, String id) {
        MenuSession s = current.get(p.getUniqueId());
        if (s == null) return;
        Map<String, Object> v = pl.settings().visual.get(id);
        if (v != null) s.showVisual(v);
    }

    public void closed(MenuSession s) {
        if (s.switching) return;
        s.leave();
        current.remove(s.player.getUniqueId(), s);
    }

    public void quit(Player p) {
        MenuSession s = current.remove(p.getUniqueId());
        if (s != null) s.leave();
    }

    public void death(Player p) {
        MenuSession s = current.remove(p.getUniqueId());
        if (s != null) {
            s.leave(true);
            s.switching = true;
            p.closeInventory();
        }
    }

    public void closeAll() {
        for (MenuSession s : new ArrayList<>(current.values())) {
            s.leave();
            s.switching = true;
            try {
                s.player.closeInventory();
            } catch (Throwable ignored) {
            }
        }
        current.clear();
    }
}
