package mutestudio.mutestudio.data;

import mutestudio.mutestudio.util.YamlUtil;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class DatabaseManager {

    private final Logger log;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "MuteAuction-DB");
        t.setDaemon(true);
        return t;
    });
    private Connection connection;
    private boolean mysql;
    private String url;
    private String user;
    private String password;
    private String table;

    public DatabaseManager(Logger log) {
        this.log = log;
    }

    public void open(File folder, Map<String, Object> cfg) throws SQLException {
        String type = YamlUtil.str(cfg, "type", "sqlite").toLowerCase(Locale.ROOT);
        mysql = type.equals("mysql") || type.equals("mariadb");
        if (mysql) {
            Map<String, Object> m = YamlUtil.map(cfg, "mysql");
            String host = YamlUtil.str(m, "host", "127.0.0.1");
            int port = YamlUtil.integer(m, "port", 3306);
            String db = YamlUtil.str(m, "database", "muteauction");
            String params = YamlUtil.str(m, "params", "useSSL=false&autoReconnect=true&characterEncoding=utf8");
            url = "jdbc:" + (type.equals("mariadb") ? "mariadb" : "mysql") + "://" + host + ":" + port + "/" + db + "?" + params;
            user = YamlUtil.str(m, "username", "root");
            password = YamlUtil.str(m, "password", "");
            table = YamlUtil.str(m, "table-prefix", "muteauction_") + "lots";
            for (String d : new String[]{"com.mysql.cj.jdbc.Driver", "com.mysql.jdbc.Driver", "org.mariadb.jdbc.Driver"}) {
                try {
                    Class.forName(d);
                    break;
                } catch (ClassNotFoundException ignored) {
                }
            }
        } else {
            Map<String, Object> s = YamlUtil.map(cfg, "sqlite");
            File file = new File(folder, YamlUtil.str(s, "file", "lots.db"));
            url = "jdbc:sqlite:" + file.getAbsolutePath();
            table = "lots";
            try {
                Class.forName("org.sqlite.JDBC");
            } catch (ClassNotFoundException ignored) {
            }
        }
        try (Statement st = conn().createStatement()) {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + table + " (" +
                    "id BIGINT PRIMARY KEY, " +
                    "seller VARCHAR(36) NOT NULL, " +
                    "seller_name VARCHAR(64), " +
                    "owner VARCHAR(36) NOT NULL, " +
                    "item " + (mysql ? "LONGBLOB" : "BLOB") + " NOT NULL, " +
                    "price DOUBLE NOT NULL, " +
                    "created BIGINT NOT NULL, " +
                    "expires BIGINT NOT NULL, " +
                    "protected_until BIGINT NOT NULL, " +
                    "status INT NOT NULL, " +
                    "resellable INT NOT NULL)");
        }
    }

    private Connection conn() throws SQLException {
        if (connection == null || connection.isClosed() || !connection.isValid(3)) {
            connection = mysql ? DriverManager.getConnection(url, user, password) : DriverManager.getConnection(url);
            if (!mysql) {
                try (Statement st = connection.createStatement()) {
                    st.execute("PRAGMA journal_mode=WAL");
                    st.execute("PRAGMA synchronous=NORMAL");
                }
            }
        }
        return connection;
    }

    public List<AuctionLot> loadAll() throws SQLException {
        List<AuctionLot> out = new ArrayList<>();
        try (Statement st = conn().createStatement(); ResultSet rs = st.executeQuery("SELECT * FROM " + table)) {
            while (rs.next()) {
                try {
                    AuctionLot l = new AuctionLot();
                    l.id = rs.getLong("id");
                    l.seller = UUID.fromString(rs.getString("seller"));
                    l.sellerName = rs.getString("seller_name");
                    l.owner = UUID.fromString(rs.getString("owner"));
                    l.item = ItemStack.deserializeBytes(rs.getBytes("item"));
                    l.price = rs.getDouble("price");
                    l.created = rs.getLong("created");
                    l.expires = rs.getLong("expires");
                    l.protectedUntil = rs.getLong("protected_until");
                    l.status = rs.getInt("status");
                    l.resellable = rs.getInt("resellable") == 1;
                    if (l.item != null) out.add(l);
                } catch (Exception e) {
                    log.warning("Пропущен повреждённый лот #" + rs.getLong("id") + ": " + e.getMessage());
                }
            }
        }
        return out;
    }

    public void save(AuctionLot l) {
        submitSave(l);
    }

    public boolean saveNow(AuctionLot l) {
        return await(submitSave(l), l.id);
    }

    public void delete(long id) {
        submitDelete(id);
    }

    public boolean deleteNow(long id) {
        return await(submitDelete(id), id);
    }

    private boolean await(Future<Boolean> f, long id) {
        try {
            return f.get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warning("База данных не ответила вовремя (лот #" + id + "): " + e.getMessage());
            return false;
        }
    }

    private Future<Boolean> submitSave(AuctionLot l) {
        byte[] bytes = l.item.serializeAsBytes();
        long id = l.id;
        String seller = l.seller.toString();
        String sellerName = l.sellerName;
        String owner = l.owner.toString();
        double price = l.price;
        long created = l.created, expires = l.expires, prot = l.protectedUntil;
        int status = l.status, resell = l.resellable ? 1 : 0;
        return executor.submit(() -> {
            try (PreparedStatement ps = conn().prepareStatement("REPLACE INTO " + table +
                    " (id, seller, seller_name, owner, item, price, created, expires, protected_until, status, resellable) VALUES (?,?,?,?,?,?,?,?,?,?,?)")) {
                ps.setLong(1, id);
                ps.setString(2, seller);
                ps.setString(3, sellerName);
                ps.setString(4, owner);
                ps.setBytes(5, bytes);
                ps.setDouble(6, price);
                ps.setLong(7, created);
                ps.setLong(8, expires);
                ps.setLong(9, prot);
                ps.setInt(10, status);
                ps.setInt(11, resell);
                ps.executeUpdate();
                return true;
            } catch (SQLException e) {
                log.log(Level.WARNING, "Не удалось сохранить лот #" + id, e);
                return false;
            }
        });
    }

    private Future<Boolean> submitDelete(long id) {
        return executor.submit(() -> {
            try (PreparedStatement ps = conn().prepareStatement("DELETE FROM " + table + " WHERE id = ?")) {
                ps.setLong(1, id);
                ps.executeUpdate();
                return true;
            } catch (SQLException e) {
                log.log(Level.WARNING, "Не удалось удалить лот #" + id, e);
                return false;
            }
        });
    }

    public void close() {
        executor.shutdown();
        try {
            executor.awaitTermination(15, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        try {
            if (connection != null) connection.close();
        } catch (SQLException ignored) {
        }
    }
}
