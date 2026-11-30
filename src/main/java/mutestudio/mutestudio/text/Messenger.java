package mutestudio.mutestudio.text;

import mutestudio.mutestudio.config.Message;
import mutestudio.mutestudio.config.MessageConfig;
import mutestudio.mutestudio.menu.MenuFeedback;
import mutestudio.mutestudio.util.Sounds;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.function.Supplier;

public final class Messenger {

    private final Supplier<MessageConfig> messages;
    private final TextRenderer text;
    private MenuFeedback feedback;

    public Messenger(Supplier<MessageConfig> messages, TextRenderer text) {
        this.messages = messages;
        this.text = text;
    }

    public void feedback(MenuFeedback feedback) {
        this.feedback = feedback;
    }

    public void send(CommandSender to, String key) {
        send(to, key, Map.of());
    }

    public void send(CommandSender to, String key, Map<String, ?> placeholders) {
        Message message = messages.get().get(key);
        if (message == null) return;
        Player player = to instanceof Player online ? online : null;
        for (String line : message.lines()) to.sendMessage(Components.parse(text.apply(line, player, placeholders)));
        for (String command : message.commands()) dispatch(text.apply(command, player, placeholders));
        if (player == null) return;
        for (String sound : message.sounds()) Sounds.play(player, text.apply(sound, player, placeholders));
        if (feedback != null) {
            for (String visual : message.visuals()) feedback.visual(player.getUniqueId(), text.apply(visual, player, placeholders));
        }
    }

    public void raw(CommandSender to, String message, Map<String, ?> context) {
        Player player = to instanceof Player online ? online : null;
        String rendered = text.apply(message, player, context);
        if (rendered.endsWith("\n")) rendered = rendered.substring(0, rendered.length() - 1);
        for (String line : rendered.split("\n", -1)) to.sendMessage(Components.parse(line));
    }

    public static void dispatch(String command) {
        if (command == null || command.isBlank()) return;
        String line = command.trim();
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), line.startsWith("/") ? line.substring(1) : line);
    }
}
