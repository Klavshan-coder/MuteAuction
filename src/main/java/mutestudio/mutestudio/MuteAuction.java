package mutestudio.mutestudio;

import mutestudio.mutestudio.command.AuctionCommand;
import mutestudio.mutestudio.config.ConfigException;
import mutestudio.mutestudio.config.ConfigService;
import mutestudio.mutestudio.config.ConfigSnapshot;
import mutestudio.mutestudio.database.Database;
import mutestudio.mutestudio.database.DatabaseException;
import mutestudio.mutestudio.database.DatabaseSettings;
import mutestudio.mutestudio.hook.AuctionPlaceholders;
import mutestudio.mutestudio.hook.EconomyProvider;
import mutestudio.mutestudio.hook.LuckPermsHook;
import mutestudio.mutestudio.hook.PlaceholderHook;
import mutestudio.mutestudio.hook.VaultHook;
import mutestudio.mutestudio.listener.MenuListener;
import mutestudio.mutestudio.listener.PlayerListener;
import mutestudio.mutestudio.menu.MenuService;
import mutestudio.mutestudio.menu.action.ActionExecutor;
import mutestudio.mutestudio.menu.action.MenuActions;
import mutestudio.mutestudio.menu.render.ItemRenderer;
import mutestudio.mutestudio.menu.render.LotVariables;
import mutestudio.mutestudio.menu.render.TitleLayout;
import mutestudio.mutestudio.menu.session.MenuToolkit;
import mutestudio.mutestudio.repository.SqlLotRepository;
import mutestudio.mutestudio.resourcepack.ResourcePackService;
import mutestudio.mutestudio.service.AccessService;
import mutestudio.mutestudio.service.DeliveryService;
import mutestudio.mutestudio.service.ItemTagService;
import mutestudio.mutestudio.service.ListingService;
import mutestudio.mutestudio.service.LotService;
import mutestudio.mutestudio.service.PricePolicy;
import mutestudio.mutestudio.service.PurchaseService;
import mutestudio.mutestudio.service.SlotService;
import mutestudio.mutestudio.task.CleanupTask;
import mutestudio.mutestudio.text.Components;
import mutestudio.mutestudio.text.DurationFormatter;
import mutestudio.mutestudio.text.ItemNames;
import mutestudio.mutestudio.text.Messenger;
import mutestudio.mutestudio.text.TextRenderer;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

public final class MuteAuction extends JavaPlugin {

    private static final long MENU_TICK_PERIOD = 1L;
    private static final long CLEANUP_PERIOD = 100L;
    private static final String ITEM_NAMES = "item-names.txt";

    private final List<BukkitTask> tasks = new ArrayList<>();
    private ConfigService configs;
    private Database database;
    private EconomyProvider economy = EconomyProvider.NONE;
    private ItemTagService tags;
    private LotService lots;
    private AccessService access;
    private ListingService listings;
    private MenuService menus;
    private ResourcePackService resourcePack;
    private PlaceholderHook placeholderHook;
    private LuckPermsHook luckPerms;

