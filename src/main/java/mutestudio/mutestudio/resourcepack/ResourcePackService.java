package mutestudio.mutestudio.resourcepack;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import mutestudio.mutestudio.config.PluginConfig;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import java.util.logging.Logger;

public final class ResourcePackService {

    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("MuteAuction-RP".getBytes(StandardCharsets.UTF_8));
    private static final int HTTP_THREADS = 2;
    private static final int HASH_PREFIX = 12;

    private record Pack(byte[] data, byte[] hash, String hex) {
    }

    private final Plugin plugin;
    private final Supplier<PluginConfig> config;
    private final Logger logger;
    private volatile FontMetrics metrics = FontMetrics.EMPTY;
    private volatile Pack pack;
    private volatile String url;
    private HttpServer server;
    private ExecutorService executor;

    public ResourcePackService(Plugin plugin, Supplier<PluginConfig> config) {
        this.plugin = plugin;
        this.config = config;
        this.logger = plugin.getLogger();
    }

    public FontMetrics metrics() {
        return metrics;
    }

    public boolean active() {
        return url != null;
    }

    public String url() {
        return url;
    }

    public void start() {
        stop();
        PluginConfig.ResourcePack settings = config.get().resourcePack();
        File file = new File(plugin.getDataFolder(), settings.file());
        metrics = FontMetrics.load(file, logger);
        if (!settings.enabled()) return;
        try {
            pack = file.isFile() ? read(file) : null;
            if (!settings.url().isBlank()) {
                url = settings.url();
                logger.info("Ресурспак: внешняя ссылка " + url);
                return;
            }
            if (pack == null) {
                logger.warning("Ресурспак не найден: " + file.getPath());
                return;
            }
            if (settings.host().isBlank()) {
                logger.warning("Укажите resource-pack.host в config.yml, иначе ресурспак не будет отправляться.");
                return;
            }
            String path = "/muteauction-" + pack.hex().substring(0, HASH_PREFIX) + ".zip";
            server = HttpServer.create(new InetSocketAddress(settings.bind(), settings.port()), 0);
            server.createContext("/", exchange -> serve(exchange, path));
            executor = Executors.newFixedThreadPool(HTTP_THREADS, runnable -> {
                Thread thread = new Thread(runnable, "MuteAuction-ResourcePack");
                thread.setDaemon(true);
                return thread;
            });
            server.setExecutor(executor);
            server.start();
            url = "http://" + settings.host() + ":" + settings.port() + path;
            logger.info("Ресурспак раздаётся по адресу " + url);
        } catch (IOException e) {
            logger.warning("Не удалось запустить раздачу ресурспака: " + e.getMessage());
            stop();
        }
    }

    private static Pack read(File file) throws IOException {
        byte[] data = Files.readAllBytes(file.toPath());
        try {
            byte[] hash = MessageDigest.getInstance("SHA-1").digest(data);
            return new Pack(data, hash, HexFormat.of().formatHex(hash));
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-1 недоступен", e);
        }
    }

    private void serve(HttpExchange exchange, String path) throws IOException {
        try (exchange) {
            Pack current = pack;
            if (current == null || !exchange.getRequestURI().getPath().equals(path)) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            exchange.getResponseHeaders().add("Content-Type", "application/zip");
            exchange.sendResponseHeaders(200, current.data().length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(current.data());
            }
        }
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        url = null;
    }

    public void send(Player player) {
        String current = url;
        if (current == null) return;
        PluginConfig.ResourcePack settings = config.get().resourcePack();
        String prompt = settings.prompt().isBlank() ? null : settings.prompt().replace('&', '§');
        Pack data = pack;
        player.addResourcePack(PACK_ID, current, data == null ? null : data.hash(), prompt, settings.required());
    }

    public void sendLater(Player player) {
        PluginConfig.ResourcePack settings = config.get().resourcePack();
        if (url == null || !settings.sendOnJoin()) return;
        UUID id = player.getUniqueId();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Player online = plugin.getServer().getPlayer(id);
            if (online != null) send(online);
        }, settings.delayTicks());
    }

    public void sendAll() {
        plugin.getServer().getOnlinePlayers().forEach(this::send);
    }
}
