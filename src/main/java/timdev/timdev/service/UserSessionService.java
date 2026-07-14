package timdev.timdev.service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Service;

import timdev.timdev.dto.ActiveUserSession;
import timdev.timdev.dto.CustomUserDetails;

@Service
public class UserSessionService {

    private final SessionRegistry sessionRegistry;

    public UserSessionService(SessionRegistry sessionRegistry) {
        this.sessionRegistry = sessionRegistry;
    }

    public List<ActiveUserSession> getActiveSessions(String currentSessionId) {
        return sessionRegistry.getAllPrincipals().stream()
                .flatMap(principal -> sessionRegistry.getAllSessions(principal, false).stream()
                        .map(session -> toView(principal, session, currentSessionId)))
                .sorted(Comparator.comparing(ActiveUserSession::lastRequest).reversed())
                .toList();
    }

    public boolean terminateSession(String sessionId) {
        SessionInformation session = sessionRegistry.getSessionInformation(sessionId);
        if (session == null || session.isExpired()) {
            return false;
        }
        session.expireNow();
        return true;
    }

    public int terminateUserSessions(String username) {
        int terminated = 0;
        for (Object principal : sessionRegistry.getAllPrincipals()) {
            if (!usernameOf(principal).equals(username)) {
                continue;
            }
            for (SessionInformation session : sessionRegistry.getAllSessions(principal, false)) {
                session.expireNow();
                terminated++;
            }
        }
        return terminated;
    }

    private ActiveUserSession toView(Object principal, SessionInformation session, String currentSessionId) {
        String sessionId = session.getSessionId();
        String role = principal instanceof CustomUserDetails details
                ? details.getUser().getRole().toString()
                : "UNKNOWN";
        return new ActiveUserSession(
                sessionId,
                mask(sessionId),
                usernameOf(principal),
                role,
                Instant.ofEpochMilli(session.getLastRequest().getTime()),
                sessionId.equals(currentSessionId));
    }

    private String usernameOf(Object principal) {
        return principal instanceof CustomUserDetails details
                ? details.getUsername()
                : String.valueOf(principal);
    }

    private String mask(String sessionId) {
        if (sessionId.length() <= 12) {
            return sessionId;
        }
        return sessionId.substring(0, 6) + "..." + sessionId.substring(sessionId.length() - 6);
    }
}
