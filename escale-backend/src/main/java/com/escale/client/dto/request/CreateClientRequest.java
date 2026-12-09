package com.escale.client.dto.request;

import com.escale.client.enums.ClientType;
import com.escale.common.validation.ValidationPatterns;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Le code client n'est jamais fourni : il est attribué par le serveur. */
public record CreateClientRequest(
        @Schema(description = "Raison sociale, ou nom complet pour un particulier")
        @NotBlank @Size(max = 200) String companyName,
        @NotNull ClientType clientType,
        @Schema(description = "NINEA, normalisé en majuscules sans séparateur ; unique s'il est renseigné")
        @Size(max = 30) String ninea,
        @Schema(description = "NIF, normalisé en majuscules sans séparateur ; unique s'il est renseigné")
        @Size(max = 30) String nif,
        @Email @Size(max = 254) String email,
        @Size(max = 30) @Pattern(regexp = ValidationPatterns.PHONE, message = "numéro de téléphone invalide") String phone,
        @Size(max = 255) String address,
        @Size(max = 100) String city,
        @Schema(description = "Code pays ISO 3166-1 alpha-2", example = "SN")
        @NotBlank @Pattern(regexp = ValidationPatterns.COUNTRY_CODE, message = "doit être un code pays ISO à 2 lettres") String countryCode,
        @Size(max = 2000) String notes) {
}
