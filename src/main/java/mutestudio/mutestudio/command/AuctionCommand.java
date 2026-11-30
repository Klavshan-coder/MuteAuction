package mutestudio.mutestudio.command;

import mutestudio.mutestudio.menu.MenuIds;
import mutestudio.mutestudio.menu.MenuService;
import mutestudio.mutestudio.menu.session.MenuArguments;
import mutestudio.mutestudio.model.AuctionLot;
import mutestudio.mutestudio.model.LotFilter;
import mutestudio.mutestudio.model.SortOrder;
import mutestudio.mutestudio.resourcepack.ResourcePackService;
import mutestudio.mutestudio.service.AccessService;
import mutestudio.mutestudio.service.ItemTagService;
import mutestudio.mutestudio.service.ListingService;
import mutestudio.mutestudio.service.LotService;
import mutestudio.mutestudio.text.ItemNames;
import mutestudio.mutestudio.text.Messenger;
import mutestudio.mutestudio.text.Placeholders;
import mutestudio.mutestudio.config.LangConfig;
import mutestudio.mutestudio.util.Format;
import org.bukkit.Server;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.regex.Pattern;

public final class AuctionCommand implements CommandExecutor, TabCompleter {

    public static final String ADMIN_PERMISSION = "muteauction.admin";
    private static final String SEARCH_PRICE_PERMISSION = "muteauction.search.price";
    private static final Pattern PRICE_TOKEN = Pattern.compile("[0-9.,]+[kKкКmMbB]*");
    private static final List<String> PLAYER_COMMANDS = List.of("sell", "dsell", "sellgui", "search", "ssearch", "rent", "vault", "rp", "help");
    private static final List<String> ADMIN_COMMANDS = List.of("reload", "admin");

    private final Server server;
    private final MenuService menus;
    private final LotService lots;
    private final ListingService listings;
    private final AccessService access;
    private final ItemTagService tags;
    private final ResourcePackService resourcePack;
    private final Messenger messenger;
    private final ItemNames names;
    private final Supplier<LangConfig> lang;
    private final BooleanSupplier reload;

    public AuctionCommand(Server server, MenuService menus, LotService lots, ListingService listings, AccessService access,
                          ItemTagService tags, ResourcePackService resourcePack, Messenger messenger, ItemNames names,
                          Supplier<LangConfig> lang, BooleanSupplier reload) {
        this.server = server;
        this.menus = menus;
        this.lots = lots;
        this.listings = listings;
        this.access = access;
        this.tags = tags;
        this.resourcePack = resourcePack;
        this.messenger = messenger;
        this.names = names;
        this.lang = lang;
        this.reload = reload;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        if (ADMIN_COMMANDS.contains(sub)) {
            if (!sender.hasPermission(ADMIN_PERMISSION)) {
                messenger.send(sender, "no_permission");
            } else if (sub.equals("reload")) {
                if (reload.getAsBoolean()) messenger.send(sender, "reloaded");
            } else {
                admin(sender, args);
            }
            return true;
        }
        if (!(sender instanceof Player player)) {
            messenger.send(sender, "only_players");
            return true;
        }
        if (sub.isEmpty()) {
            openMenu(player, MenuIds.HOME, Map.of());
            return true;
        }
        String value = args.length > 1 ? args[1] : null;
        String[] rest = Arrays.copyOfRange(args, 1, args.length);
        switch (sub) {
            case "sell" -> sell(player, value, false);
            case "dsell" -> sell(player, value, true);
            case "sellgui" -> openSellGui(player, value);
            case "rent" -> openMenu(player, MenuIds.RENT, Map.of());
            case "vault" -> openMenu(player, MenuIds.VAULT, Map.of());
            case "search" -> search(player, rest, false);
            case "ssearch" -> search(player, rest, true);
            case "rp" -> resendPack(player);
            case "help" -> messenger.send(player, "ah_help");
            default -> openSellerLots(player, args[0]);
        }
        return true;
    }

    private void sell(Player player, String price, boolean protect) {
        listings.sellFromHand(player, price, protect);
        menus.refresh(player.getUniqueId());
    }