    @Override
    public void onEnable() {
        printBanner();
        configs = new ConfigService(this);
        try {
            configs.saveDefaults();
            configs.load();
            start();
        } catch (ConfigException | DatabaseException | IOException e) {
            getLogger().log(Level.SEVERE, "MuteAuction не запущен: " + e.getMessage(), e);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    private void start() throws IOException {
        PluginManager plugins = getServer().getPluginManager();
        BukkitScheduler scheduler = getServer().getScheduler();
        ConfigSnapshot snapshot = configs.current();

        ItemNames names;
        try (InputStream in = getResource(ITEM_NAMES)) {
            names = ItemNames.load(in);
        }
        if (plugins.getPlugin("Vault") != null) economy = new VaultHook(getServer().getServicesManager());
        if (!economy.ready()) getLogger().warning("Vault или плагин экономики не найден, аукцион недоступен до его появления.");

        database = new Database(DatabaseSettings.from(configs.database(), getDataFolder()), getLogger());
        SqlLotRepository repository = new SqlLotRepository(database, getLogger());
        repository.initialize();

        tags = new ItemTagService(() -> configs.current().tags());
        lots = new LotService(repository, tags, configs::config, () -> configs.current().categories());
        int loaded = lots.load();

        SlotService slots = new SlotService(configs::config, lots);
        DurationFormatter durations = new DurationFormatter(() -> configs.current().lang());
        AuctionPlaceholders placeholders = new AuctionPlaceholders(lots, slots, durations);
        TextRenderer text = new TextRenderer(() -> configs.current().lang(), placeholders::resolve, economy);
        Messenger messenger = new Messenger(() -> configs.current().messages(), text);

        access = new AccessService(configs::config, economy, messenger);
        DeliveryService delivery = new DeliveryService(lots, messenger, getLogger());
        PricePolicy prices = new PricePolicy(configs::config, tags, lots, names);
        listings = new ListingService(configs::config, lots, tags, prices, slots, delivery, access, messenger);
        resourcePack = new ResourcePackService(this, configs::config);

        ActionExecutor actions = new ActionExecutor(this, scheduler, text, messenger);
        LotVariables lotVariables = new LotVariables(names, durations, () -> configs.current().lang());
        MenuToolkit toolkit = new MenuToolkit(text, new ItemRenderer(text), lotVariables, actions, messenger, lots);
        TitleLayout titles = new TitleLayout(text, resourcePack::metrics);
        menus = new MenuService(configs, toolkit, titles, slots, listings, delivery, getLogger());
        messenger.feedback(menus);
        PurchaseService purchases = new PurchaseService(lots, economy, delivery, prices, access, messenger, menus, getLogger());
        new MenuActions(menus, lots, listings, purchases, delivery, prices, messenger, text).register(actions);

        if (plugins.isPluginEnabled("PlaceholderAPI")) {
            placeholderHook = new PlaceholderHook(getPluginMeta().getVersion(), placeholders);
            placeholderHook.register();
            text.external(placeholderHook);
        }
        if (plugins.isPluginEnabled("LuckPerms")) {
            luckPerms = new LuckPermsHook(snapshot.config().cache().maxPlayers());
            placeholders.expiry(luckPerms);
        }

        plugins.registerEvents(new MenuListener(menus, getLogger()), this);
        plugins.registerEvents(new PlayerListener(menus, access, listings, resourcePack), this);
        AuctionCommand command = new AuctionCommand(getServer(), menus, lots, listings, access, tags, resourcePack,
                messenger, names, () -> configs.current().lang(), this::reload);
        registerCommand("ah", command);
        registerCommand("muteauction", command);

        resourcePack.start();
        tasks.add(scheduler.runTaskTimer(this, menus::tick, MENU_TICK_PERIOD, MENU_TICK_PERIOD));
        tasks.add(scheduler.runTaskTimer(this, new CleanupTask(lots, menus, access, listings, tags), CLEANUP_PERIOD, CLEANUP_PERIOD));
        getLogger().info("Загружено лотов: " + loaded + ", меню: " + snapshot.menus().size());
    }

    @Override
    public void onDisable() {
        tasks.forEach(BukkitTask::cancel);
        tasks.clear();
        if (menus != null) menus.closeAll();
        if (placeholderHook != null) placeholderHook.unregister();
        if (resourcePack != null) resourcePack.stop();
        if (lots != null) lots.clearCaches();
        if (access != null) access.clear();
        if (listings != null) listings.clear();
        if (tags != null) tags.clearCache();
        if (luckPerms != null) luckPerms.clear();
        if (database != null) database.close();
    }

    private boolean reload() {
        menus.closeAll();
        if (!configs.reload()) return false;
        lots.reload();
        access.reload();
        listings.reload();
        tags.clearCache();
        if (economy instanceof VaultHook vault) vault.reset();
        if (luckPerms != null) luckPerms.clear();
        resourcePack.start();
        getLogger().info("Перезагружено меню: " + configs.current().menus().size());
        return true;
    }

    private void registerCommand(String name, AuctionCommand executor) {
        PluginCommand command = getCommand(name);
        if (command == null) return;
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    private void printBanner() {
        String[] art = {
                " __  __      _         _          _   _          ",
                "|  \\/  |_  _| |_ ___  /_\\ _  _ __| |_(_)___ _ _  ",
                "| |\\/| | || |  _/ -_)/ _ \\ || / _|  _| / _ \\ ' \\ ",
                "|_|  |_|\\_,_|\\__\\___/_/ \\_\\_,_\\__|\\__|_\\___/_||_|"
        };
        CommandSender console = getServer().getConsoleSender();
        console.sendMessage(Components.parse(""));
        for (String line : art) console.sendMessage(Components.parse("<#FF3B3B>" + line.replace("\\", "\\\\")));
        console.sendMessage(Components.parse(""));
        console.sendMessage(Components.parse("<white>Версия: <#FF3B3B>" + getPluginMeta().getVersion() + " <gray>| <white>Автор: <#FF3B3B>klavshan"));
        console.sendMessage(Components.parse("<white>Сделано: <#FF3B3B>MuteStudio"));
        console.sendMessage(Components.parse("<white>Канал: <#FF3B3B>https://t.me/mutestudio"));
        console.sendMessage(Components.parse(""));
    }
}
