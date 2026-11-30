package mutestudio.mutestudio.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public record Message(List<String> lines, List<String> sounds, List<String> visuals, List<String> commands) {

    public static Message parse(Object raw) {
        List<String> lines = new ArrayList<>();
        List<String> sounds = new ArrayList<>();
        List<String> visuals = new ArrayList<>();
        List<String> commands = new ArrayList<>();
        List<?> parts = raw instanceof List<?> list ? list : List.of(raw);
        for (Object part : parts) {
            if (part instanceof Map<?, ?> map) {
                map.forEach((key, value) -> {
                    switch (String.valueOf(key)) {
                        case "sound" -> sounds.add(String.valueOf(value));
                        case "visual" -> visuals.add(String.valueOf(value));
                        case "console" -> commands.add(String.valueOf(value));
                        default -> {
                        }
                    }
                });
            } else if (part != null) {
                String text = String.valueOf(part);
                if (text.endsWith("\n")) text = text.substring(0, text.length() - 1);
                lines.addAll(List.of(text.split("\n", -1)));
            }
        }
        return new Message(List.copyOf(lines), List.copyOf(sounds), List.copyOf(visuals), List.copyOf(commands));
    }
}
