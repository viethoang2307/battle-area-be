package dev.battlearena.model;

/** State of a player in one match. Angles are in radians; lastShotAtTick is null before the first shot. */
public record PlayerState(
        String playerId,
        Position position,
        double angle,
        int health,
        Long lastShotAtTick
) {
    /** A player is alive while their health is positive. */
    public boolean alive() {
        return health > 0;
    }
}
