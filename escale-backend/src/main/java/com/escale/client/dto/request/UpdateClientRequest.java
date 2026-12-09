package com.escale.client.dto.request;

import com.escale.client.enums.ClientType;
import com.escale.common.validation.ValidationPatterns;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Remplacement des informations d'un client. Le code et le statut ne sont pas modifiables ici
 * (statut : endpoints activate / deactivate).
 */
public record UpdateClientRequest(
        @NotBlank @Size(max = 200) String companyName,
        @NotNull ClientType clientType,
        @Size(max = 30) String ninea,
        @Size(max = 30) String nif,
        @Email @Size(max = 254) String email,
        @Size(max = 30) @Pattern(regexp = ValidationPatterns.PHONE, message = "numéro de téléphone invalide") String phone,
        @Size(max = 255) String address,
        @Size(max = 100) String city,
        @NotBlank @Pattern(regexp = ValidationPatterns.COUNTRY_CODE, message = "doit être un code pays ISO à 2 lettres") String countryCode,
        @Size(max = 2000) String notes,
        @Schema(description = "Version lue lors de la consultation ; 409 si le client a été modifié entre-temps")
        @NotNull Long version) {
}
