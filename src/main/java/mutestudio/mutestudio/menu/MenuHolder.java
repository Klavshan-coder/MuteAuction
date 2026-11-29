package mutestudio.mutestudio.menu;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class MenuHolder implements InventoryHolder {

    public final MenuSession session;
    public Inventory inventory;

    public MenuHolder(MenuSession session) {
        this.session = session;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
