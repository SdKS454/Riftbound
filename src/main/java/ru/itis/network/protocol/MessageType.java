package ru.itis.network.protocol;

public enum MessageType {

    JOIN_REQUEST(1),
    LOBBY_STATE(2),
    JOIN_REJECTED(3),
    SELECT_CHARACTER(4),
    CHARACTER_SELECTION_REJECTED(5),
    CANCEL_CHARACTER_SELECTION(6),
    MATCH_STARTED(7),
    MOVE_REQUEST(8),
    ATTACK_REQUEST(9),
    MATCH_STATE(10),
    CIRCULAR_STRIKE_REQUEST(11),
    BUY_UPGRADE_REQUEST(12),
    CRUSHING_BLOW_REQUEST(13),
    ICE_SEAL_REQUEST(14),
    SHADOW_STEP_REQUEST(15),
    TYRANT_STRIDE_REQUEST(16);

    private final int code;

    MessageType(int code) {
        this.code = code;
    }

    // values() - MessageType.values(), вызовется здесь внутри, чтобы можно было смотреть константы enum и по ним получать код
    public static MessageType fromCode(int code) {

        for (MessageType type : values()) {
            if (type.code == code) {
                return type;
            }
        }

        throw new IllegalArgumentException("Unknown message type code " + code);
    }

    public int getCode() {
        return code;
    }
}
