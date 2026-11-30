package mutestudio.mutestudio.service;

import mutestudio.mutestudio.hook.EconomyProvider;
import mutestudio.mutestudio.menu.MenuFeedback;
import mutestudio.mutestudio.model.AuctionLot;
import mutestudio.mutestudio.text.Messenger;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.logging.Logger;

public final class PurchaseService {

    private final LotService lots;
    private final EconomyProvider economy;
    private final DeliveryService delivery;
    private final PricePolicy prices;
    private final AccessService access;
    private final Messenger messenger;
    private final MenuFeedback feedback;
    private final Logger logger;

    public PurchaseService(LotService lots, EconomyProvider economy, DeliveryService delivery, PricePolicy prices,
                           AccessService access, Messenger messenger, MenuFeedback feedback, Logger logger) {
        this.lots = lots;
        this.economy = economy;
        this.delivery = delivery;
        this.prices = prices;
        this.access = access;
        this.messenger = messenger;
        this.feedback = feedback;
        this.logger = logger;
    }

    public boolean available(Player player, AuctionLot lot) {
        if (lot != null && lots.exists(lot) && lot.isActive()) return true;
        messenger.send(player, "outdated_lot");
        return false;
    }

    public boolean buy(Player buyer, AuctionLot lot) {
        if (!access.ready(buyer) || !available(buyer, lot)) return false;
        if (lot.seller().equals(buyer.getUniqueId())) {
            messenger.send(buyer, "not_owner_lot");
            return false;
        }
        if (lot.isProtected(System.currentTimeMillis())) {
            messenger.send(buyer, "lot_protected");
            return false;
        }
        double price = lot.price();
        if (!economy.has(buyer, price) || !economy.withdraw(buyer, price)) {
            messenger.send(buyer, "insufficient_balance");
            return false;
        }
        if (!lots.remove(lot)) {
            economy.deposit(buyer, price);
            messenger.send(buyer, "outdated_lot");
            return false;
        }
        OfflinePlayer seller = Bukkit.getOfflinePlayer(lot.seller());
        if (!economy.deposit(seller, price)) {
            economy.deposit(buyer, price);
            if (!lots.restore(lot)) logger.severe("Лот #" + lot.id() + " не удалось вернуть после ошибки экономики: " + lot.item());
            logger.warning("Не удалось зачислить деньги продавцу " + lot.sellerName() + " за лот #" + lot.id() + ", покупка отменена.");
            messenger.send(buyer, "lots_add_error");
            return false;
        }
        delivery.give(buyer, lot.item(), true);
        Map<String, Object> placeholders = prices.itemPlaceholders(lot.item(), price);
        messenger.send(buyer, "buy_success", placeholders);
        Player online = Bukkit.getPlayer(lot.seller());
        if (online != null) {
            placeholders.put("buyer", buyer.getName());
            messenger.send(online, "on_sell_lot", placeholders);
            feedback.refresh(online.getUniqueId());
        }
        return true;
    }
}
