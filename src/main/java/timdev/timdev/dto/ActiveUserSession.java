package timdev.timdev.dto;

import java.time.Instant;

public record ActiveUserSession(
        String sessionId,
        String displaySessionId,
        String username,
        String role,
        Instant lastRequest,
        boolean currentSession) {
}
