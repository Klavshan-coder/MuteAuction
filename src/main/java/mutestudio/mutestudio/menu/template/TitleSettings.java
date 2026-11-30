package mutestudio.mutestudio.menu.template;

public record TitleSettings(String caption, String searchCaption, String searchLine, String playerLotsLine,
                            int center, int searchMaxWidth, String pageFont) {

    public static final String PAGE_OFFSET = "{page_offset}";
    public static final String SEARCH_INPUT = "{search_input}";
    public static final String INPUT = "{input}";

    public boolean aligned() {
        return center >= 0;
    }
}
