package mutestudio.mutestudio.service;

import mutestudio.mutestudio.model.AuctionLot;
import mutestudio.mutestudio.text.Messenger;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.logging.Logger;

public final class DeliveryService {

    private final LotService lots;
    private final Messenger messenger;
    private final Logger logger;

    public DeliveryService(LotService lots, Messenger messenger, Logger logger) {
        this.lots = lots;
        this.messenger = messenger;
        this.logger = logger;
    }

    public boolean fits(Player player, ItemStack item) {
        int need = item.getAmount();
        int max = Math.max(1, item.getMaxStackSize());
        for (ItemStack slot : player.getInventory().getStorageContents()) {
            if (slot == null || slot.getType().isAir()) need -= max;
            else if (slot.isSimilar(item)) need -= Math.max(0, max - slot.getAmount());
            if (need <= 0) return true;
        }
        return false;
    }

    public boolean give(Player player, ItemStack item, boolean notify) {
        if (fits(player, item)) {
            addOrStore(player, item);
            return true;
        }
        store(player, item);
        if (notify) messenger.send(player, "err_full_inv_added_to_vault");
        return false;
    }

    public void store(Player player, ItemStack item) {
        if (lots.createStored(player.getUniqueId(), player.getName(), item) == null) {
            logger.warning("Не удалось сохранить предмет в хранилище " + player.getName() + ", предмет выброшен рядом с игроком.");
            player.getWorld().dropItemNaturally(player.getLocation(), item.clone());
        }
    }

    private void addOrStore(Player player, ItemStack item) {
        Map<Integer, ItemStack> left = player.getInventory().addItem(item.clone());
        for (ItemStack rest : left.values()) {
            if (rest != null && !rest.getType().isAir()) store(player, rest);
        }
    }

    public void take(Player player, AuctionLot lot) {
        if (!lots.exists(lot)) {
            messenger.send(player, "outdated_lot");
            return;
        }
        if (lot.isStored()) takeStored(player, lot);
        else takeActive(player, lot);
    }

    private void takeActive(Player player, AuctionLot lot) {
        if (!lot.seller().equals(player.getUniqueId())) {
            messenger.send(player, "not_owner_lot");
            return;
        }
        ItemStack item = lot.item();
        if (!fits(player, item)) {
            lots.moveToStorage(lot);
            messenger.send(player, "err_full_inv_added_to_vault");
            return;
        }
        if (!lots.remove(lot)) {
            messenger.send(player, "lots_add_error");
            return;
        }
        addOrStore(player, item);
        messenger.send(player, "item_taken");
    }

    private void takeStored(Player player, AuctionLot lot) {
        if (!lot.owner().equals(player.getUniqueId())) {
            messenger.send(player, "not_owner_lot");
            return;
        }
        ItemStack item = lot.item();
        if (!fits(player, item)) {
            messenger.send(player, "vault_take_inv_is_full");
            return;
        }
        if (!lots.remove(lot)) {
            messenger.send(player, "lots_add_error");
            return;
        }
        addOrStore(player, item);
    }
}
