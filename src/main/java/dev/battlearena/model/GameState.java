package dev.battlearena.model;

import java.util.List;
import java.util.Map;

/** A match snapshot; winnerId is null until a winner is determined or for a draw. */
public record GameState(
        String matchId,
        GameStatus status,
        long tick,
        Map<String, PlayerState> players,
        List<Projectile> projectiles,
        String winnerId,
        String mapId
) {
    public GameState {
        players = Map.copyOf(players);
        projectiles = List.copyOf(projectiles);
    }
}