    private void openSellGui(Player player, String price) {
        if (!access.ready(player) || !listings.validSellPrice(player, price)) return;
        Map<String, Object> args = new HashMap<>();
        args.put(MenuArguments.PRICE, Format.parsePrice(price));
        menus.open(player, MenuIds.SELL, args, null);
    }

    private void admin(CommandSender sender, String[] args) {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (action.equals("rp")) {
            resourcePack.start();
            if (resourcePack.active()) {
                resourcePack.sendAll();
                messenger.send(sender, "rp_reloaded", Placeholders.of("url", resourcePack.url()));
            } else {
                messenger.send(sender, "rp_disabled");
            }
            return;
        }
        if (action.equals("open") && args.length >= 3) {
            Player target = server.getPlayerExact(args[2]);
            if (target == null || !access.ready(target)) return;
            Map<String, Object> menuArgs = new HashMap<>();
            menuArgs.put(MenuArguments.CATEGORY, args.length >= 4 ? args[3] : LotFilter.ALL_CATEGORIES);
            menus.open(target, MenuIds.HOME, menuArgs, menus.current(target.getUniqueId()).orElse(null));
        }
    }

    private void openMenu(Player player, String menu, Map<String, Object> args) {
        if (access.ready(player)) menus.open(player, menu, args, null);
    }

    private void resendPack(Player player) {
        if (!resourcePack.active()) {
            messenger.send(player, "rp_disabled");
            return;
        }
        resourcePack.send(player);
        messenger.send(player, "rp_sent");
    }

    private void openSellerLots(Player player, String name) {
        if (!access.ready(player)) return;
        Player online = server.getPlayerExact(name);
        UUID id;
        String sellerName;
        if (online != null) {
            id = online.getUniqueId();
            sellerName = online.getName();
        } else {
            Optional<AuctionLot> latest = lots.latestBySellerName(name);
            if (latest.isEmpty()) {
                messenger.send(player, "ah_help");
                return;
            }
            id = latest.get().seller();
            sellerName = latest.get().sellerName();
        }
        menus.openSeller(player, id, sellerName, null);
    }

    private void search(Player player, String[] words, boolean byUnit) {
        boolean canLimit = player.hasPermission(SEARCH_PRICE_PERMISSION);
        if (byUnit && !canLimit) {
            messenger.send(player, "no_permission");
            return;
        }
        List<String> query = new ArrayList<>(Arrays.asList(words));
        double limit = -1;
        if (query.size() >= 2) {
            String last = query.get(query.size() - 1);
            double price = Format.parsePrice(last);
            if (!Double.isNaN(price) && PRICE_TOKEN.matcher(last).matches()) {
                query.remove(query.size() - 1);
                if (canLimit) limit = price;
            }
        }
        if (byUnit && limit <= 0) {
            messenger.send(player, "ah_help");
            return;
        }
        String text = Format.cleanInput(String.join(" ", query));
        String title = null;
        if (text.isEmpty()) {
            ItemStack hand = player.getInventory().getItemInMainHand();
            if (hand.getType().isAir()) {
                messenger.send(player, "search_require_hand");
                return;
            }
            text = hand.getType().name().toLowerCase(Locale.ROOT);
            title = names.get(text) + lang.get().get("ah.search.similar");
        }
        if (!access.ready(player)) return;
        List<String> expressions = tags.resolveSearch(text);
        LotFilter filter = LotFilter.search(text, expressions, SortOrder.NEWEST, byUnit ? -1 : limit, byUnit ? limit : -1);
        if (expressions.isEmpty() && lots.query(filter).isEmpty()) {
            messenger.send(player, "search_not_found");
            return;
        }
        menus.openSearch(player, filter, title, null);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length != 1) return out;
        String typed = args[0].toLowerCase(Locale.ROOT);
        for (String sub : PLAYER_COMMANDS) {
            if (sub.startsWith(typed)) out.add(sub);
        }
        if (sender.hasPermission(ADMIN_PERMISSION)) {
            for (String sub : ADMIN_COMMANDS) {
                if (sub.startsWith(typed)) out.add(sub);
            }
        }
        for (Player online : server.getOnlinePlayers()) {
            if (online.getName().toLowerCase(Locale.ROOT).startsWith(typed)) out.add(online.getName());
        }
        return out;
    }
}
