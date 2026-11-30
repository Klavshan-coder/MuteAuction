package mutestudio.mutestudio.menu.action;

@FunctionalInterface
public interface ActionHandler {

    void handle(ActionContext context, String value);
}
