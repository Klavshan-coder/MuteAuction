package mutestudio.mutestudio.text;

import mutestudio.mutestudio.config.LangConfig;
import mutestudio.mutestudio.hook.EconomyProvider;
import mutestudio.mutestudio.hook.ExternalPlaceholders;
import mutestudio.mutestudio.util.Format;
import mutestudio.mutestudio.util.MathParser;
import org.bukkit.OfflinePlayer;

import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextRenderer {

    private static final Pattern ARGUMENT = Pattern.compile("\\{([A-Za-z0-9_]+)}");
    private static final Pattern LANG = Pattern.compile("<lang:muteauction\\.([^>]+)>");
    private static final Pattern MATH = Pattern.compile("\\{math:([^{}]*)}");
    private static final Pattern BALANCE = Pattern.compile("%vault_eco_balance(_commas|_fixed)?%");
    private static final String INTERNAL_PREFIX = "%muteauction_";
    private static final String PLAYER_NAME = "%player_name%";
    private static final int MAX_NESTING = 8;
    private static final int MAX_INTERNAL = 64;

    private final Supplier<LangConfig> lang;
    private final BiFunction<OfflinePlayer, String, String> internal;
    private final EconomyProvider economy;
    private volatile ExternalPlaceholders external = ExternalPlaceholders.NONE;

    public TextRenderer(Supplier<LangConfig> lang, BiFunction<OfflinePlayer, String, String> internal, EconomyProvider economy) {
        this.lang = lang;
        this.internal = internal;
        this.economy = economy;
    }

    public void external(ExternalPlaceholders placeholders) {
        this.external = placeholders == null ? ExternalPlaceholders.NONE : placeholders;
    }

    public String apply(String text, OfflinePlayer player, Map<String, ?> context) {
        if (text == null) return "";
        String out = text;
        if (context != null && !context.isEmpty()) out = arguments(out, context, MAX_NESTING);
        out = lang(out);
        if (context != null && out.indexOf('{') >= 0) out = arguments(out, context, 1);
        out = internal(out, player);
        if (player != null && out.indexOf('%') >= 0) out = external.apply(player, out);
        return math(out);
    }

    public String arguments(String text, Map<String, ?> context, int depth) {
        String out = text;
        for (int i = 0; i < depth && out.indexOf('{') >= 0; i++) {
            String next = replaceArguments(out, context);
            if (next.equals(out)) break;
            out = next;
        }
        return out;
    }

    private static String replaceArguments(String text, Map<String, ?> context) {
        Matcher matcher = ARGUMENT.matcher(text);
        StringBuilder sb = new StringBuilder(text.length());
        while (matcher.find()) {
            Object value = context.get(matcher.group(1));
            matcher.appendReplacement(sb, Matcher.quoteReplacement(value == null ? matcher.group() : Format.stringify(value)));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private String lang(String text) {
        if (!text.contains("<lang:muteauction.")) return text;
        LangConfig current = lang.get();
        Matcher matcher = LANG.matcher(text);
        StringBuilder sb = new StringBuilder(text.length());
        while (matcher.find()) matcher.appendReplacement(sb, Matcher.quoteReplacement(current.get(matcher.group(1))));
        matcher.appendTail(sb);
        return sb.toString();
    }

    private String internal(String text, OfflinePlayer player) {
        if (text.indexOf('%') < 0) return text;
        String out = text;
        int from = 0;
        for (int guard = 0; guard < MAX_INTERNAL; guard++) {
            int start = out.indexOf(INTERNAL_PREFIX, from);
            if (start < 0) break;
            int keyStart = start + INTERNAL_PREFIX.length();
            int end = out.indexOf('%', keyStart);
            if (end < 0) break;
            String key = out.substring(keyStart, end);
            String value = key.isEmpty() || key.indexOf(' ') >= 0 ? null : internal.apply(player, key);
            if (value != null) {
                out = out.substring(0, start) + value + out.substring(end + 1);
                from = 0;
            } else {
                from = start + 1;
            }
        }
        if (player != null && out.contains(PLAYER_NAME) && player.getName() != null) out = out.replace(PLAYER_NAME, player.getName());
        if (player != null && out.contains("%vault_eco_balance")) out = balance(out, player);
        return out;
    }

    private String balance(String text, OfflinePlayer player) {
        double balance = economy.balance(player);
        Matcher matcher = BALANCE.matcher(text);
        StringBuilder sb = new StringBuilder(text.length());
        while (matcher.find()) {
            String suffix = matcher.group(1);
            String value = "_commas".equals(suffix) ? Format.price(balance)
                    : "_fixed".equals(suffix) ? String.valueOf((long) balance) : String.valueOf(balance);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static String math(String text) {
        if (!text.contains("{math:")) return text;
        Matcher matcher = MATH.matcher(text);
        StringBuilder sb = new StringBuilder(text.length());
        while (matcher.find()) {
            double value = MathParser.eval(matcher.group(1));
            if (Double.isNaN(value) || Double.isInfinite(value)) value = 0;
            matcher.appendReplacement(sb, Matcher.quoteReplacement(Format.number(value)));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }
}
