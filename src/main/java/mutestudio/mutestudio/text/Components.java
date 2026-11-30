package mutestudio.mutestudio.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.ParsingException;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public final class Components {

    private static final Pattern HEX = Pattern.compile("[&§]#([0-9a-fA-F]{6})");
    private static final Pattern BUKKIT_HEX = Pattern.compile("[&§]x([&§][0-9a-fA-F]){6}");
    private static final String CODES = "0123456789abcdefklmnor";
    private static final String[] TAGS = {"<black>", "<dark_blue>", "<dark_green>", "<dark_aqua>", "<dark_red>",
            "<dark_purple>", "<gold>", "<gray>", "<dark_gray>", "<blue>", "<green>", "<aqua>", "<red>",
            "<light_purple>", "<yellow>", "<white>", "<obf>", "<b>", "<st>", "<u>", "<i>", "<reset>"};

    private Components() {
    }

    public static String legacyToMini(String text) {
        if (text.indexOf('&') < 0 && text.indexOf('§') < 0) return text;
        String out = BUKKIT_HEX.matcher(text).replaceAll(r -> "<#" + r.group().replaceAll("[&§x]", "") + ">");
        out = HEX.matcher(out).replaceAll("<#$1>");
        StringBuilder sb = new StringBuilder(out.length() + 16);
        for (int i = 0; i < out.length(); i++) {
            char c = out.charAt(i);
            if ((c == '&' || c == '§') && i + 1 < out.length()) {
                int index = CODES.indexOf(Character.toLowerCase(out.charAt(i + 1)));
                if (index >= 0) {
                    sb.append(TAGS[index]);
                    i++;
                    continue;
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    public static Component parse(String text) {
        String mini = legacyToMini(text == null ? "" : text);
        try {
            return MiniMessage.miniMessage().deserialize(mini);
        } catch (ParsingException e) {
            return Component.text(mini);
        }
    }

    public static Component line(String text) {
        return parse("<!i>" + (text == null ? "" : text));
    }

    public static List<Component> lines(String text) {
        List<Component> out = new ArrayList<>();
        for (String line : text.split("\n", -1)) out.add(line(line));
        return out;
    }

    public static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    public static String serialize(Component component) {
        return MiniMessage.miniMessage().serialize(component);
    }
}
