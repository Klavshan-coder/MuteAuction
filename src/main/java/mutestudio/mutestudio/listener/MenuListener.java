package mutestudio.mutestudio.listener;

import mutestudio.mutestudio.MuteAuction;
import mutestudio.mutestudio.menu.MenuHolder;
import mutestudio.mutestudio.menu.MenuSession;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class MenuListener implements Listener {

    private final MuteAuction pl;
    private final Map<UUID, Long> lastClick = new HashMap<>();

    public MenuListener(MuteAuction pl) {
        this.pl = pl;
    }

    private static Object holder(Inventory inv) {
        try {
            return inv.getHolder(false);
        } catch (Throwable t) {
            return inv.getHolder();
        }
    }

    private static MenuSession session(Inventory inv) {
        if (inv == null) return null;
        return holder(inv) instanceof MenuHolder h ? h.session : null;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        MenuSession s = session(e.getInventory());
        if (s == null) return;
        HumanEntity who = e.getWhoClicked();
        if (!(who instanceof Player p)) {
            e.setCancelled(true);
            return;
        }
        int raw = e.getRawSlot();
        int top = e.getInventory().getSize();
        ClickType click = e.getClick();
        if (s.isSellGui()) {
            if (click == ClickType.DOUBLE_CLICK) {
                e.setCancelled(true);
                return;
            }
            if (raw >= top) return;
            if (s.isItemSlot(raw)) return;
        }
        e.setCancelled(true);
        if (raw < 0 || raw >= top) return;
        long now = System.currentTimeMillis();
        Long last = lastClick.get(p.getUniqueId());
        if (last != null && now - last < 80) return;
        lastClick.put(p.getUniqueId(), now);
        try {
            s.click(raw, click);
        } catch (Throwable t) {
            pl.getLogger().warning("Ошибка обработки клика: " + t);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        MenuSession s = session(e.getInventory());
        if (s == null) return;
        int top = e.getInventory().getSize();
        for (int raw : e.getRawSlots()) {
            if (raw < top && !s.isItemSlot(raw)) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        Inventory inv = e.getInventory();
        if (inv == null || !(holder(inv) instanceof MenuHolder h)) return;
        MenuSession s = h.session;
        if (s.holder != h) return;
        pl.menus().closed(s);
    }

    public void forget(UUID id) {
        lastClick.remove(id);
    }
}
