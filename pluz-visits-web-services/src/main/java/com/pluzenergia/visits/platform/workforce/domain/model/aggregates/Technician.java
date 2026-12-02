package com.pluzenergia.visits.platform.workforce.domain.model.aggregates;

import com.pluzenergia.visits.platform.shared.domain.model.aggregates.AuditableAbstractAggregateRoot;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.GeoLocation;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Language;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/** Field technician of a contractor. Speaks one or more languages and works in a zone. */
@Getter
@Entity
@Table(name = "technicians")
@NoArgsConstructor
public class Technician extends AuditableAbstractAggregateRoot<Technician> {

    @Column(nullable = false, length = 120)
    private String fullName;

    @Column(nullable = false, unique = true)
    private Long userId;

    @Column(nullable = false)
    private Long contractorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Zone zone;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "technician_languages", joinColumns = @JoinColumn(name = "technician_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "language", length = 20)
    private Set<Language> languages = EnumSet.noneOf(Language.class);

    /** Starting point of the daily route (contractor base or technician home). */
    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "latitude", column = @Column(name = "base_latitude")),
            @AttributeOverride(name = "longitude", column = @Column(name = "base_longitude"))})
    private GeoLocation base;

    @Column(length = 20)
    private String phone;

    public Technician(String fullName, Long userId, Long contractorId, Zone zone, Set<Language> languages,
                      GeoLocation base, String phone) {
        if (fullName == null || fullName.isBlank()) throw new IllegalArgumentException("Technician name is required");
        if (userId == null || contractorId == null) throw new IllegalArgumentException("User and contractor are required");
        if (zone == null) throw new IllegalArgumentException("Zone is required");
        if (languages == null || languages.isEmpty()) throw new IllegalArgumentException("At least one language is required");
        if (base == null) throw new IllegalArgumentException("Base location is required");
        this.fullName = fullName.trim();
        this.userId = userId;
        this.contractorId = contractorId;
        this.zone = zone;
        this.languages = EnumSet.copyOf(languages);
        this.base = base;
        this.phone = phone;
    }

    public boolean speaks(Language language) { return languages.contains(language); }

    /** Initials used as avatar, e.g. "Carlos Ramos" -> "CR". */
    public String initials() {
        return Arrays.stream(fullName.split("\\s+")).limit(2).map(w -> w.substring(0, 1).toUpperCase())
                .collect(Collectors.joining());
    }
}
