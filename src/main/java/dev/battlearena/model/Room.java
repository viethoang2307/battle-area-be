package dev.battlearena.model;

import java.util.List;

/** A room snapshot; gameState is null before a match starts. */
public record Room(
        String id,
        String hostPlayerId,
        List<Player> players,
        int maxPlayers,
        RoomStatus status,
        GameState gameState
) {
    public Room {
        players = List.copyOf(players);
    }
}
