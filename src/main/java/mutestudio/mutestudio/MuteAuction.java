package mutestudio.mutestudio;

import mutestudio.mutestudio.auction.AuctionManager;
import mutestudio.mutestudio.auction.TagManager;
import mutestudio.mutestudio.command.AuctionCommand;
import mutestudio.mutestudio.config.LangConfig;
import mutestudio.mutestudio.config.MessageConfig;
import mutestudio.mutestudio.config.PluginConfig;
import mutestudio.mutestudio.data.DatabaseManager;
import mutestudio.mutestudio.data.LotStorage;
import mutestudio.mutestudio.hook.VaultHook;
import mutestudio.mutestudio.hook.LuckPermsHook;
import mutestudio.mutestudio.hook.PlaceholderApiHook;
import mutestudio.mutestudio.listener.MenuListener;
import mutestudio.mutestudio.listener.PlayerListener;
import mutestudio.mutestudio.menu.MenuManager;
import mutestudio.mutestudio.resourcepack.ResourcePackManager;
import mutestudio.mutestudio.util.ItemNames;
import mutestudio.mutestudio.util.TextFormatter;
import mutestudio.mutestudio.util.YamlUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class MuteAuction extends JavaPlugin {


    private static final String[] RESOURCES = {
            "config.yml", "messages.yml", "lang.yml", "categories.yml", "tags.yml", "database.yml",
            "menu/home.yml", "menu/lots_items.yml", "menu/vault.yml", "menu/confirm.yml", "menu/suspicious_price.yml",
            "menu/select_category.yml", "menu/sell_gui.yml", "menu/container_view.yml", "menu/bundle_view.yml",
            "menu/rent/rent.yml", "menu/rent/select-currency.yml", "menu/rent/confirm_eco.yml", "resourcepack.zip"
    };

    private final PluginConfig settings = new PluginConfig();
    private final LangConfig lang = new LangConfig();
    private final TagManager tags = new TagManager();
    private final VaultHook economy = new VaultHook();
    private final LuckPermsHook luckPerms = new LuckPermsHook();
    private final Map<String, String> categories = new LinkedHashMap<>();
    private final Map<String, String> categoryAliases = new LinkedHashMap<>();
    private final Map<String, String> categoryGlyphs = new LinkedHashMap<>();
    private TextFormatter text;
    private MessageConfig messages;
    private DatabaseManager database;
    private LotStorage lots;
    private MenuManager menus;
    private AuctionManager auction;
    private ResourcePackManager resourcePack;

    @Override
    public void onEnable() {
        banner();
        text = new TextFormatter(this);
        ItemNames.load(getResource("item-names.txt"));
        messages = new MessageConfig(this);
        lots = new LotStorage(this);
        menus = new MenuManager(this);
        auction = new AuctionManager(this);
        resourcePack = new ResourcePackManager(this);
        migrateOldFolder();
        saveDefaults();
        loadFiles();
        database = new DatabaseManager(getLogger());
        try {
            database.open(getDataFolder(), YamlUtil.load(new File(getDataFolder(), "database.yml")));
            lots.load(database.loadAll());
        } catch (Exception e) {
            getLogger().severe("Не удалось подключиться к базе данных: " + e.getMessage());
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        if (!economy.setup()) getLogger().warning("Vault или плагин экономики не найден — аукцион будет недоступен, пока экономика не появится.");
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            try {
                PlaceholderApiHook.register(this);
            } catch (Throwable t) {
                getLogger().warning("PlaceholderAPI не подключён: " + t.getMessage());
            }
        }
        MenuListener listener = new MenuListener(this);
        Bukkit.getPluginManager().registerEvents(listener, this);
        Bukkit.getPluginManager().registerEvents(new PlayerListener(this, listener), this);
        AuctionCommand cmd = new AuctionCommand(this);
        for (String name : new String[]{"ah", "muteauction"}) {
            PluginCommand c = getCommand(name);
            if (c != null) {
                c.setExecutor(cmd);
                c.setTabCompleter(cmd);
            }
        }
        for (Player p : Bukkit.getOnlinePlayers()) auction.joined(p);
        resourcePack.start();
        Bukkit.getScheduler().runTaskTimer(this, lots::tick, 100L, 100L);
        getLogger().info("Загружено лотов: " + lots.all().size());
    }

    @Override
    public void onDisable() {
        if (menus != null) menus.closeAll();
        if (resourcePack != null) resourcePack.stop();
        if (database != null) database.close();
    }

    private void banner() {
        String[] art = {
                " __  __      _         _          _   _          ",
                "|  \\/  |_  _| |_ ___  /_\\ _  _ __| |_(_)___ _ _  ",
                "| |\\/| | || |  _/ -_)/ _ \\ || / _|  _| / _ \\ ' \\ ",
                "|_|  |_|\\_,_|\\__\\___/_/ \\_\\_,_\\__|\\__|_\\___/_||_|"
        };
        CommandSender console = Bukkit.getConsoleSender();
        console.sendMessage(TextFormatter.comp(""));
        for (String line : art) console.sendMessage(TextFormatter.comp("<#FF3B3B>" + line.replace("\\", "\\\\")));
        console.sendMessage(TextFormatter.comp(""));
        console.sendMessage(TextFormatter.comp("<white>Версия: <#FF3B3B>" + version() + " <gray>| <white>Автор: <#FF3B3B>klavshan"));
        console.sendMessage(TextFormatter.comp("<white>Сделано: <#FF3B3B>MuteStudio"));
        console.sendMessage(TextFormatter.comp("<white>Канал: <#FF3B3B>https://t.me/mutestudio"));
        console.sendMessage(TextFormatter.comp(""));
    }

    private void migrateOldFolder() {
        File folder = getDataFolder();
        File old = new File(folder.getParentFile(), "MuteAuctionFT");
        if (!old.isDirectory() || new File(folder, "lots.db").exists()) return;
        if (!folder.exists()) folder.mkdirs();
        int moved = 0;
        for (String name : new String[]{"lots.db", "lots.db-wal", "lots.db-shm", "database.yml", "resourcepack.zip"}) {
            File src = new File(old, name);
            if (!src.isFile()) continue;
            try {
                java.nio.file.Files.copy(src.toPath(), new File(folder, name).toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                moved++;
            } catch (Exception e) {
                getLogger().warning("Не удалось перенести " + name + " из старой папки: " + e.getMessage());
            }
        }
        if (moved > 0) getLogger().info("Перенесено файлов из plugins/MuteAuctionFT: " + moved + ". Старую папку можно удалить.");
    }

    private void saveDefaults() {
        File folder = getDataFolder();
        if (!folder.exists()) folder.mkdirs();
        boolean fresh = !new File(folder, "config.yml").exists();
        for (String r : RESOURCES) {
            File f = new File(folder, r);
            if (f.exists()) continue;
            if (!fresh && r.startsWith("menu/") && new File(folder, "menu").exists()) continue;
            try {
                saveResource(r, false);
            } catch (Exception e) {
                getLogger().warning("Не удалось сохранить " + r + ": " + e.getMessage());
            }
        }
    }

    private void loadFiles() {
        File folder = getDataFolder();
        settings.load(new File(folder, "config.yml"));
        lang.load(new File(folder, "lang.yml"));
        messages.load(new File(folder, "messages.yml"));
        tags.load(new File(folder, "tags.yml"), getLogger());
        categories.clear();
        categoryAliases.clear();
        categoryGlyphs.clear();
        Map<String, Object> cat = YamlUtil.load(new File(folder, "categories.yml"));
        for (Map.Entry<String, Object> c : YamlUtil.map(cat, "categories").entrySet()) {
            categories.put(c.getKey(), c.getValue() == null ? "" : String.valueOf(c.getValue()));
        }
        for (Map.Entry<String, Object> c : YamlUtil.map(cat, "aliases").entrySet()) categoryAliases.put(c.getKey().toLowerCase(java.util.Locale.ROOT), String.valueOf(c.getValue()));
        for (Map.Entry<String, Object> c : YamlUtil.map(cat, "glyphs").entrySet()) categoryGlyphs.put(c.getKey(), c.getValue() == null ? "" : String.valueOf(c.getValue()));
        if (!categories.containsKey("any")) categories.put("any", "");
        int n = menus.load(new File(folder, "menu"));
        getLogger().info("Загружено меню: " + n);
    }

    public void reload() {
        menus.closeAll();
        try {
            loadFiles();
        } catch (Exception e) {
            getLogger().severe("Ошибка перезагрузки: " + e.getMessage());
        }
        lots.retag();
        economy.setup();
        luckPerms.reset();
        resourcePack.start();
    }

    public String placeholder(OfflinePlayer p, String params) {
        if (params == null) return null;
        if (params.startsWith("lp_ttl_")) {
            UUID id = p == null ? null : p.getUniqueId();
            return String.valueOf(luckPerms.ttl(id, params.substring(7)));
        }
        if (params.startsWith("ms_format_")) {
            try {
                return text.duration(Long.parseLong(params.substring(10).trim()));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        Player online = p instanceof Player pl ? pl : (p != null && p.isOnline() ? p.getPlayer() : null);
        switch (params) {
            case "lots_total":
                return String.valueOf(lots.active().size());
            case "active_lots":
                return p == null ? "0" : String.valueOf(lots.activeCount(p.getUniqueId()));
            case "vault_items":
                return p == null ? "0" : String.valueOf(lots.personal(p.getUniqueId(), false).size());
            case "max_slots":
                return online == null ? "0" : String.valueOf(auction.maxSlots(online));
            case "free_slots":
                return online == null ? "0" : String.valueOf(auction.freeSlots(online));
            default:
                return null;
        }
    }

    public String version() {
        try {
            return getDescription().getVersion();
        } catch (Throwable t) {
            return "?";
        }
    }

    public void console(String cmd) {
        if (cmd == null || cmd.isBlank()) return;
        String c = cmd.trim();
        if (c.startsWith("/")) c = c.substring(1);
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c);
    }

    public PluginConfig settings() {
        return settings;
    }

    public LangConfig lang() {
        return lang;
    }

    public TextFormatter text() {
        return text;
    }

    public MessageConfig messages() {
        return messages;
    }

    public TagManager tags() {
        return tags;
    }

    public VaultHook economy() {
        return economy;
    }

    public DatabaseManager database() {
        return database;
    }

    public LotStorage lots() {
        return lots;
    }

    public MenuManager menus() {
        return menus;
    }

    public ResourcePackManager resourcePack() {
        return resourcePack;
    }

    public AuctionManager auction() {
        return auction;
    }

    public Map<String, String> categories() {
        return categories;
    }

    public String category(String id) {
        if (id == null) return "any";
        String low = id.toLowerCase(java.util.Locale.ROOT);
        if (categories.containsKey(low)) return low;
        String a = categoryAliases.get(low);
        return a != null ? a : low;
    }

    public String categoryGlyph(String key) {
        String g = categoryGlyphs.get(key);
        if (g != null) return g;
        g = categoryGlyphs.get("default");
        return g == null ? "" : g;
    }
}
