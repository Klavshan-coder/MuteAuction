package mutestudio.mutestudio.repository;

import mutestudio.mutestudio.database.Database;
import mutestudio.mutestudio.database.DatabaseException;
import mutestudio.mutestudio.model.AuctionLot;
import mutestudio.mutestudio.model.LotStatus;
import org.bukkit.inventory.ItemStack;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class SqlLotRepository implements LotRepository {

    private static final int SCHEMA_VERSION = 1;

    private final Database database;
    private final Logger logger;
    private final String lots;
    private final String meta;

    public SqlLotRepository(Database database, Logger logger) {
        this.database = database;
        this.logger = logger;
        String prefix = database.settings().tablePrefix();
        this.lots = prefix + "lots";
        this.meta = prefix + "lots_schema";
    }

    @Override
    public void initialize() {
        database.executeNow(connection -> database.transaction(connection, c -> {
            try (Statement st = c.createStatement()) {
                st.executeUpdate("CREATE TABLE IF NOT EXISTS " + meta + " (version INT NOT NULL)");
            }
            int version = currentVersion(c);
            if (version < 1) createLotsTable(c);
            setVersion(c, SCHEMA_VERSION);
            return null;
        }));
    }

    private int currentVersion(Connection c) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT MAX(version) FROM " + meta)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private void setVersion(Connection c, int version) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.executeUpdate("DELETE FROM " + meta);
        }
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO " + meta + " (version) VALUES (?)")) {
            ps.setInt(1, version);
            ps.executeUpdate();
        }
    }

    private void createLotsTable(Connection c) throws SQLException {
        String blob = database.settings().sqlite() ? "BLOB" : "LONGBLOB";
        try (Statement st = c.createStatement()) {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + lots + " ("
                    + "id BIGINT PRIMARY KEY, seller VARCHAR(36) NOT NULL, seller_name VARCHAR(64), "
                    + "owner VARCHAR(36) NOT NULL, item " + blob + " NOT NULL, price DOUBLE NOT NULL, "
                    + "created BIGINT NOT NULL, expires BIGINT NOT NULL, protected_until BIGINT NOT NULL, "
                    + "status INT NOT NULL, resellable INT NOT NULL)");
            st.executeUpdate("CREATE INDEX " + (database.settings().sqlite() ? "IF NOT EXISTS " : "")
                    + lots + "_owner ON " + lots + " (owner)");
        }
    }

    @Override
    public List<AuctionLot> loadAll() {
        return database.executeNow(c -> {
            List<AuctionLot> out = new ArrayList<>();
            try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT * FROM " + lots)) {
                while (rs.next()) {
                    long id = rs.getLong("id");
                    try {
                        ItemStack item = ItemStack.deserializeBytes(rs.getBytes("item"));
                        out.add(new AuctionLot(id, UUID.fromString(rs.getString("seller")), rs.getString("seller_name"),
                                UUID.fromString(rs.getString("owner")), item, rs.getDouble("price"),
                                rs.getLong("created"), rs.getLong("expires"), rs.getLong("protected_until"),
                                LotStatus.fromCode(rs.getInt("status")), rs.getInt("resellable") == 1));
                    } catch (RuntimeException e) {
                        logger.log(Level.WARNING, "Лот #" + id + " повреждён и пропущен", e);
                    }
                }
            }
            return out;
        });
    }

    @Override
    public boolean saveNow(AuctionLot lot) {
        Row row = Row.of(lot);
        try {
            database.executeNow(c -> {
                write(c, row);
                return null;
            });
            return true;
        } catch (DatabaseException e) {
            logger.log(Level.WARNING, "Не удалось сохранить лот #" + lot.id(), e);
            return false;
        }
    }

    @Override
    public boolean deleteNow(long id) {
        try {
            database.executeNow(c -> {
                remove(c, id);
                return null;
            });
            return true;
        } catch (DatabaseException e) {
            logger.log(Level.WARNING, "Не удалось удалить лот #" + id, e);
            return false;
        }
    }

    @Override
    public CompletableFuture<Void> save(AuctionLot lot) {
        Row row = Row.of(lot);
        return database.execute(c -> {
            write(c, row);
            return null;
        });
    }

    @Override
    public CompletableFuture<Void> saveAll(Collection<AuctionLot> batch) {
        List<Row> rows = batch.stream().map(Row::of).toList();
        return database.execute(c -> database.transaction(c, tx -> {
            for (Row row : rows) write(tx, row);
            return null;
        }));
    }

    @Override
    public CompletableFuture<Void> delete(long id) {
        return database.execute(c -> {
            remove(c, id);
            return null;
        });
    }

    private void write(Connection c, Row row) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("REPLACE INTO " + lots
                + " (id, seller, seller_name, owner, item, price, created, expires, protected_until, status, resellable)"
                + " VALUES (?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setLong(1, row.id);
            ps.setString(2, row.seller);
            ps.setString(3, row.sellerName);
            ps.setString(4, row.owner);
            ps.setBytes(5, row.item);
            ps.setDouble(6, row.price);
            ps.setLong(7, row.created);
            ps.setLong(8, row.expires);
            ps.setLong(9, row.protectedUntil);
            ps.setInt(10, row.status);
            ps.setInt(11, row.resellable);
            ps.executeUpdate();
        }
    }

    private void remove(Connection c, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM " + lots + " WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    private record Row(long id, String seller, String sellerName, String owner, byte[] item, double price,
                       long created, long expires, long protectedUntil, int status, int resellable) {

        static Row of(AuctionLot lot) {
            return new Row(lot.id(), lot.seller().toString(), lot.sellerName(), lot.owner().toString(),
                    lot.serializeItem(), lot.price(), lot.created(), lot.expires(), lot.protectedUntil(),
                    lot.status().code(), lot.resellable() ? 1 : 0);
        }
    }
}
