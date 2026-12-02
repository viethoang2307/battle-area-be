package dev.battlearena.model;

/** A projectile in flight. Its angle is expressed in radians. */
public record Projectile(
        String id,
        String ownerPlayerId,
        Position position,
        double angle,
        double speed,
        int damage,
        long remainingLifetimeTicks
) {
}
