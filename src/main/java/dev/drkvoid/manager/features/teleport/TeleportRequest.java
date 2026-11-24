package dev.drkvoid.manager.features.teleport;

import java.util.UUID;

/**
 * A pending tpa/tpahere request sitting in the queue waiting to be accepted or denied.
 * Immutable — once created, nothing about the request changes.
 * The timestamp is used by the expiry task to automatically clean up old requests.
 */
class TeleportRequest {

    private final UUID requesterId; // who sent the request
    private final UUID targetId;    // who needs to accept/deny it
    private final RequestType type; // tpa or tpahere
    private final long timestamp;   // when it was created (epoch millis)

    TeleportRequest(UUID requesterId, UUID targetId, RequestType type) {
        this.requesterId = requesterId;
        this.targetId = targetId;
        this.type = type;
        this.timestamp = System.currentTimeMillis();
    }

    UUID getRequesterId() {
        return requesterId;
    }

    UUID getTargetId() {
        return targetId;
    }

    RequestType getType() {
        return type;
    }

    long getTimestamp() {
        return timestamp;
    }

    /**
     * Checks if this request has been sitting around longer than the given duration.
     */
    boolean isExpired(long maxAgeMs) {
        return (System.currentTimeMillis() - timestamp) > maxAgeMs;
    }
}