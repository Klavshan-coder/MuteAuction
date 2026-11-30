package mutestudio.mutestudio.menu.action;

import mutestudio.mutestudio.text.Messenger;
import mutestudio.mutestudio.text.TextRenderer;
import mutestudio.mutestudio.util.ConditionParser;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitScheduler;

import java.util.HashMap;
import java.util.Map;

public final class ActionExecutor {

    public interface Navigator {
        void open(ActionContext context, String menu, Map<String, Object> args);
    }

    private final Plugin plugin;
    private final BukkitScheduler scheduler;
    private final TextRenderer text;
    private final Messenger messenger;
    private final Map<String, ActionHandler> handlers = new HashMap<>();
    private Navigator navigator;

    public ActionExecutor(Plugin plugin, BukkitScheduler scheduler, TextRenderer text, Messenger messenger) {
        this.plugin = plugin;
        this.scheduler = scheduler;
        this.text = text;
        this.messenger = messenger;
    }

    public void register(ActionHandler handler, String... names) {
        for (String name : names) handlers.put(name, handler);
    }

    public void navigator(Navigator navigator) {
        this.navigator = navigator;
    }

    public void execute(Action action, ActionContext context) {
        switch (action) {
            case Action.Sequence sequence -> {
                for (Action child : sequence.actions()) execute(child, context);
            }
            case Action.Command command -> {
                ActionHandler handler = handlers.get(command.name());
                if (handler != null) handler.handle(context, command.value());
            }
            case Action.Text message -> messenger.raw(context.player(), message.message(), context.variables());
            case Action.Conditional conditional -> execute(test(conditional, context) ? conditional.then() : conditional.otherwise(), context);
            case Action.Delay delay -> scheduler.runTaskLater(plugin, () -> {
                if (context.session().active() && context.player().isOnline()) execute(delay.action(), context);
            }, delay.ticks());
            case Action.Open open -> {
                if (navigator == null) return;
                String menu = text.apply(open.menu(), context.player(), context.variables());
                Map<String, Object> args = new HashMap<>();
                open.args().forEach((key, value) -> args.put(key, argument(value, context)));
                navigator.open(context, menu, args);
            }
        }
    }

    private boolean test(Action.Conditional conditional, ActionContext context) {
        for (String condition : conditional.conditions()) {
            if (!ConditionParser.test(text.apply(condition, context.player(), context.variables()), context.player())) return false;
        }
        return true;
    }

    private Object argument(Object value, ActionContext context) {
        if (value instanceof String raw) return text.arguments(raw, context.variables(), 6);
        if (value instanceof java.util.List<?> list) return list.stream().map(element -> argument(element, context)).toList();
        return value;
    }
}
