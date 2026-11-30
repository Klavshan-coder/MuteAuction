package mutestudio.mutestudio.menu;

import mutestudio.mutestudio.config.ConfigService;
import mutestudio.mutestudio.config.PluginConfig;
import mutestudio.mutestudio.menu.content.LotListContent;
import mutestudio.mutestudio.menu.content.LotPreviewContent;
import mutestudio.mutestudio.menu.content.MenuContent;
import mutestudio.mutestudio.menu.content.SellContent;
import mutestudio.mutestudio.menu.render.TitleLayout;
import mutestudio.mutestudio.menu.session.MenuArguments;
import mutestudio.mutestudio.menu.session.MenuHolder;
import mutestudio.mutestudio.menu.session.MenuSession;
import mutestudio.mutestudio.menu.session.MenuToolkit;
import mutestudio.mutestudio.menu.template.MenuTemplate;
import mutestudio.mutestudio.model.LotFilter;
import mutestudio.mutestudio.model.SortOrder;
import mutestudio.mutestudio.service.DeliveryService;
import mutestudio.mutestudio.service.ListingService;
import mutestudio.mutestudio.service.SlotService;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

public final class MenuService implements MenuFeedback {

    private final ConfigService config;
    private final MenuToolkit toolkit;
    private final TitleLayout titles;
    private final SlotService slots;
    private final ListingService listings;
    private final DeliveryService delivery;
    private final Logger logger;
    private final Map<UUID, MenuSession> sessions = new ConcurrentHashMap<>();

    public MenuService(ConfigService config, MenuToolkit toolkit, TitleLayout titles, SlotService slots,
                       ListingService listings, DeliveryService delivery, Logger logger) {
        this.config = config;
        this.toolkit = toolkit;
        this.titles = titles;
        this.slots = slots;
        this.listings = listings;
        this.delivery = delivery;
        this.logger = logger;
    }

    public Optional<MenuSession> current(UUID player) {
        return Optional.ofNullable(sessions.get(player));
    }

    public MenuSession open(Player player, String id, Map<String, Object> args, MenuSession from) {
        MenuTemplate template = config.current().menus().get(id);
        if (template == null) {
            logger.warning("Меню не найдено: " + id);
            return null;
        }
        Map<String, Object> openArgs = args == null ? Map.of() : args;
        for (MenuSession ancestor = from; ancestor != null; ancestor = ancestor.parent()) {
            if (ancestor.template().id().equals(template.id())) {
                ancestor.arguments(openArgs);
                show(player, ancestor);
                return ancestor;
            }
        }
        MenuSession session = new MenuSession(player.getUniqueId(), template, from, content(template), toolkit, openArgs);
        show(player, session);
        return session;
    }

    private MenuContent content(MenuTemplate template) {
        return switch (template.kind()) {
            case HOME, VAULT -> new LotListContent(template, toolkit.lots(), config::current, titles);
            case CONFIRM, CONTAINER_VIEW -> new LotPreviewContent(template, toolkit.lotVariables());
            case SELL_GUI -> new SellContent(template, slots, listings, delivery, toolkit.messenger());
            case DEFAULT -> MenuContent.STATIC;
        };
    }

    private void show(Player player, MenuSession session) {
        MenuSession previous = sessions.put(player.getUniqueId(), session);
        if (previous != null && previous != session) previous.deactivate(player, false);
        session.show(player);
    }

    public void openSeller(Player player, UUID seller, String name, MenuSession from) {
        Map<String, Object> args = new HashMap<>();
        args.put(MenuArguments.FILTER, LotFilter.seller(seller, SortOrder.NEWEST));
        args.put(MenuArguments.LABEL, name == null ? "?" : name);
        open(player, MenuIds.HOME, args, from);
    }

    public void openSearch(Player player, LotFilter filter, String label, MenuSession from) {
        Map<String, Object> args = new HashMap<>();
        args.put(MenuArguments.FILTER, filter);
        if (label != null) args.put(MenuArguments.LABEL, label);
        open(player, MenuIds.HOME, args, from);
    }

    public void back(Player player, MenuSession session) {
        if (session.parent() != null) show(player, session.parent());
        else player.closeInventory();
    }

    public void closed(Player player, MenuHolder holder) {
        MenuSession session = holder.session();
        if (!session.owns(holder) || !sessions.remove(player.getUniqueId(), session)) return;
        session.deactivate(player, false);
    }

    public void death(Player player) {
        MenuSession session = sessions.remove(player.getUniqueId());
        if (session == null) return;
        session.deactivate(player, true);
        player.closeInventory();
    }

    public void quit(Player player) {
        MenuSession session = sessions.remove(player.getUniqueId());
        if (session != null) session.deactivate(player, false);
    }

    public void tick() {
        if (sessions.isEmpty()) return;
        for (MenuSession session : sessions.values()) {
            if (!session.needsTick()) continue;
            Player player = Bukkit.getPlayer(session.viewer());
            if (player == null) sessions.remove(session.viewer(), session);
            else session.tick(player);
        }
    }

    public void expireIdle() {
        long timeout = config.config().timings().sessionTimeout();
        long now = System.currentTimeMillis();
        for (MenuSession session : new ArrayList<>(sessions.values())) {
            Player player = Bukkit.getPlayer(session.viewer());
            if (player == null) {
                if (sessions.remove(session.viewer(), session)) session.deactivate(null, false);
            } else if (session.idleSince() + timeout <= now) {
                player.closeInventory();
                if (sessions.remove(session.viewer(), session)) session.deactivate(player, false);
            }
        }
    }

    public void closeAll() {
        for (MenuSession session : new ArrayList<>(sessions.values())) {
            Player player = Bukkit.getPlayer(session.viewer());
            sessions.remove(session.viewer(), session);
            session.deactivate(player, false);
            if (player != null) player.closeInventory();
        }
        sessions.clear();
    }

    @Override
    public void refresh(UUID player) {
        MenuSession session = sessions.get(player);
        Player online = Bukkit.getPlayer(player);
        if (session != null && online != null) session.refresh(online);
    }

    @Override
    public void visual(UUID player, String id) {
        MenuSession session = sessions.get(player);
        Player online = Bukkit.getPlayer(player);
        PluginConfig.Visual visual = config.config().visuals().get(id);
        if (session != null && online != null && visual != null) session.showVisual(visual.item(), visual.durationTicks(), online);
    }
}
