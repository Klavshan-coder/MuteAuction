package mutestudio.mutestudio.config;

import mutestudio.mutestudio.util.YamlUtil;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

public final class MessageConfig {

    private final Map<String, Message> messages;

    private MessageConfig(Map<String, Message> messages) {
        this.messages = messages;
    }

    public static MessageConfig load(File file) {
        Map<String, Message> messages = new HashMap<>();
        YamlUtil.load(file).forEach((key, value) -> {
            if (value != null) messages.put(key, Message.parse(value));
        });
        return new MessageConfig(Map.copyOf(messages));
    }

    public Message get(String key) {
        return messages.get(key);
    }
}
