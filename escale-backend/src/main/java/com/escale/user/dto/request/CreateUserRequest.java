package com.escale.user.dto.request;

import java.util.Set;

import io.swagger.v3.oas.annotations.media.Schema;
import com.escale.common.validation.ValidationPatterns;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @Size(max = 30) @Pattern(regexp = ValidationPatterns.PHONE, message = "numéro de téléphone invalide") String phone,
        @Schema(description = "Mot de passe initial : 12 caractères minimum, 72 octets maximum")
        @NotBlank @Size(max = 128) String password,
        @Schema(description = "Codes des rôles à attribuer (requiert en plus USER_ASSIGN_ROLES)")
        Set<@NotBlank String> roleCodes) {

    public Set<String> roleCodesOrEmpty() {
        return roleCodes == null ? Set.of() : roleCodes;
    }

    @Override
    public String toString() {
        return "CreateUserRequest[email=%s, roleCodes=%s, password=***]".formatted(email, roleCodes);
    }
}
