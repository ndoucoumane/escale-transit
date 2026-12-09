package com.escale.client.entity;

import com.escale.client.enums.ClientStatus;
import com.escale.client.enums.ClientType;
import com.escale.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Client de la compagnie (importateur, exportateur...). Jamais supprimé : il est désactivé,
 * afin de préserver l'historique des dossiers qui le référencent.
 */
@Getter
@Entity
@Table(name = "client")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Client extends AuditableEntity {

    @Column(name = "code", nullable = false, updatable = false, length = 20)
    private String code;

    @Column(name = "company_name", nullable = false, length = 200)
    private String companyName;

    @Enumerated(EnumType.STRING)
    @Column(name = "client_type", nullable = false, length = 30)
    private ClientType clientType;

    @Column(name = "ninea", length = 20)
    private String ninea;

    @Column(name = "nif", length = 20)
    private String nif;

    @Column(name = "email", length = 254)
    private String email;

    @Column(name = "phone", length = 30)
    private String phone;

    @Column(name = "address")
    private String address;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ClientStatus status;

    @Column(name = "notes", length = 2000)
    private String notes;

    public static Client create(String code, ClientDetails details) {
        Client client = new Client();
        client.code = code;
        client.status = ClientStatus.ACTIVE;
        client.apply(details);
        return client;
    }

    public void update(ClientDetails details) {
        apply(details);
    }

    public void activate() {
        this.status = ClientStatus.ACTIVE;
    }

    public void deactivate() {
        this.status = ClientStatus.INACTIVE;
    }

    public boolean isActive() {
        return status == ClientStatus.ACTIVE;
    }

    private void apply(ClientDetails details) {
        this.companyName = details.companyName();
        this.clientType = details.clientType();
        this.ninea = details.ninea();
        this.nif = details.nif();
        this.email = details.email();
        this.phone = details.phone();
        this.address = details.address();
        this.city = details.city();
        this.countryCode = details.countryCode();
        this.notes = details.notes();
    }

    /** Données modifiables d'un client, déjà normalisées par le service. */
    public record ClientDetails(String companyName, ClientType clientType, String ninea, String nif, String email,
                                String phone, String address, String city, String countryCode, String notes) {
    }
}
