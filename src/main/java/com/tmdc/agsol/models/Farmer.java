package com.tmdc.agsol.models;

import com.tmdc.agsol.enums.AccountRole;
import com.tmdc.agsol.enums.AccountStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "farmer")
public class Farmer {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 100)
    private String firstName;

    @Column(nullable = false, length = 100)
    private String lastName;

    @Column(nullable = false, unique = true)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountStatus status;

    @Column
    private String imageUrl;

    @Column(nullable = false)
    private boolean emailVerified;

    @Column(nullable = false)
    private boolean accountEnabled;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant lastLoginAt;

    private Instant emailVerifiedAt;

    @Builder.Default
    @OneToMany(mappedBy = "farmer", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Farm> farms = new ArrayList<>();

    @Column(nullable = false)
    private boolean deleted = false;

    @Column
    private Instant deletedAt;

    @Column
    private UUID deletedBy;

    @PrePersist
    public void prePersist() {
        emailVerified = false;
        accountEnabled = false;
        deleted = false;
        createdAt = Instant.now();
        status = AccountStatus.PENDING_VERIFICATION;
    }

    public void markAsDeleted(UUID deletedByUserId) {
        this.deleted = true;
        this.deletedAt = Instant.now();
        this.deletedBy = deletedByUserId;
        this.status = AccountStatus.DELETED;
    }

    public void restore() {
        this.deleted = false;
        this.deletedAt = null;
        this.deletedBy = null;
        this.status = AccountStatus.ACTIVE;
    }
}
