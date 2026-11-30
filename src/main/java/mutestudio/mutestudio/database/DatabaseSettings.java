package mutestudio.mutestudio.database;

import org.bukkit.configuration.ConfigurationSection;

import java.io.File;
import java.util.Locale;

public record DatabaseSettings(DatabaseType type, String url, String username, String password, String tablePrefix) {

    private static final String DEFAULT_PARAMS = "useSSL=false&characterEncoding=utf8&connectTimeout=5000&socketTimeout=15000";

    public enum DatabaseType {
        SQLITE, MYSQL, MARIADB
    }

    public static DatabaseSettings from(ConfigurationSection config, File dataFolder) {
        String raw = config.getString("type", "sqlite").toUpperCase(Locale.ROOT);
        DatabaseType type = switch (raw) {
            case "MYSQL" -> DatabaseType.MYSQL;
            case "MARIADB" -> DatabaseType.MARIADB;
            default -> DatabaseType.SQLITE;
        };
        if (type == DatabaseType.SQLITE) {
            File file = new File(dataFolder, config.getString("sqlite.file", "lots.db"));
            return new DatabaseSettings(type, "jdbc:sqlite:" + file.getAbsolutePath(), null, null, "");
        }
        String url = "jdbc:" + type.name().toLowerCase(Locale.ROOT) + "://"
                + config.getString("mysql.host", "127.0.0.1") + ":" + config.getInt("mysql.port", 3306)
                + "/" + config.getString("mysql.database", "muteauction")
                + "?" + config.getString("mysql.params", DEFAULT_PARAMS);
        return new DatabaseSettings(type, url, config.getString("mysql.username", "root"),
                config.getString("mysql.password", ""), config.getString("mysql.table-prefix", "muteauction_"));
    }

    public boolean sqlite() {
        return type == DatabaseType.SQLITE;
    }

    public String driverClass() {
        return switch (type) {
            case SQLITE -> "org.sqlite.JDBC";
            case MYSQL -> "com.mysql.cj.jdbc.Driver";
            case MARIADB -> "org.mariadb.jdbc.Driver";
        };
    }
}
