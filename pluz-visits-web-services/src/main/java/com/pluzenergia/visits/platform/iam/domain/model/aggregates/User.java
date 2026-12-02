package com.pluzenergia.visits.platform.iam.domain.model.aggregates;

import com.pluzenergia.visits.platform.iam.domain.model.valueobjects.Roles;
import com.pluzenergia.visits.platform.shared.domain.model.aggregates.AuditableAbstractAggregateRoot;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Platform user that can authenticate with username and password. */
@Getter
@Entity
@Table(name = "users")
@NoArgsConstructor
public class User extends AuditableAbstractAggregateRoot<User> {

    @Column(nullable = false, unique = true, length = 60)
    private String username;

    @Column(nullable = false)
    private String password;

    @Column(nullable = false, length = 120)
    private String fullName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Roles role;

    public User(String username, String encodedPassword, String fullName, Roles role) {
        if (username == null || username.isBlank()) throw new IllegalArgumentException("Username is required");
        if (encodedPassword == null || encodedPassword.isBlank()) throw new IllegalArgumentException("Password is required");
        if (role == null) throw new IllegalArgumentException("Role is required");
        this.username = username.trim().toLowerCase();
        this.password = encodedPassword;
        this.fullName = fullName == null || fullName.isBlank() ? this.username : fullName.trim();
        this.role = role;
    }
}
