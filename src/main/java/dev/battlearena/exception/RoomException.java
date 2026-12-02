package dev.battlearena.exception;

/** A room operation failed due to a business rule. */
public class RoomException extends RuntimeException {
    public enum Code {
        INVALID_ARGUMENT, ROOM_NOT_FOUND, ROOM_FULL, PLAYER_ALREADY_IN_ROOM,
        PLAYER_NOT_IN_ROOM, ROOM_NOT_WAITING
    }

    private final Code code;

    public RoomException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code getCode() {
        return code;
    }
}
