package mutestudio.mutestudio.menu.session;

import mutestudio.mutestudio.menu.action.ActionExecutor;
import mutestudio.mutestudio.menu.render.ItemRenderer;
import mutestudio.mutestudio.menu.render.LotVariables;
import mutestudio.mutestudio.text.TextRenderer;
import mutestudio.mutestudio.text.Messenger;
import mutestudio.mutestudio.service.LotService;

public record MenuToolkit(TextRenderer text, ItemRenderer items, LotVariables lotVariables, ActionExecutor actions,
                          Messenger messenger, LotService lots) {
}
