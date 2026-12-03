package com.pluzenergia.visits.platform.shared.infrastructure.seeding;

import com.pluzenergia.visits.platform.iam.interfaces.acl.IamContextFacade;
import com.pluzenergia.visits.platform.iam.infrastructure.persistence.jpa.repositories.UserRepository;
import com.pluzenergia.visits.platform.scheduling.domain.model.aggregates.Appointment;
import com.pluzenergia.visits.platform.scheduling.domain.model.commands.*;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.*;
import com.pluzenergia.visits.platform.scheduling.domain.services.AppointmentCommandService;
import com.pluzenergia.visits.platform.scheduling.infrastructure.persistence.jpa.repositories.AppointmentRepository;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.GeoLocation;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Language;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;
import com.pluzenergia.visits.platform.workforce.domain.model.aggregates.Technician;
import com.pluzenergia.visits.platform.workforce.domain.model.commands.RegisterContractorCommand;
import com.pluzenergia.visits.platform.workforce.domain.model.commands.RegisterTechnicianCommand;
import com.pluzenergia.visits.platform.workforce.domain.services.WorkforceCommandService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Loads example data (the same people of the prototype) so the panel and the app can be tried right away.
 * Users (password for all: Pluz2026!):
 *  - marco.lara: route coordinator of "Contratista Lima 1" (web panel)
 *  - carlos.ramos, diego.salas, ...: technicians (mobile app)
 *  - asistente: service account of the WhatsApp assistant (API only)
 */
@Component
public class DemoDataSeeder {

    public static final String DEMO_PASSWORD = "Pluz2026!";
    private static final Logger LOG = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final DateTimeFormatter OFFER = DateTimeFormatter.ofPattern("EEE d MMM", Locale.forLanguageTag("es-PE"));

    private static final String[] FIRST = {"Carmen", "Jorge", "Elena", "Raúl", "Gloria", "Andrés", "Rocío", "Miguel", "Patricia",
            "Óscar", "Liliana", "Víctor", "Nancy", "Walter", "Silvia", "Hernán", "Milagros", "Fredy", "Yolanda", "César",
            "Karina", "Teodoro", "Flor", "Alberto", "Maribel", "Renzo", "Doris", "Edwin", "Susana", "Percy"};
    private static final String[] LAST = {"Ríos", "Salas", "Vega", "Tello", "Chávez", "Vilca", "Salazar", "Quispe", "Huamán",
            "Mamani", "Condori", "Flores", "Rojas", "Torres", "Paredes", "Gutiérrez", "Cárdenas", "Mendoza", "Ccahuana", "Apaza",
            "Ramírez", "Luna", "Benites", "Cruz", "Espinoza"};
    private static final String[] STREETS = {"Av. Universitaria", "Jr. Los Jazmines", "Calle Las Begonias", "Av. Tomás Valle",
            "Jr. Huánuco", "Psje. Los Cedros", "Av. Naranjal", "Calle Santa Rosa", "Jr. Los Geranios", "Av. Túpac Amaru",
            "Calle Los Laureles", "Jr. San Martín", "Av. Alfredo Mendiola", "Calle Las Orquídeas", "Jr. Ayacucho"};

    private final boolean enabled;
    private final UserRepository userRepository;
    private final IamContextFacade iamContextFacade;
    private final WorkforceCommandService workforceCommandService;
    private final AppointmentCommandService appointmentCommandService;
    private final AppointmentRepository appointmentRepository;
    private final Clock clock;
    private final Random random = new Random(2026);

