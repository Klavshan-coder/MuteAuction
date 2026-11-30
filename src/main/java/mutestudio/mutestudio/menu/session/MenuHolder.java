package mutestudio.mutestudio.menu.session;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class MenuHolder implements InventoryHolder {

    private final MenuSession session;
    private Inventory inventory;

    MenuHolder(MenuSession session) {
        this.session = session;
    }

    void bind(Inventory inventory) {
        this.inventory = inventory;
    }

    public MenuSession session() {
        return session;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
