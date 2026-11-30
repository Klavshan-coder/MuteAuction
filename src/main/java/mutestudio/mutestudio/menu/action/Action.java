package mutestudio.mutestudio.menu.action;

import java.util.List;
import java.util.Map;

public sealed interface Action {

    Action NONE = new Sequence(List.of());

    record Sequence(List<Action> actions) implements Action {
    }

    record Command(String name, String value) implements Action {
    }

    record Text(String message) implements Action {
    }

    record Conditional(List<String> conditions, Action then, Action otherwise) implements Action {
    }

    record Delay(long ticks, Action action) implements Action {
    }

    record Open(String menu, Map<String, Object> args) implements Action {
    }
}
