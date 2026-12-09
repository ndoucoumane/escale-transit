package com.escale.client.entity;

import com.escale.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Interlocuteur chez un client (déclarant, responsable logistique, comptable...). */
@Getter
@Entity
@Table(name = "client_contact")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ClientContact extends AuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id", nullable = false, updatable = false)
    private Client client;

    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    @Column(name = "job_title", length = 100)
    private String jobTitle;

    @Column(name = "email", length = 254)
    private String email;

    @Column(name = "phone", length = 30)
    private String phone;

    @Column(name = "is_primary", nullable = false)
    private boolean primary;

    public static ClientContact create(Client client, ContactDetails details) {
        ClientContact contact = new ClientContact();
        contact.client = client;
        contact.apply(details);
        return contact;
    }

    public void update(ContactDetails details) {
        apply(details);
    }

    public void markPrimary() {
        this.primary = true;
    }

    public void unmarkPrimary() {
        this.primary = false;
    }

    private void apply(ContactDetails details) {
        this.firstName = details.firstName();
        this.lastName = details.lastName();
        this.jobTitle = details.jobTitle();
        this.email = details.email();
        this.phone = details.phone();
    }

    public record ContactDetails(String firstName, String lastName, String jobTitle, String email, String phone) {
    }
}
