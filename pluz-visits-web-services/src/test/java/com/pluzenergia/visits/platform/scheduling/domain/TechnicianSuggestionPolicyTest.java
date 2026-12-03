package com.pluzenergia.visits.platform.scheduling.domain;

import com.pluzenergia.visits.platform.scheduling.domain.services.TechnicianSuggestionPolicy;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.GeoLocation;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Language;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.TechnicianSnapshot;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TechnicianSuggestionPolicyTest {

    private static TechnicianSnapshot tech(long id, String name, Zone zone, Language... languages) {
        return new TechnicianSnapshot(id, name, id, 1L, zone, EnumSet.copyOf(List.of(languages)), new GeoLocation(-12.0, -77.0));
    }

    @Test
    void languageGoesFirstThenZoneThenLoad() {
        var carlos = tech(1, "Carlos Ramos", Zone.PANAMERICANA, Language.ESPANOL, Language.QUECHUA);
        var jorge = tech(2, "Jorge Llanos", Zone.PANAMERICANA, Language.ESPANOL);
        var marta = tech(3, "Marta Ccori", Zone.COLONIAL, Language.ESPANOL, Language.QUECHUA);

        var ranked = TechnicianSuggestionPolicy.rank(List.of(jorge, marta, carlos), Language.QUECHUA, Zone.PANAMERICANA,
                Map.of(1L, 5, 2L, 1, 3L, 0));

        assertThat(ranked).extracting(s -> s.technician().fullName())
                .containsExactly("Carlos Ramos", "Marta Ccori", "Jorge Llanos");
        assertThat(ranked.getFirst().recommended()).isTrue();
        assertThat(ranked.get(1).recommended()).isFalse();
        assertThat(ranked.getFirst().visitsThatDay()).isEqualTo(5);
    }

    @Test
    void withSameLanguageAndZoneTheLessLoadedWins() {
        var carlos = tech(1, "Carlos Ramos", Zone.PANAMERICANA, Language.ESPANOL);
        var ivan = tech(2, "Iván Rojas", Zone.PANAMERICANA, Language.ESPANOL);
        var ranked = TechnicianSuggestionPolicy.rank(List.of(carlos, ivan), Language.ESPANOL, Zone.PANAMERICANA, Map.of(1L, 5, 2L, 7));
        assertThat(ranked.getFirst().technician().fullName()).isEqualTo("Carlos Ramos");
    }
}
