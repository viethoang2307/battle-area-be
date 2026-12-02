package dev.battlearena.model;

/** A participant in a room, independent of their WebSocket session. */
public record Player(String id, String displayName, boolean ready, boolean connected) {
}
