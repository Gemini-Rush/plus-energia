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

    private static TechnicianSnapshot techAt(long id, String name, Zone zone, double lat, double lng, Language... languages) {
        return new TechnicianSnapshot(id, name, id, 1L, zone, EnumSet.copyOf(List.of(languages)), new GeoLocation(lat, lng));
    }

    @Test
    void sameLanguageGoesByDistanceToTheCustomer() {
        var lejos = techAt(1, "Diego Salas", Zone.COLONIAL, -12.0468, -77.0712, Language.ESPANOL);
        var cerca = techAt(2, "Carlos Ramos", Zone.PANAMERICANA, -11.9968, -77.0612, Language.ESPANOL);
        var customer = new GeoLocation(-11.9905, -77.0703);

        var ranked = TechnicianSuggestionPolicy.rank(List.of(lejos, cerca), Language.ESPANOL, Zone.PANAMERICANA, customer, Map.of());

        assertThat(ranked).extracting(s -> s.technician().fullName()).containsExactly("Carlos Ramos", "Diego Salas");
        assertThat(ranked.getFirst().recommended()).isTrue();
        assertThat(ranked.getFirst().distanceKm()).isLessThan(ranked.getLast().distanceKm());
    }

    @Test
    void languageStillBeatsDistance() {
        var cercaSinQuechua = techAt(1, "Jorge Llanos", Zone.PANAMERICANA, -11.9905, -77.0703, Language.ESPANOL);
        var lejosConQuechua = techAt(2, "Marta Ccori", Zone.COLONIAL, -12.0532, -77.0951, Language.ESPANOL, Language.QUECHUA);

        var ranked = TechnicianSuggestionPolicy.rank(List.of(cercaSinQuechua, lejosConQuechua), Language.QUECHUA,
                Zone.PANAMERICANA, new GeoLocation(-11.9905, -77.0703), Map.of());

        assertThat(ranked.getFirst().technician().fullName()).isEqualTo("Marta Ccori");
    }

    @Test
    void aTechnicianAtTheDailyLimitGoesLastAndIsNotRecommended() {
        var cercaLlena = techAt(1, "Carlos Ramos", Zone.PANAMERICANA, -11.9968, -77.0612, Language.ESPANOL);
        var lejosLibre = techAt(2, "Diego Salas", Zone.COLONIAL, -12.0468, -77.0712, Language.ESPANOL);

        var ranked = TechnicianSuggestionPolicy.rank(List.of(cercaLlena, lejosLibre), Language.ESPANOL, Zone.PANAMERICANA,
                new GeoLocation(-11.9905, -77.0703), Map.of(1L, TechnicianSuggestionPolicy.MAX_VISITS_PER_DAY));

        assertThat(ranked).extracting(s -> s.technician().fullName()).containsExactly("Diego Salas", "Carlos Ramos");
        assertThat(ranked.getFirst().recommended()).isTrue();
        assertThat(ranked.getLast().atCapacity()).isTrue();
        assertThat(ranked.getLast().recommended()).isFalse();
    }

    @Test
    void ifEveryoneIsFullNobodyIsRecommended() {
        var carlos = tech(1, "Carlos Ramos", Zone.PANAMERICANA, Language.ESPANOL);
        var ranked = TechnicianSuggestionPolicy.rank(List.of(carlos), Language.ESPANOL, Zone.PANAMERICANA,
                Map.of(1L, TechnicianSuggestionPolicy.MAX_VISITS_PER_DAY));
        assertThat(ranked.getFirst().recommended()).isFalse();
    }

    @Test
    void withSameLanguageAndZoneTheLessLoadedWins() {
        var carlos = tech(1, "Carlos Ramos", Zone.PANAMERICANA, Language.ESPANOL);
        var ivan = tech(2, "Iván Rojas", Zone.PANAMERICANA, Language.ESPANOL);
        var ranked = TechnicianSuggestionPolicy.rank(List.of(carlos, ivan), Language.ESPANOL, Zone.PANAMERICANA, Map.of(1L, 5, 2L, 7));
        assertThat(ranked.getFirst().technician().fullName()).isEqualTo("Carlos Ramos");
    }
}
