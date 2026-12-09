package com.escale.auth.service;

/** Origine d'une demande d'authentification, conservée sur la session à des fins de traçabilité. */
public record ClientInfo(String ipAddress, String userAgent) {
}
