package mutestudio.mutestudio.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class Database {

    private static final int LOGIN_TIMEOUT_SECONDS = 5;
    private static final int VALIDATION_TIMEOUT_SECONDS = 3;
    private static final int SHUTDOWN_TIMEOUT_SECONDS = 15;

    @FunctionalInterface
    public interface Work<T> {
        T run(Connection connection) throws SQLException;
    }

    private final DatabaseSettings settings;
    private final Logger logger;
    private final ExecutorService executor;
    private Connection connection;

    public Database(DatabaseSettings settings, Logger logger) {
        this.settings = settings;
        this.logger = logger;
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "MuteAuction-Database");
            thread.setDaemon(true);
            return thread;
        });
        try {
            Class.forName(settings.driverClass());
        } catch (ClassNotFoundException e) {
            logger.warning("Драйвер " + settings.driverClass() + " не найден, используется драйвер сервера.");
        }
        DriverManager.setLoginTimeout(LOGIN_TIMEOUT_SECONDS);
    }

    public DatabaseSettings settings() {
        return settings;
    }

    public <T> T executeNow(Work<T> work) {
        try {
            return executor.submit(() -> run(work)).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DatabaseException("Операция с базой прервана", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            throw new DatabaseException("Ошибка базы данных: " + cause.getMessage(), cause);
        }
    }

    public <T> CompletableFuture<T> execute(Work<T> work) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return run(work);
            } catch (SQLException e) {
                throw new DatabaseException("Ошибка базы данных: " + e.getMessage(), e);
            }
        }, executor).whenComplete((result, error) -> {
            if (error != null) logger.log(Level.WARNING, "Ошибка асинхронной операции с базой", error);
        });
    }

    public <T> T transaction(Connection connection, Work<T> work) throws SQLException {
        boolean auto = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try {
            T result = work.run(connection);
            connection.commit();
            return result;
        } catch (SQLException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(auto);
        }
    }

    private <T> T run(Work<T> work) throws SQLException {
        return work.run(connection());
    }

    private Connection connection() throws SQLException {
        if (connection == null || connection.isClosed() || !connection.isValid(VALIDATION_TIMEOUT_SECONDS)) {
            closeConnection();
            connection = settings.sqlite()
                    ? DriverManager.getConnection(settings.url())
                    : DriverManager.getConnection(settings.url(), settings.username(), settings.password());
        }
        return connection;
    }

    private void closeConnection() {
        if (connection == null) return;
        try {
            connection.close();
        } catch (SQLException e) {
            logger.log(Level.FINE, "Соединение с базой уже закрыто", e);
        }
        connection = null;
    }

    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) executor.shutdownNow();
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        closeConnection();
    }
}
