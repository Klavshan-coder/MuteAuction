package mutestudio.mutestudio.model;

public enum LotStatus {

    ACTIVE(0),
    STORED(1);

    private final int code;

    LotStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static LotStatus fromCode(int code) {
        return code == STORED.code ? STORED : ACTIVE;
    }
}
