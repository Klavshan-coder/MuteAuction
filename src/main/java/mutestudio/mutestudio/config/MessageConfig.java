package mutestudio.mutestudio.config;

import mutestudio.mutestudio.MuteAuction;
import mutestudio.mutestudio.util.TextFormatter;
import mutestudio.mutestudio.util.YamlUtil;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class MessageConfig {

    private final MuteAuction plugin;
    private Map<String, Object> raw = new HashMap<>();

    public MessageConfig(MuteAuction plugin) {
        this.plugin = plugin;
    }

    public void load(File file) {
        raw = YamlUtil.load(file);
    }

    public void send(CommandSender to, String key) {
        send(to, key, Map.of());
    }

    public void send(CommandSender to, String key, Map<String, ?> ph) {
        Object v = raw.get(key);
        if (v == null) return;
        Player p = to instanceof Player pl ? pl : null;
        if (v instanceof List<?> list) {
            for (Object o : list) part(to, p, o, ph);
        } else {
            part(to, p, v, ph);
        }
    }

    private void part(CommandSender to, Player p, Object o, Map<String, ?> ph) {
        if (o instanceof Map<?, ?> m) {
            for (Map.Entry<?, ?> e : m.entrySet()) {
                String k = String.valueOf(e.getKey());
                String val = plugin.text().apply(String.valueOf(e.getValue()), p, ph);
                switch (k) {
                    case "sound" -> TextFormatter.sound(p, val);
                    case "visual" -> {
                        if (p != null) plugin.menus().visual(p, val);
                    }
                    case "console" -> plugin.console(val);
                    default -> {
                    }
                }
            }
            return;
        }
        String text = plugin.text().apply(String.valueOf(o), p, ph);
        if (text.endsWith("\n")) text = text.substring(0, text.length() - 1);
        for (String line : text.split("\n", -1)) to.sendMessage(TextFormatter.comp(line));
    }

    public void raw(CommandSender to, String text, Map<String, ?> ctx) {
        Player p = to instanceof Player pl ? pl : null;
        String t = plugin.text().apply(text, p, ctx);
        if (t.endsWith("\n")) t = t.substring(0, t.length() - 1);
        for (String line : t.split("\n", -1)) to.sendMessage(TextFormatter.comp(line));
    }

    public static Map<String, Object> ph(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(String.valueOf(kv[i]), kv[i + 1]);
        return m;
    }
}
