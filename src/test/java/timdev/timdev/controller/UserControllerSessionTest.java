package timdev.timdev.controller;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import timdev.timdev.entity.User;

class UserControllerSessionTest {

    @Test
    void nonBlankPasswordRequiresSessionTermination() {
        User user = new User();
        user.setPassword("new-password");

        assertThat(UserController.hasNewPassword(user)).isTrue();
    }

    @Test
    void blankOrMissingPasswordKeepsExistingSessions() {
        User user = new User();

        assertThat(UserController.hasNewPassword(user)).isFalse();

        user.setPassword("   ");
        assertThat(UserController.hasNewPassword(user)).isFalse();
    }
}
