package mutestudio.mutestudio.config;

import mutestudio.mutestudio.menu.template.MenuRegistry;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.logging.Level;

public final class ConfigService {

    public static final String CONFIG = "config.yml";
    public static final String DATABASE = "database.yml";
    private static final String MESSAGES = "messages.yml";
    private static final String LANG = "lang.yml";
    private static final String CATEGORIES = "categories.yml";
    private static final String TAGS = "tags.yml";
    private static final String MENU_FOLDER = "menu";
    private static final String VERSION_KEY = "config-version";
    private static final List<String> FILES = List.of(CONFIG, DATABASE, MESSAGES, LANG, CATEGORIES, TAGS);
    private static final List<String> MENUS = List.of(
            "home.yml", "lots_items.yml", "vault.yml", "confirm.yml", "suspicious_price.yml", "select_category.yml",
            "sell_gui.yml", "container_view.yml", "bundle_view.yml",
            "rent/rent.yml", "rent/select-currency.yml", "rent/confirm_eco.yml");

    private final JavaPlugin plugin;
    private volatile ConfigSnapshot snapshot;

    public ConfigService(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void saveDefaults() {
        File folder = plugin.getDataFolder();
        for (String file : FILES) {
            if (!new File(folder, file).exists()) plugin.saveResource(file, false);
        }
        if (!new File(folder, MENU_FOLDER).exists()) {
            for (String menu : MENUS) plugin.saveResource(MENU_FOLDER + "/" + menu, false);
        }
    }

    public ConfigSnapshot current() {
        return snapshot;
    }

    public PluginConfig config() {
        return snapshot.config();
    }

    public void load() {
        snapshot = read();
    }

    public boolean reload() {
        try {
            snapshot = read();
            return true;
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Перезагрузка отменена, оставлены прежние настройки: " + e.getMessage(), e);
            return false;
        }
    }

    public YamlConfiguration database() {
        return readYaml(new File(plugin.getDataFolder(), DATABASE));
    }

    private ConfigSnapshot read() {
        File folder = plugin.getDataFolder();
        YamlConfiguration main = migrate(new File(folder, CONFIG));
        return new ConfigSnapshot(
                PluginConfig.load(main),
                MessageConfig.load(new File(folder, MESSAGES)),
                LangConfig.load(new File(folder, LANG)),
                CategoryConfig.load(new File(folder, CATEGORIES)),
                TagRules.load(new File(folder, TAGS)),
                MenuRegistry.load(new File(folder, MENU_FOLDER), plugin.getLogger()));
    }

    private YamlConfiguration migrate(File file) {
        YamlConfiguration config = readYaml(file);
        YamlConfiguration defaults = defaults();
        int version = config.getInt(VERSION_KEY, 0);
        if (version >= PluginConfig.VERSION) return config;
        for (String key : defaults.getKeys(true)) {
            if (!defaults.isConfigurationSection(key) && !config.contains(key)) config.set(key, defaults.get(key));
        }
        config.set(VERSION_KEY, PluginConfig.VERSION);
        try {
            config.save(file);
            plugin.getLogger().info("config.yml обновлён до версии " + PluginConfig.VERSION);
        } catch (IOException e) {
            plugin.getLogger().warning("Не удалось сохранить обновлённый config.yml: " + e.getMessage());
        }
        return config;
    }

    private YamlConfiguration defaults() {
        YamlConfiguration defaults = new YamlConfiguration();
        try (InputStream in = plugin.getResource(CONFIG)) {
            if (in != null) defaults.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException | InvalidConfigurationException e) {
            throw new ConfigException("Встроенный config.yml повреждён: " + e.getMessage());
        }
        return defaults;
    }

    private static YamlConfiguration readYaml(File file) {
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            throw new ConfigException(file.getName() + ": " + e.getMessage());
        }
        return config;
    }
}