    public DemoDataSeeder(@Value("${app.seed.enabled:true}") boolean enabled, UserRepository userRepository,
                          IamContextFacade iamContextFacade, WorkforceCommandService workforceCommandService,
                          AppointmentCommandService appointmentCommandService, AppointmentRepository appointmentRepository,
                          Clock clock) {
        this.enabled = enabled;
        this.userRepository = userRepository;
        this.iamContextFacade = iamContextFacade;
        this.workforceCommandService = workforceCommandService;
        this.appointmentCommandService = appointmentCommandService;
        this.appointmentRepository = appointmentRepository;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void seed() {
        if (!enabled || userRepository.existsByUsername("marco.lara")) return;
        LOG.info("Cargando datos de ejemplo de Pluz Energía...");
        var coordinatorId = iamContextFacade.createUser("marco.lara", DEMO_PASSWORD, "Marco Lara", "CONTRACTOR");
        iamContextFacade.createUser("asistente", DEMO_PASSWORD, "Asistente de WhatsApp", "ASSISTANT");
        var contractor = workforceCommandService.handle(new RegisterContractorCommand("Contratista Lima 1", coordinatorId));
        var cid = contractor.getId();

        var carlos = technician(cid, "Carlos Ramos", Zone.PANAMERICANA, -11.9968, -77.0612, Language.ESPANOL, Language.QUECHUA);
        var diego = technician(cid, "Diego Salas", Zone.COLONIAL, -12.0468, -77.0712, Language.ESPANOL);
        var ruben = technician(cid, "Rubén Castillo", Zone.NORTE_CHICO, -11.4985, -77.2075, Language.ESPANOL, Language.INGLES);
        var marta = technician(cid, "Marta Ccori", Zone.COLONIAL, -12.0532, -77.0951, Language.ESPANOL, Language.QUECHUA);
        var jorge = technician(cid, "Jorge Llanos", Zone.PANAMERICANA, -11.9552, -77.0698, Language.ESPANOL);
        var elena = technician(cid, "Elena Paucar", Zone.NORTE_CHICO, -11.4890, -77.2160, Language.ESPANOL, Language.QUECHUA);
        var ivan = technician(cid, "Iván Rojas", Zone.PANAMERICANA, -11.9420, -77.0640, Language.ESPANOL, Language.INGLES);
        var sonia = technician(cid, "Sonia Tito", Zone.COLONIAL, -12.0488, -77.0603, Language.ESPANOL);
        // Technician only for demo tests: left out of the team so he starts with no past, today or upcoming visits.
        technician(cid, "Tomás Prueba", Zone.PANAMERICANA, -11.9905, -77.0703, Language.ESPANOL, Language.QUECHUA);
        var team = List.of(carlos, diego, ruben, marta, jorge, elena, ivan, sonia);

        var today = LocalDate.now(clock);
        seedHistory(cid, team, today);
        seedToday(cid, team, today, carlos, diego, ruben, jorge, ivan);
        seedUpcoming(cid, team, today, carlos);
        seedUnassignedAndNotContacted(cid, today);
        LOG.info("Datos de ejemplo listos. Usuarios: marco.lara, carlos.ramos, asistente (clave {})", DEMO_PASSWORD);
    }

    // ---------------------------------------------------------------------------------------------------------

    private Technician technician(Long contractorId, String name, Zone zone, double lat, double lng, Language... languages) {
        var username = normalize(name);
        var userId = iamContextFacade.createUser(username, DEMO_PASSWORD, name, "TECHNICIAN");
        return workforceCommandService.handle(new RegisterTechnicianCommand(name, userId, contractorId, zone,
                EnumSet.copyOf(List.of(languages)), new GeoLocation(lat, lng), "9" + (10000000 + random.nextInt(89999999))));
    }

    /** Closed visits of the last 8 weeks with customer presence rising toward the goal. */
    private void seedHistory(Long cid, List<Technician> team, LocalDate today) {
        int[] presence = {10, 22, 31, 40, 47, 53, 58};
        var currentMonday = today.minusDays(today.getDayOfWeek().getValue() - 1L);
        for (int w = 0; w < presence.length; w++) {
            var monday = currentMonday.minusWeeks(presence.length - w);
            seedClosedWeek(cid, team, monday, 5, 30, presence[w]);
        }
        int daysThisWeek = (int) (today.toEpochDay() - currentMonday.toEpochDay());
        if (daysThisWeek > 0) seedClosedWeek(cid, team, currentMonday, Math.min(daysThisWeek, 5), 6 * Math.min(daysThisWeek, 5), 64);
    }

    private void seedClosedWeek(Long cid, List<Technician> team, LocalDate monday, int days, int total, int presencePct) {
        int attended = Math.round(total * presencePct / 100f);
        var outcomes = new ArrayList<Boolean>();
        for (int i = 0; i < total; i++) outcomes.add(i < attended);
        Collections.shuffle(outcomes, random);
        for (int i = 0; i < total; i++) {
            var tech = team.get(random.nextInt(team.size()));
            var date = monday.plusDays(random.nextInt(days));
            var hour = 9 + random.nextInt(6);
            var a = draft(cid, randomName(), tech.getZone(), languageFor(tech), date, LocalTime.of(hour, 0));
            a.assignTechnician(tech.getId(), at(date, LocalTime.of(7, 30)));
            if (random.nextInt(10) == 0) {
                // A few were rescheduled once before being visited.
                a.reschedule(date, new TimeWindow(LocalTime.of(hour, 0), LocalTime.of(hour + 2, 0)));
            }
            closeAt(a, tech, date, LocalTime.of(hour, 25), outcomes.get(i));
        }
    }

    private void seedToday(Long cid, List<Technician> team, LocalDate today, Technician carlos, Technician diego,
                           Technician ruben, Technician jorge, Technician ivan) {
        // Carlos Ramos: the route of the prototype (María Quispe arrives later through the contractor panel).
        var rosa = operational(cid, "Rosa Huamán", null, Language.ESPANOL, "Jr. Las Dalias 88", "Casa azul de dos pisos",
                "Los Olivos", Zone.PANAMERICANA, -11.9905, -77.0703, today, 10);
        photos(rosa, true, true);
        assign(rosa, carlos, cid);
        var pedro = operational(cid, "Pedro Mamani", null, Language.QUECHUA, "Calle Cusco 301", "Frente al mercado",
                "Independencia", Zone.PANAMERICANA, -11.9938, -77.0548, today, 11);
        assign(pedro, carlos, cid);
        var juan = operational(cid, "Juan Pérez", null, Language.ESPANOL, "Av. Grau 560", "Al lado de la botica",
                "Los Olivos", Zone.PANAMERICANA, -11.9791, -77.0662, today, 13);
        photos(juan, true, true);
        assign(juan, carlos, cid);
        var lucia = operational(cid, "Lucía Torres", null, Language.ESPANOL, "Psje. El Sol 45", "Portón negro",
                "San Martín de Porres", Zone.PANAMERICANA, -12.0021, -77.0789, today, 14);
        photos(lucia, true, true);
        assign(lucia, carlos, cid);
        var ana = operational(cid, "Ana Flores", null, Language.ESPANOL, "Av. Del Mar 912", "Esquina con Jr. Puno",
                "Comas", Zone.PANAMERICANA, -11.9583, -77.0571, today, 15);
        assign(ana, carlos, cid);

        // Named visits of other technicians shown in the prototype.
        assign(operational(cid, "Teresa Rivas", null, Language.ESPANOL, "Av. Colonial 1450", "Edificio crema",
                "Cercado de Lima", Zone.COLONIAL, -12.0479, -77.0802, today, 9), diego, cid);
        assign(operational(cid, "Hugo Cano", null, Language.ESPANOL, "Jr. Huarochirí 233", "Reja verde",
                "Cercado de Lima", Zone.COLONIAL, -12.0455, -77.0688, today, 12), diego, cid);
        assign(operational(cid, "Daniel Ortiz", null, Language.ESPANOL, "Calle Derecha 120", "Cerca de la plaza",
                "Huaral", Zone.NORTE_CHICO, -11.4952, -77.2071, today, 10), ruben, cid);
        assign(operational(cid, "Emma Brown", null, Language.INGLES, "Av. Chancay 845", "Casa con jardín",
                "Huaral", Zone.NORTE_CHICO, -11.5021, -77.2144, today, 13), ruben, cid);

        // The rest of the team has a normal day; the ones whose window already passed are closed.
        var loads = Map.of(diego.getId(), 2, ruben.getId(), 2, jorge.getId(), 6, ivan.getId(), 6);
        var now = LocalTime.now(clock);
        for (var tech : team) {
            if (tech.getId().equals(carlos.getId())) continue;
            int extra = loads.getOrDefault(tech.getId(), 3 + random.nextInt(2));
            for (int i = 0; i < extra; i++) {
                int hour = 9 + (i * 6 / Math.max(extra, 1));
                var a = operational(cid, randomName(), null, languageFor(tech), randomStreet(), null, null, tech.getZone(),
                        jitter(tech.getBase().latitude()), jitter(tech.getBase().longitude()), today, hour);
                photos(a, random.nextBoolean(), random.nextBoolean());
                assign(a, tech, cid);
                if (now.isAfter(LocalTime.of(hour + 1, 15))) closeToday(a, tech, random.nextInt(4) != 0);
            }
        }
    }

    private void seedUpcoming(Long cid, List<Technician> team, LocalDate today, Technician carlos) {
        var tomorrow = today.plusDays(1);
        assign(operational(cid, "Gloria Chávez", null, Language.ESPANOL, "Jr. Los Jazmines 310", "Casa de esquina",
                "Los Olivos", Zone.PANAMERICANA, -11.9862, -77.0715, tomorrow, 9), carlos, cid);
        assign(operational(cid, "Andrés Vilca", null, Language.QUECHUA, "Av. Naranjal 1022", "Junto al colegio",
                "Independencia", Zone.PANAMERICANA, -11.9781, -77.0583, tomorrow, 11), carlos, cid);
        assign(operational(cid, "Rocío Salazar", null, Language.ESPANOL, "Calle Santa Rosa 77", null,
                "Comas", Zone.PANAMERICANA, -11.9612, -77.0545, today.plusDays(2), 10), carlos, cid);
        for (var tech : team) {
            if (tech.getId().equals(carlos.getId())) continue;
            for (int d = 1; d <= 3; d++) {
                int n = 1 + random.nextInt(2);
                for (int i = 0; i < n; i++) {
                    assign(operational(cid, randomName(), null, languageFor(tech), randomStreet(), null, null, tech.getZone(),
                            jitter(tech.getBase().latitude()), jitter(tech.getBase().longitude()), today.plusDays(d),
                            9 + random.nextInt(6)), tech, cid);
                }
            }
        }
    }

    private void seedUnassignedAndNotContacted(Long cid, LocalDate today) {
        var maria = appointmentCommandService.handle(new ScheduleAppointmentCommand(cid,
                new Customer("María Quispe", "987654321", "María Quispe", Language.ESPANOL),
                new ServiceAddress("Av. Los Pinos 214", "Frente a la bodega verde", "Independencia", Zone.PANAMERICANA),
                new GeoLocation(-11.9989, -77.0574), today, window(9)));
        maria.overrideVisitCode("4827");
        appointmentRepository.save(maria);
        photos(maria, true, false);
        operational(cid, "Julia Condori", null, Language.QUECHUA, "Jr. Chancay 455", "Al costado de la parroquia",
                "Cercado de Lima", Zone.COLONIAL, -12.0502, -77.0751, today.plusDays(1), 10);
        operational(cid, "Sofía Rojas", null, Language.INGLES, "Av. Grau 210", "Casa amarilla",
                "Huaral", Zone.NORTE_CHICO, -11.4968, -77.2102, today.plusDays(1), 9);
        operational(cid, "Luis Paredes", null, Language.ESPANOL, "Calle Las Begonias 98", "Puerta de madera",
                "Los Olivos", Zone.PANAMERICANA, -11.9832, -77.0748, today.plusDays(1), 14);

        var offered = String.join(", ", today.plusDays(2).format(OFFER), today.plusDays(5).format(OFFER),
                today.plusDays(6).format(OFFER));
        notContacted(cid, "Carmen Díaz", Language.ESPANOL, "Jr. Ica 615", Zone.COLONIAL, -12.0491, -77.0663, offered);
        notContacted(cid, "Wilber Huanca", Language.QUECHUA, "Calle Morales 50", Zone.NORTE_CHICO, -11.4911, -77.2049, offered);
    }

    // ---------------------------------------------------------------------------------------------------------

    private Appointment operational(Long cid, String name, String attendee, Language language, String street, String reference,
                                    String district, Zone zone, double lat, double lng, LocalDate date, int hour) {
        return appointmentCommandService.handle(new ScheduleAppointmentCommand(cid,
                new Customer(name, phone(), attendee, language), new ServiceAddress(street, reference, district, zone),
                new GeoLocation(lat, lng), date, window(hour)));
    }

    private void notContacted(Long cid, String name, Language language, String street, Zone zone, double lat, double lng,
                              String offered) {
        var a = appointmentCommandService.handle(new ScheduleAppointmentCommand(cid, new Customer(name, phone(), null, language),
                new ServiceAddress(street, null, null, zone), new GeoLocation(lat, lng), null, null));
        appointmentCommandService.handle(new MarkAppointmentNotContactedCommand(a.getId(), offered));
    }

    private void assign(Appointment a, Technician tech, Long cid) {
        appointmentCommandService.handle(new AssignTechnicianCommand(a.getId(), tech.getId(), cid));
    }

    private void photos(Appointment a, boolean facade, boolean meter) {
        if (facade) appointmentCommandService.handle(new RegisterPhotoEvidenceCommand(a.getId(), PhotoType.FACHADA,
                PhotoReviewStatus.REVISADA_IA, null, "Fachada completa y de frente"));
        if (meter) appointmentCommandService.handle(new RegisterPhotoEvidenceCommand(a.getId(), PhotoType.MEDIDOR,
                PhotoReviewStatus.REVISADA_IA, null, "Lugar del medidor visible"));
    }

    private void closeToday(Appointment a, Technician tech, boolean attended) {
        var fresh = appointmentRepository.findById(a.getId()).orElseThrow();
        if (attended) {
            appointmentCommandService.handle(new ConfirmVisitCodeCommand(fresh.getId(), tech.getId(), fresh.getVisitCode()));
            appointmentCommandService.handle(new CompleteVisitCommand(fresh.getId(), tech.getId()));
        } else {
            appointmentCommandService.handle(new MarkCustomerAbsentCommand(fresh.getId(), tech.getId()));
        }
    }

    /** Historical visit: built in memory and stored without publishing events (no messages, no route changes). */
    private Appointment draft(Long cid, String name, Zone zone, Language language, LocalDate date, LocalTime start) {
        var center = center(zone);
        var a = Appointment.schedule(requestNumber(date), cid, new Customer(name, phone(), null, language),
                new ServiceAddress(randomStreet(), null, null, zone), new GeoLocation(jitter(center[0]), jitter(center[1])),
                date, new TimeWindow(start, start.plusHours(2)));
        return a;
    }

    private void closeAt(Appointment a, Technician tech, LocalDate date, LocalTime time, boolean attended) {
        var when = at(date, time);
        if (attended) {
            a.confirmVisitCode(tech.getId(), a.getVisitCode(), date, when);
            a.complete(tech.getId(), when.plusSeconds(35 * 60));
        } else {
            a.markCustomerAbsent(tech.getId(), date, when);
        }
        a.discardDomainEvents();
        appointmentRepository.save(a);
    }

    private String requestNumber(LocalDate date) {
        String candidate;
        do {
            candidate = "FAC-" + date.format(DateTimeFormatter.ofPattern("yyMMdd")) + "-" + String.format("%04d", random.nextInt(10000));
        } while (appointmentRepository.existsByRequestNumber(candidate));
        return candidate;
    }

    private Instant at(LocalDate date, LocalTime time) { return date.atTime(time).atZone(clock.getZone()).toInstant(); }

    private static TimeWindow window(int hour) { return new TimeWindow(LocalTime.of(hour, 0), LocalTime.of(hour + 2, 0)); }

    private Language languageFor(Technician tech) {
        int roll = random.nextInt(100);
        if (roll < 17 && tech.speaks(Language.QUECHUA)) return Language.QUECHUA;
        if (roll >= 95 && tech.speaks(Language.INGLES)) return Language.INGLES;
        return Language.ESPANOL;
    }

    private String randomName() { return FIRST[random.nextInt(FIRST.length)] + " " + LAST[random.nextInt(LAST.length)]; }

    private String randomStreet() { return STREETS[random.nextInt(STREETS.length)] + " " + (100 + random.nextInt(1200)); }

    private String phone() { return "9" + (10000000 + random.nextInt(89999999)); }

    private double jitter(double value) { return value + (random.nextDouble() - 0.5) * 0.03; }

    private static double[] center(Zone zone) {
        return switch (zone) {
            case PANAMERICANA -> new double[]{-11.985, -77.065};
            case COLONIAL -> new double[]{-12.049, -77.080};
            case NORTE_CHICO -> new double[]{-11.496, -77.208};
        };
    }

    private static String normalize(String name) {
        var plain = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return plain.toLowerCase().replace(' ', '.');
    }
}
