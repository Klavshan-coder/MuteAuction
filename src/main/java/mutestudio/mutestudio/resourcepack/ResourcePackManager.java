package mutestudio.mutestudio.resourcepack;

import com.sun.net.httpserver.HttpServer;
import mutestudio.mutestudio.MuteAuction;
import mutestudio.mutestudio.config.PluginConfig;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ResourcePackManager {

    private final MuteAuction pl;
    private final UUID packId = UUID.nameUUIDFromBytes("MuteAuction-RP".getBytes(StandardCharsets.UTF_8));
    private HttpServer server;
    private ExecutorService executor;
    private volatile byte[] data;
    private byte[] hash;
    private String hashHex;
    private String url;
    private final FontMetrics metrics = new FontMetrics();

    public ResourcePackManager(MuteAuction pl) {
        this.pl = pl;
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

    public String hash() {
        return hashHex;
    }

    public void start() {
        stop();
        PluginConfig s = pl.settings();
        File file = new File(pl.getDataFolder(), s.rpFile);
        metrics.load(file, pl.getLogger());
        if (metrics.loaded()) pl.getLogger().info("Шрифты ресурспака загружены, заголовки меню выравниваются автоматически.");
        if (!s.rpEnabled) return;
        try {
            if (file.exists()) {
                data = Files.readAllBytes(file.toPath());
                hash = MessageDigest.getInstance("SHA-1").digest(data);
                hashHex = HexFormat.of().formatHex(hash);
            }
            if (!s.rpUrl.isBlank()) {
                url = s.rpUrl;
                pl.getLogger().info("Ресурспак: внешняя ссылка " + url);
                return;
            }
            if (data == null) {
                pl.getLogger().warning("Ресурспак не найден: " + file.getPath());
                return;
            }
            if (s.rpHost.isBlank()) {
                pl.getLogger().warning("Укажите resourcepack.host в config.yml (IP или домен сервера), иначе ресурспак не будет отправляться.");
                return;
            }
            String path = "/muteauction-" + hashHex.substring(0, 12) + ".zip";
            server = HttpServer.create(new InetSocketAddress(s.rpBind, s.rpPort), 0);
            server.createContext("/", ex -> {
                try {
                    byte[] d = data;
                    if (d == null || !ex.getRequestURI().getPath().equals(path)) {
                        ex.sendResponseHeaders(404, -1);
                        return;
                    }
                    ex.getResponseHeaders().add("Content-Type", "application/zip");
                    ex.sendResponseHeaders(200, d.length);
                    try (OutputStream out = ex.getResponseBody()) {
                        out.write(d);
                    }
                } finally {
                    ex.close();
                }
            });
            executor = Executors.newFixedThreadPool(2, r -> {
                Thread t = new Thread(r, "MuteAuction-RP");
                t.setDaemon(true);
                return t;
            });
            server.setExecutor(executor);
            server.start();
            url = "http://" + s.rpHost + ":" + s.rpPort + path;
            pl.getLogger().info("Ресурспак раздаётся по адресу " + url + " (SHA-1 " + hashHex + ")");
        } catch (Exception e) {
            pl.getLogger().warning("Не удалось запустить раздачу ресурспака: " + e.getMessage());
            stop();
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

    public void send(Player p) {
        if (url == null || p == null) return;
        PluginConfig s = pl.settings();
        String prompt = s.rpPrompt == null || s.rpPrompt.isBlank() ? null : s.rpPrompt.replace('&', '§');
        try {
            p.addResourcePack(packId, url, hash, prompt, s.rpRequired);
        } catch (Throwable t) {
            pl.getLogger().warning("Не удалось отправить ресурспак " + p.getName() + ": " + t.getMessage());
        }
    }

    public void sendLater(Player p) {
        if (url == null || !pl.settings().rpSendOnJoin) return;
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (p.isOnline()) send(p);
        }, Math.max(1, pl.settings().rpDelay));
    }

    public void sendAll() {
        for (Player p : Bukkit.getOnlinePlayers()) send(p);
    }
}
