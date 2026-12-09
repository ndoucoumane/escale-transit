package com.escale.client.dto.request;

import com.escale.common.validation.ValidationPatterns;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Création ou remplacement d'un contact. Un email ou un téléphone est obligatoire. */
public record ClientContactRequest(
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @Size(max = 100) String jobTitle,
        @Email @Size(max = 254) String email,
        @Size(max = 30) @Pattern(regexp = ValidationPatterns.PHONE, message = "numéro de téléphone invalide") String phone,
        @Schema(description = "Contact principal du client ; l'ancien contact principal perd ce statut")
        boolean primary) {
}
