package mutestudio.mutestudio.menu.action;

import mutestudio.mutestudio.menu.MenuIds;
import mutestudio.mutestudio.menu.MenuService;
import mutestudio.mutestudio.menu.content.Paged;
import mutestudio.mutestudio.menu.content.SellContent;
import mutestudio.mutestudio.menu.session.MenuArguments;
import mutestudio.mutestudio.menu.session.MenuSession;
import mutestudio.mutestudio.model.AuctionLot;
import mutestudio.mutestudio.service.DeliveryService;
import mutestudio.mutestudio.service.ListingService;
import mutestudio.mutestudio.service.LotService;
import mutestudio.mutestudio.service.PricePolicy;
import mutestudio.mutestudio.service.PurchaseService;
import mutestudio.mutestudio.text.Messenger;
import mutestudio.mutestudio.text.TextRenderer;
import mutestudio.mutestudio.util.Sounds;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

public final class MenuActions {

    private final MenuService menus;
    private final LotService lots;
    private final ListingService listings;
    private final PurchaseService purchases;
    private final DeliveryService delivery;
    private final PricePolicy prices;
    private final Messenger messenger;
    private final TextRenderer text;

    public MenuActions(MenuService menus, LotService lots, ListingService listings, PurchaseService purchases,
                       DeliveryService delivery, PricePolicy prices, Messenger messenger, TextRenderer text) {
        this.menus = menus;
        this.lots = lots;
        this.listings = listings;
        this.purchases = purchases;
        this.delivery = delivery;
        this.prices = prices;
        this.messenger = messenger;
        this.text = text;
    }

    public void register(ActionExecutor executor) {
        executor.navigator((context, menu, args) -> menus.open(context.player(), menu, args, context.session()));
        executor.register((c, v) -> Sounds.play(c.player(), render(c, v)), "sound");
        executor.register((c, v) -> messenger.raw(c.player(), v, c.variables()), "message", "msg");
        executor.register((c, v) -> page(c, Paged::previousPage), "previous_page");
        executor.register((c, v) -> page(c, Paged::nextPage), "next_page");
        executor.register((c, v) -> page(c, paged -> {
            paged.nextSort();
            return true;
        }), "next_sorting");
        executor.register((c, v) -> refresh(c), "research", "refresh");
        executor.register((c, v) -> c.session().update(c.player(), c.slot()), "update");
        executor.register((c, v) -> {
            c.session().hideVisual(c.slot());
            refresh(c);
        }, "die");
        executor.register((c, v) -> menus.back(c.player(), c.session()), "back_or_close", "back");
        executor.register((c, v) -> c.player().closeInventory(), "close");
        executor.register((c, v) -> {
            if (c.lot() != null) delivery.take(c.player(), c.lot());
            refresh(c);
        }, "take_lot");
        executor.register((c, v) -> accept(c), "accept");
        executor.register((c, v) -> {
            purchases.buy(c.player(), target(c));
            menus.refresh(c.player().getUniqueId());
        }, "buy_lot");
        executor.register((c, v) -> {
            if (c.session().content() instanceof SellContent sell) sell.sell(c.player());
        }, "do_sell");
        executor.register((c, v) -> {
            listings.resell(c.player());
            refresh(c);
        }, "resell");
        executor.register((c, v) -> openBuy(c), "open_buy_menu");
        executor.register((c, v) -> quickBuy(c), "quick_buy");
        executor.register((c, v) -> {
            AuctionLot lot = c.lot();
            if (lot != null) menus.openSeller(c.player(), lot.seller(), lot.sellerName(), c.session());
        }, "open_seller_lots");
        executor.register((c, v) -> openContainer(c), "open_container_preview");
        executor.register((c, v) -> Messenger.dispatch(render(c, v)), "console");
        executor.register((c, v) -> {
            String command = render(c, v).trim();
            if (command.startsWith("/")) command = command.substring(1);
            if (!command.isEmpty()) c.player().performCommand(command);
        }, "chat", "player");
        executor.register((c, v) -> {
            String[] parts = v.trim().split("\\s+", 2);
            if (parts.length < 2) return;
            String value = render(c, parts[1]);
            c.session().parameter(parts[0], value);
            c.variables().put(parts[0], value);
        }, "set_param");
        executor.register((c, v) -> menus.visual(c.player().getUniqueId(), render(c, v)), "visual");
    }

    private String render(ActionContext context, String value) {
        return text.apply(value, context.player(), context.variables());
    }

    private void refresh(ActionContext context) {
        context.session().refresh(context.player());
    }

    private void page(ActionContext context, Predicate<Paged> change) {
        if (context.session().content() instanceof Paged paged && change.test(paged)) refresh(context);
    }

    private AuctionLot target(ActionContext context) {
        return context.lot() != null ? context.lot() : context.session().content().lot();
    }

    private void accept(ActionContext context) {
        MenuSession session = context.session();
        AuctionLot lot = session.content().lot();
        boolean bought = purchases.buy(context.player(), lot);
        if (bought || !lots.exists(lot)) menus.back(context.player(), session);
    }

    private boolean available(ActionContext context, AuctionLot lot) {
        if (purchases.available(context.player(), lot)) return true;
        refresh(context);
        return false;
    }

    private void openBuy(ActionContext context) {
        AuctionLot lot = context.lot();
        if (!available(context, lot)) return;
        Player player = context.player();
        if (lot.seller().equals(player.getUniqueId())) {
            delivery.take(player, lot);
            refresh(context);
            return;
        }
        open(context, prices.suspicious(lot) ? MenuIds.SUSPICIOUS : MenuIds.CONFIRM, lot);
    }

    private void quickBuy(ActionContext context) {
        AuctionLot lot = context.lot();
        if (!available(context, lot)) return;
        if (prices.suspicious(lot)) {
            openBuy(context);
            return;
        }
        purchases.buy(context.player(), lot);
        refresh(context);
    }

    private void openContainer(ActionContext context) {
        AuctionLot lot = context.lot();
        if (!available(context, lot)) return;
        open(context, lot.materialKey().endsWith("bundle") ? MenuIds.BUNDLE : MenuIds.CONTAINER, lot);
    }

    private void open(ActionContext context, String menu, AuctionLot lot) {
        Map<String, Object> args = new HashMap<>();
        args.put(MenuArguments.LOT, lot);
        menus.open(context.player(), menu, args, context.session());
    }
}
