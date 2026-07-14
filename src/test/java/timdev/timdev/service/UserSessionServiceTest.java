package timdev.timdev.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.session.SessionRegistryImpl;

import timdev.timdev.dto.ActiveUserSession;
import timdev.timdev.dto.CustomUserDetails;
import timdev.timdev.entity.User;
import timdev.timdev.enums.RoleType;

class UserSessionServiceTest {

    private SessionRegistryImpl sessionRegistry;
    private UserSessionService userSessionService;
    private CustomUserDetails alice;

    @BeforeEach
    void setUp() {
        sessionRegistry = new SessionRegistryImpl();
        userSessionService = new UserSessionService(sessionRegistry);
        alice = userDetails("alice", RoleType.USER);
    }

    @Test
    void listsActiveSessionsAndMarksTheCurrentSession() {
        sessionRegistry.registerNewSession("session-one-123456", alice);
        sessionRegistry.registerNewSession("session-two-654321", alice);

        var sessions = userSessionService.getActiveSessions("session-two-654321");

        assertThat(sessions).hasSize(2);
        assertThat(sessions).extracting(ActiveUserSession::username).containsOnly("alice");
        assertThat(sessions).filteredOn(ActiveUserSession::currentSession)
                .extracting(ActiveUserSession::sessionId)
                .containsExactly("session-two-654321");
    }

    @Test
    void terminatesOneSessionWithoutTerminatingTheOther() {
        sessionRegistry.registerNewSession("first", alice);
        sessionRegistry.registerNewSession("second", alice);

        assertThat(userSessionService.terminateSession("first")).isTrue();

        assertThat(sessionRegistry.getSessionInformation("first").isExpired()).isTrue();
        assertThat(sessionRegistry.getSessionInformation("second").isExpired()).isFalse();
        assertThat(userSessionService.terminateSession("missing")).isFalse();
    }

    @Test
    void terminatesEverySessionForOnlyTheSelectedUser() {
        CustomUserDetails bob = userDetails("bob", RoleType.ADMIN);
        sessionRegistry.registerNewSession("alice-one", alice);
        sessionRegistry.registerNewSession("alice-two", alice);
        sessionRegistry.registerNewSession("bob-one", bob);

        assertThat(userSessionService.terminateUserSessions("alice")).isEqualTo(2);

        assertThat(sessionRegistry.getSessionInformation("alice-one").isExpired()).isTrue();
        assertThat(sessionRegistry.getSessionInformation("alice-two").isExpired()).isTrue();
        assertThat(sessionRegistry.getSessionInformation("bob-one").isExpired()).isFalse();
    }

    private CustomUserDetails userDetails(String username, RoleType role) {
        User user = new User();
        user.setUsername(username);
        user.setRole(role);
        return new CustomUserDetails(user);
    }
}
