package com.escale.auth.controller;

import com.escale.auth.dto.request.ChangePasswordRequest;
import com.escale.auth.dto.request.LoginRequest;
import com.escale.auth.dto.response.AuthTokenResponse;
import com.escale.auth.dto.response.CurrentUserResponse;
import com.escale.auth.service.AuthService;
import com.escale.auth.service.AuthenticationResult;
import com.escale.auth.service.ClientInfo;
import com.escale.common.response.ApiResponse;
import com.escale.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Authentification", description = """
        Jeton d'accès JWT (en-tête Authorization: Bearer) de courte durée + jeton de rafraîchissement \
        à usage unique dans un cookie HttpOnly. Le frontend doit sérialiser les appels à /refresh \
        (un seul rafraîchissement à la fois) et envoyer les requêtes /auth avec credentials: 'include'.""")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private static final String REFRESH_COOKIE = "${escale.security.refresh-token.cookie-name}";

    private final AuthService authService;
    private final RefreshTokenCookies cookies;

    public AuthController(AuthService authService, RefreshTokenCookies cookies) {
        this.authService = authService;
        this.cookies = cookies;
    }

    @Operation(summary = "Se connecter",
            description = "401 INVALID_CREDENTIALS (email inconnu, mot de passe erroné ou compte désactivé, volontairement indiscernables) ou 401 ACCOUNT_LOCKED après trop d'échecs.")
    @SecurityRequirements
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthTokenResponse>> login(@Valid @RequestBody LoginRequest request,
                                                                HttpServletRequest httpRequest) {
        AuthenticationResult result = authService.login(request,
                new ClientInfo(httpRequest.getRemoteAddr(), httpRequest.getHeader(HttpHeaders.USER_AGENT)));
        return withTokens(result, "Connexion réussie");
    }

    @Operation(summary = "Renouveler le jeton d'accès",
            description = "Utilise le cookie de rafraîchissement, qui est remplacé (rotation). Réutiliser un ancien jeton révoque la session.")
    @SecurityRequirements
    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthTokenResponse>> refresh(
            @Parameter(hidden = true) @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        return withTokens(authService.refresh(refreshToken), null);
    }

    @Operation(summary = "Se déconnecter",
            description = "Révoque la session (le jeton d'accès devient immédiatement invalide) et efface le cookie. Toujours 200.")
    @SecurityRequirements
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @Parameter(hidden = true) @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser principal) {
        authService.logout(refreshToken, principal);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookies.clear().toString())
                .body(ApiResponse.message("Déconnexion réussie"));
    }

    @Operation(summary = "Profil de l'utilisateur connecté", description = "Inclut ses rôles et permissions effectives.")
    @GetMapping("/me")
    public ApiResponse<CurrentUserResponse> me(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.success(authService.currentUser(principal));
    }

    @Operation(summary = "Changer son mot de passe",
            description = "Révoque les autres sessions de l'utilisateur. 400 INVALID_CURRENT_PASSWORD si le mot de passe actuel est erroné.")
    @PostMapping("/change-password")
    public ApiResponse<Void> changePassword(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser principal,
                                            @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(principal, request);
        return ApiResponse.message("Mot de passe modifié");
    }

    private ResponseEntity<ApiResponse<AuthTokenResponse>> withTokens(AuthenticationResult result, String message) {
        AuthTokenResponse body = AuthTokenResponse.bearer(result.accessToken().value(),
                result.accessToken().expiresInSeconds(), result.accessToken().expiresAt());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookies.create(result.refreshToken(), result.refreshTokenExpiresAt()).toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(ApiResponse.success(message, body));
    }
}
