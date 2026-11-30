package mutestudio.mutestudio.listener;

import mutestudio.mutestudio.menu.MenuService;
import mutestudio.mutestudio.menu.session.MenuHolder;
import mutestudio.mutestudio.menu.session.MenuSession;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

import java.util.logging.Level;
import java.util.logging.Logger;

public final class MenuListener implements Listener {

    private final MenuService menus;
    private final Logger logger;

    public MenuListener(MenuService menus, Logger logger) {
        this.menus = menus;
        this.logger = logger;
    }

    private static MenuHolder holder(Inventory inventory) {
        return inventory != null && inventory.getHolder(false) instanceof MenuHolder holder ? holder : null;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        MenuHolder holder = holder(event.getInventory());
        if (holder == null) return;
        if (!(event.getWhoClicked() instanceof Player player)) {
            event.setCancelled(true);
            return;
        }
        MenuSession session = holder.session();
        int raw = event.getRawSlot();
        int top = event.getInventory().getSize();
        ClickType click = event.getClick();
        if (session.holdsItems()) {
            if (click == ClickType.DOUBLE_CLICK) {
                event.setCancelled(true);
                return;
            }
            if (raw >= top || session.editable(raw)) return;
        }
        event.setCancelled(true);
        if (raw < 0 || raw >= top || !session.owns(holder) || !session.active()) return;
        try {
            session.click(player, raw, click);
        } catch (RuntimeException e) {
            logger.log(Level.WARNING, "Ошибка обработки клика в меню " + session.template().id(), e);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        MenuHolder holder = holder(event.getInventory());
        if (holder == null) return;
        int top = event.getInventory().getSize();
        for (int raw : event.getRawSlots()) {
            if (raw < top && !holder.session().editable(raw)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        MenuHolder holder = holder(event.getInventory());
        if (holder != null && event.getPlayer() instanceof Player player) menus.closed(player, holder);
    }
}
