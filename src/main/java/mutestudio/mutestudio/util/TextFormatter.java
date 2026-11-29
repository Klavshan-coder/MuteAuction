package mutestudio.mutestudio.util;

import mutestudio.mutestudio.MuteAuction;
import mutestudio.mutestudio.config.LangConfig;
import mutestudio.mutestudio.hook.PlaceholderApiHook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextFormatter {

    private static final Pattern ARG = Pattern.compile("\\{([A-Za-z0-9_]+)}");
    private static final Pattern LANG = Pattern.compile("<lang:muteauction\\.([^>]+)>");
    private static final Pattern UPPER_ARG = Pattern.compile("\\$\\{([A-Z0-9_]+)}");
    private static final Map<String, String> SOUNDS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Pattern MATH = Pattern.compile("\\{math:([^{}]*)}");
    private static final Pattern VAULT = Pattern.compile("%vault_eco_balance(_commas|_fixed)?%");
    private static final Pattern HEX = Pattern.compile("[&§]#([0-9a-fA-F]{6})");
    private static final Pattern BUKKIT_HEX = Pattern.compile("[&§]x([&§][0-9a-fA-F]){6}");
    private static final String CODES = "0123456789abcdefklmnor";
    private static final String[] TAGS = {"<black>", "<dark_blue>", "<dark_green>", "<dark_aqua>", "<dark_red>", "<dark_purple>", "<gold>", "<gray>", "<dark_gray>", "<blue>", "<green>", "<aqua>", "<red>", "<light_purple>", "<yellow>", "<white>", "<obf>", "<b>", "<st>", "<u>", "<i>", "<reset>"};

    private final MuteAuction plugin;

    public TextFormatter(MuteAuction plugin) {
        this.plugin = plugin;
    }

    public String apply(String s, OfflinePlayer p, Map<String, ?> ctx) {
        if (s == null) return "";
        String out = s;
        if (ctx != null && !ctx.isEmpty()) {
            for (int i = 0; i < 8; i++) {
                String next = args(out, ctx);
                if (next.equals(out)) break;
                out = next;
            }
        }
        out = lang(out);
        if (ctx != null && out.indexOf('{') >= 0) out = args(out, ctx);
        out = internal(out, p);
        if (p != null && PlaceholderApiHook.enabled && out.indexOf('%') >= 0) {
            try {
                out = PlaceholderApiHook.apply(p, out);
            } catch (Throwable ignored) {
            }
        }
        out = math(out);
        return out;
    }

    public String args(String s, Map<String, ?> ctx) {
        if (s.indexOf('{') < 0) return s;
        if (s.contains("${")) {
            Matcher u = UPPER_ARG.matcher(s);
            StringBuilder ub = new StringBuilder();
            while (u.find()) {
                Object v = ctx.get(u.group(1));
                u.appendReplacement(ub, Matcher.quoteReplacement(v == null ? u.group() : stringify(v)));
            }
            u.appendTail(ub);
            s = ub.toString();
        }
        Matcher m = ARG.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            Object v = ctx.get(m.group(1));
            String rep = v == null ? m.group() : stringify(v);
            m.appendReplacement(sb, Matcher.quoteReplacement(rep));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    public static String stringify(Object v) {
        if (v instanceof List<?>) return String.join("\n", YamlUtil.strings(v));
        if (v instanceof Double d && d == Math.rint(d) && !Double.isInfinite(d)) return String.valueOf(d.longValue());
        return String.valueOf(v);
    }

    private String lang(String s) {
        if (!s.contains("<lang:muteauction.")) return s;
        Matcher m = LANG.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) m.appendReplacement(sb, Matcher.quoteReplacement(plugin.lang().get(m.group(1))));
        m.appendTail(sb);
        return sb.toString();
    }

    private String internal(String s, OfflinePlayer p) {
        if (s.indexOf('%') < 0) return s;
        String out = s;
        int from = 0;
        for (int guard = 0; guard < 64; guard++) {
            int idx = out.indexOf("%muteauction_", from);
            if (idx < 0) break;
            int end = out.indexOf('%', idx + 15);
            if (end < 0) break;
            String key = out.substring(idx + 15, end);
            String v = key.isEmpty() || key.indexOf(' ') >= 0 ? null : plugin.placeholder(p, key);
            if (v != null) {
                out = out.substring(0, idx) + v + out.substring(end + 1);
                from = 0;
            } else {
                from = idx + 1;
            }
        }
        if (p != null && out.contains("%player_name%")) {
            String name = p.getName();
            if (name != null) out = out.replace("%player_name%", name);
        }
        if (p != null && out.contains("%vault_eco_balance")) {
            Matcher m = VAULT.matcher(out);
            StringBuilder sb = new StringBuilder();
            while (m.find()) {
                double bal = plugin.economy().balance(p);
                String v = "_commas".equals(m.group(1)) ? price(bal) : "_fixed".equals(m.group(1)) ? String.valueOf((long) bal) : String.valueOf(bal);
                m.appendReplacement(sb, Matcher.quoteReplacement(v));
            }
            m.appendTail(sb);
            out = sb.toString();
        }
        return out;
    }

    private String math(String s) {
        if (!s.contains("{math:")) return s;
        Matcher m = MATH.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            double v = MathParser.eval(m.group(1));
            if (Double.isNaN(v) || Double.isInfinite(v)) v = 0;
            m.appendReplacement(sb, Matcher.quoteReplacement(number(v)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    public static String number(double v) {
        if (v == Math.rint(v)) return String.valueOf((long) v);
        return String.valueOf(v);
    }

    public static String legacyToMini(String s) {
        if (s.indexOf('&') < 0 && s.indexOf('§') < 0) return s;
        String out = BUKKIT_HEX.matcher(s).replaceAll(r -> {
            String g = r.group().replaceAll("[&§x]", "");
            return "<#" + g + ">";
        });
        out = HEX.matcher(out).replaceAll("<#$1>");
        StringBuilder sb = new StringBuilder(out.length() + 16);
        for (int i = 0; i < out.length(); i++) {
            char c = out.charAt(i);
            if ((c == '&' || c == '§') && i + 1 < out.length()) {
                int idx = CODES.indexOf(Character.toLowerCase(out.charAt(i + 1)));
                if (idx >= 0) {
                    sb.append(TAGS[idx]);
                    i++;
                    continue;
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    public static Component comp(String s) {
        String mini = legacyToMini(s == null ? "" : s);
        try {
            return MiniMessage.miniMessage().deserialize(mini);
        } catch (Throwable t) {
            return Component.text(mini);
        }
    }

    public static Component line(String s) {
        return comp("<!i>" + (s == null ? "" : s));
    }

    public static List<Component> lines(String s) {
        if (s == null) return Collections.emptyList();
        List<Component> out = new ArrayList<>();
        for (String l : s.split("\n", -1)) out.add(line(l));
        return out;
    }

    public static String plain(Component c) {
        try {
            return PlainTextComponentSerializer.plainText().serialize(c);
        } catch (Throwable t) {
            return "";
        }
    }

    public static String safe(String s) {
        if (s == null) return "";
        return s.replace('%', '\uFF05').replace('{', '\uFF5B').replace('}', '\uFF5D');
    }

    public static String cleanInput(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (Character.isLetterOrDigit(c) || c == ' ' || c == '_' || c == '-' || c == '.' || c == ':') sb.append(c);
        }
        String out = sb.toString().trim().replaceAll("\\s+", " ");
        return out.length() > 48 ? out.substring(0, 48) : out;
    }

    public static String itemName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName()) {
            try {
                return safe(MiniMessage.miniMessage().serialize(meta.displayName()));
            } catch (Throwable ignored) {
            }
        }
        Material m = item.getType();
        String key = m.name().toLowerCase(Locale.ROOT);
        if (ItemNames.has(key)) return safe(ItemNames.get(key));
        return "<lang:" + (m.isBlock() ? "block" : "item") + ".minecraft." + key + ">";
    }

    public static String itemPlainName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName()) return safe(plain(meta.displayName()).replace("<", "\\<"));
        return ItemNames.get(item.getType().name());
    }

    public static String price(double v) {
        DecimalFormat f = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US));
        return f.format(v);
    }

    public static double parsePrice(String s) {
        if (s == null) return Double.NaN;
        String t = s.trim().toLowerCase(Locale.ROOT).replace(",", "").replace("_", "").replace("$", "");
        if (t.isEmpty()) return Double.NaN;
        double mul = 1;
        while (!t.isEmpty()) {
            char c = t.charAt(t.length() - 1);
            if (c == 'k' || c == 'к') mul *= 1000;
            else if (c == 'm' || c == 'м') mul *= 1_000_000;
            else if (c == 'b') mul *= 1_000_000_000;
            else break;
            t = t.substring(0, t.length() - 1);
        }
        try {
            if (!t.matches("[0-9]+(\\.[0-9]+)?")) return Double.NaN;
            double v = Double.parseDouble(t) * mul;
            if (Double.isNaN(v) || Double.isInfinite(v) || v <= 0 || v > 1.0E15) return Double.NaN;
            v = Math.floor(v * 100) / 100;
            return v > 0 ? v : Double.NaN;
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    public static long parseDuration(String s) {
        if (s == null || s.isBlank()) return 0;
        String t = s.trim().toLowerCase(Locale.ROOT);
        long total = 0;
        StringBuilder num = new StringBuilder();
        boolean any = false;
        for (char c : t.toCharArray()) {
            if (Character.isDigit(c) || c == '.') {
                num.append(c);
                continue;
            }
            if (num.length() == 0) continue;
            double v = Double.parseDouble(num.toString());
            num.setLength(0);
            long unit = switch (c) {
                case 's' -> 1000L;
                case 'm' -> 60_000L;
                case 'h' -> 3_600_000L;
                case 'd' -> 86_400_000L;
                case 'w' -> 604_800_000L;
                default -> 1000L;
            };
            total += (long) (v * unit);
            any = true;
        }
        if (num.length() > 0) {
            total += (long) (Double.parseDouble(num.toString()) * 1000L);
            any = true;
        }
        return any ? total : 0;
    }

    public String duration(long ms) {
        if (ms < 0) ms = 0;
        long sec = ms / 1000;
        long y = sec / 31_536_000;
        sec %= 31_536_000;
        long mo = sec / 2_592_000;
        sec %= 2_592_000;
        long d = sec / 86_400;
        sec %= 86_400;
        long h = sec / 3600;
        sec %= 3600;
        long m = sec / 60;
        long s = sec % 60;
        LangConfig l = plugin.lang();
        if (y > 0) return mo > 0 ? fill(l.get("time.format.years.months"), y, mo) : fill(l.get("time.format.years"), y);
        if (mo > 0) return d > 0 ? fill(l.get("time.format.months.days"), mo, d) : fill(l.get("time.format.months"), mo);
        if (d > 0) return h > 0 ? fill(l.get("time.format.days.hours"), d, h) : fill(l.get("time.format.days"), d);
        if (h > 0) {
            if (m > 0 && s > 0) return fill(l.get("time.format.hours.minutes.seconds"), h, m, s);
            if (m > 0) return fill(l.get("time.format.hours.minutes"), h, m);
            return fill(l.get("time.format.hours"), h);
        }
        if (m > 0) return s > 0 ? fill(l.get("time.format.minutes.seconds"), m, s) : fill(l.get("time.format.minutes"), m);
        return fill(l.get("time.format.seconds"), s);
    }

    private static String fill(String pattern, long... values) {
        String out = pattern;
        for (long v : values) {
            int i = out.indexOf("{}");
            if (i < 0) break;
            out = out.substring(0, i) + v + out.substring(i + 2);
        }
        return out;
    }

    private static String soundKey(String raw) {
        if (!raw.matches("[A-Z0-9_]+")) return raw.toLowerCase(Locale.ROOT);
        return SOUNDS.computeIfAbsent(raw, k -> {
            try {
                Object s = Class.forName("org.bukkit.Sound").getField(k).get(null);
                if (s instanceof org.bukkit.Keyed key) return key.getKey().getNamespace() + ":" + key.getKey().getKey();
            } catch (Throwable ignored) {
            }
            return k.toLowerCase(Locale.ROOT).replace('_', '.');
        });
    }

    public static void sound(Player p, String spec) {
        if (p == null || spec == null || spec.isBlank()) return;
        String[] parts = spec.trim().split("\\s+");
        float v = 1f, pitch = 1f;
        try {
            if (parts.length > 1) v = Float.parseFloat(parts[1]);
            if (parts.length > 2) pitch = Float.parseFloat(parts[2]);
        } catch (NumberFormatException ignored) {
        }
        try {
            p.playSound(p.getLocation(), soundKey(parts[0]), v, pitch);
        } catch (Throwable ignored) {
        }
    }
}
