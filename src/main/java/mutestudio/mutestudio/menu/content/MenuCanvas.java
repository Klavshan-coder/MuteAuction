package mutestudio.mutestudio.menu.content;

import mutestudio.mutestudio.menu.template.MenuItem;
import mutestudio.mutestudio.model.AuctionLot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

public interface MenuCanvas {

    int size();

    void item(int slot, MenuItem item);

    void lot(int slot, AuctionLot lot, MenuItem section);

    void preview(int slot, AuctionLot lot, MenuItem section);

    void raw(int slot, ItemStack stack);

    Inventory inventory();
}
