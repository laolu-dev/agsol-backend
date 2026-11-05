package com.tmdc.agsol.models;

import com.tmdc.agsol.enums.AccountStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Getter
@Setter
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
    private AccountStatus status;

    @Column
    private String imageUrl;

    @Column(nullable = false)
    private boolean emailVerified;

    @Column(nullable = false)
    private boolean accountEnabled;

    @Column(nullable = false)
    private Instant createdAt;

    /** Concurrent edits conflict (409) instead of the later one silently winning */
    @Version
    private long version;

    private Instant lastLoginAt;

    private Instant emailVerifiedAt;

    /** Tokens issued before this moment are rejected. Set on logout. */
    private Instant tokensValidAfter;

    @Builder.Default
    @OneToMany(mappedBy = "farmer", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Farm> farms = new ArrayList<>();

    // The deleted, deleted_at and deleted_by columns are unused (accounts are hard-deleted)
    // and no longer mapped; a later migration drops them.

    @PrePersist
    public void prePersist() {
        emailVerified = false;
        accountEnabled = false;
        createdAt = Instant.now();
        status = AccountStatus.PENDING_VERIFICATION;
    }
}
