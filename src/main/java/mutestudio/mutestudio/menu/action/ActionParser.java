package mutestudio.mutestudio.menu.action;

import mutestudio.mutestudio.util.Format;
import mutestudio.mutestudio.util.YamlUtil;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ActionParser {

    private static final String DELAY = "delay";
    private static final String OPEN = "open";

    private ActionParser() {
    }

    public static Action parse(Object raw) {
        if (raw == null) return Action.NONE;
        if (raw instanceof List<?> list) {
            List<Action> out = new ArrayList<>(list.size());
            for (Object element : list) {
                Action action = parse(element);
                if (action != Action.NONE) out.add(action);
            }
            return out.size() == 1 ? out.get(0) : new Action.Sequence(List.copyOf(out));
        }
        if (raw instanceof Map<?, ?> map) return parseMap(YamlUtil.cast(map));
        return parseString(String.valueOf(raw));
    }

    private static Action parseString(String raw) {
        String text = raw.trim();
        int close = text.indexOf(']');
        if (text.startsWith("[") && close > 0) {
            return command(text.substring(1, close).trim(), text.substring(close + 1).trim());
        }
        return new Action.Text(raw);
    }

    private static Action parseMap(Map<String, Object> map) {
        if (map.containsKey("if")) {
            Object otherwise = map.get("else");
            return new Action.Conditional(List.copyOf(YamlUtil.strings(map.get("if"))), parse(map.get("do")), parse(otherwise));
        }
        List<Action> out = new ArrayList<>(map.size());
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String name = entry.getKey().toLowerCase(Locale.ROOT);
            Object value = entry.getValue();
            if (name.equals(OPEN) && value instanceof Map<?, ?> args) out.add(open(YamlUtil.cast(args)));
            else out.add(command(name, value == null ? "" : Format.stringify(value)));
        }
        return out.size() == 1 ? out.get(0) : new Action.Sequence(List.copyOf(out));
    }

    private static Action command(String rawName, String value) {
        String name = rawName.toLowerCase(Locale.ROOT);
        if (name.equals(DELAY)) {
            String[] parts = value.trim().split("\\s+", 2);
            long ticks;
            try {
                ticks = Math.max(1, Long.parseLong(parts[0]));
            } catch (NumberFormatException e) {
                ticks = 1;
            }
            return parts.length > 1 ? new Action.Delay(ticks, parseString(parts[1])) : Action.NONE;
        }
        if (name.equals(OPEN)) return new Action.Open(value, Map.of());
        return new Action.Command(name, value);
    }

    private static Action open(Map<String, Object> raw) {
        Map<String, Object> args = new LinkedHashMap<>(raw);
        Object menu = args.remove("menu");
        return new Action.Open(menu == null ? "" : String.valueOf(menu), java.util.Collections.unmodifiableMap(args));
    }
}
