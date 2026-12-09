package com.escale.user.event;

import java.util.UUID;

/**
 * Publié (de manière synchrone, dans la transaction en cours) lorsque les accès existants d'un utilisateur
 * doivent être révoqués. Le module d'authentification y réagit en révoquant ses sessions.
 */
public record UserAccessRevokedEvent(UUID userId, Cause cause) {

    public enum Cause {
        USER_DISABLED,
        PASSWORD_RESET
    }
}
