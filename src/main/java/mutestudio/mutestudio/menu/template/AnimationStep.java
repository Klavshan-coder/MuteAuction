package mutestudio.mutestudio.menu.template;

import java.util.List;

public sealed interface AnimationStep {

    record Place(String item, List<Integer> slots) implements AnimationStep {
    }

    record Clear(List<Integer> slots) implements AnimationStep {
    }

    record Sound(String sound) implements AnimationStep {
    }
}
