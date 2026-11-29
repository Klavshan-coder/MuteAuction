package mutestudio.mutestudio.command;

import mutestudio.mutestudio.MuteAuction;
import mutestudio.mutestudio.config.MessageConfig;
import mutestudio.mutestudio.util.ItemNames;
import mutestudio.mutestudio.util.TextFormatter;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class AuctionCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = List.of("sell", "dsell", "sellgui", "search", "ssearch", "rent", "vault", "rp", "help", "reload");

    private final MuteAuction pl;

    public AuctionCommand(MuteAuction pl) {
        this.pl = pl;
    }

    private String internal(String typed) {
        String t = typed.toLowerCase(Locale.ROOT);
        for (String sub : SUBS) if (visible(sub).equals(t)) return sub;
        return null;
    }

    private String visible(String sub) {
        return pl.settings().renamer.getOrDefault(sub, sub);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && "reload".equals(internal(args[0]))) {
            if (!sender.hasPermission("muteauction.admin")) {
                pl.messages().send(sender, "no_permission");
                return true;
            }
            pl.reload();
            pl.messages().send(sender, "reloaded");
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("admin")) {
            if (!sender.hasPermission("muteauction.admin")) {
                pl.messages().send(sender, "no_permission");
                return true;
            }
            if (args.length >= 2 && args[1].equalsIgnoreCase("rp")) {
                pl.resourcePack().start();
                if (pl.resourcePack().active()) {
                    pl.resourcePack().sendAll();
                    pl.messages().send(sender, "rp_reloaded", MessageConfig.ph("url", pl.resourcePack().url(), "hash", String.valueOf(pl.resourcePack().hash())));
                } else {
                    pl.messages().send(sender, "rp_disabled");
                }
                return true;
            }
            if (args.length >= 3 && args[1].equalsIgnoreCase("open")) {
                Player target = null;
                for (Player o : Bukkit.getOnlinePlayers()) {
                    if (o.getName().equalsIgnoreCase(args[2])) {
                        target = o;
                        break;
                    }
                }
                if (target == null) return true;
                if (!pl.auction().ready(target)) return true;
                Map<String, Object> a = new LinkedHashMap<>();
                a.put("category", args.length >= 4 ? args[3] : "any");
                String menu = args.length >= 5 ? args[4] : pl.settings().ahMenu;
                pl.menus().open(target, menu, a, pl.menus().current(target));
            }
            return true;
        }
        if (!(sender instanceof Player p)) {
            pl.messages().send(sender, "only_players");
            return true;
        }
        if (args.length == 0) {
            if (!pl.auction().ready(p)) return true;
            pl.menus().open(p, pl.settings().ahMenu, new LinkedHashMap<>(), null);
            return true;
        }
        String sub = internal(args[0]);
        if (sub != null && pl.settings().disabledCommands.contains(sub)) sub = "help";
        if (sub == null) {
            String name = args[0];
            if (!pl.auction().ready(p)) return true;
            UUID id = pl.lots().findSeller(name);
            String realName = name;
            Player online = null;
            for (Player o : Bukkit.getOnlinePlayers()) {
                if (o.getName().equalsIgnoreCase(name)) {
                    online = o;
                    break;
                }
            }
            if (online != null) {
                id = online.getUniqueId();
                realName = online.getName();
            } else if (id != null) {
                String n = pl.lots().sellerName(id);
                if (n != null) realName = n;
            }
            if (id == null) {
                pl.messages().send(p, "ah_help");
                return true;
            }
            pl.menus().openSeller(p, id, realName, null);
            return true;
        }
        String rest = args.length > 1 ? args[1] : null;
        switch (sub) {
            case "sell" -> pl.auction().sell(p, rest, false);
            case "dsell" -> pl.auction().sell(p, rest, true);
            case "sellgui" -> pl.auction().openSellGui(p, rest);
            case "rent" -> {
                if (pl.auction().ready(p)) pl.menus().open(p, pl.settings().rentMenu, new LinkedHashMap<>(), null);
            }
            case "rp" -> {
                if (pl.resourcePack().active()) {
                    pl.resourcePack().send(p);
                    pl.messages().send(p, "rp_sent");
                } else pl.messages().send(p, "rp_disabled");
            }
            case "vault" -> {
                if (pl.auction().ready(p)) pl.menus().open(p, pl.settings().vaultMenu, new LinkedHashMap<>(), null);
            }
            case "search" -> search(p, Arrays.copyOfRange(args, 1, args.length), false);
            case "ssearch" -> search(p, Arrays.copyOfRange(args, 1, args.length), true);
            default -> pl.messages().send(p, "ah_help");
        }
        return true;
    }

    private void search(Player p, String[] words, boolean unit) {
        boolean perm = p.hasPermission(pl.settings().searchMaxPricePerm);
        if (unit && !perm) {
            pl.messages().send(p, "no_permission");
            return;
        }
        double limit = -1;
        List<String> q = new ArrayList<>(Arrays.asList(words));
        if (q.size() >= 2) {
            double v = TextFormatter.parsePrice(q.get(q.size() - 1));
            if (!Double.isNaN(v) && q.get(q.size() - 1).matches("[0-9.,]+[kKкКmMbB]*")) {
                q.remove(q.size() - 1);
                if (perm) limit = v;
            }
        }
        if (unit && limit <= 0) {
            pl.messages().send(p, "ah_help");
            return;
        }
        String query = TextFormatter.cleanInput(String.join(" ", q));
        String title = null;
        if (query.isEmpty()) {
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (hand == null || hand.getType().isAir()) {
                pl.messages().send(p, "search_require_hand");
                return;
            }
            query = hand.getType().name().toLowerCase(Locale.ROOT);
            title = ItemNames.get(query) + pl.lang().get("ah.search.similar");
        }
        pl.auction().openSearch(p, query, title, unit ? -1 : limit, unit ? limit : -1, null);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            String a = args[0].toLowerCase(Locale.ROOT);
            for (String s : SUBS) {
                if (s.equals("reload") && !sender.hasPermission("muteauction.admin")) continue;
                if (pl.settings().disabledCommands.contains(s)) continue;
                String v = visible(s);
                if (v.startsWith(a)) out.add(v);
            }
            for (Player o : Bukkit.getOnlinePlayers()) if (o.getName().toLowerCase(Locale.ROOT).startsWith(a)) out.add(o.getName());
        }
        return out;
    }
}
