package com.pluzenergia.visits.platform.analytics.application.internal.queryservices;

import com.pluzenergia.visits.platform.analytics.domain.model.queries.GetContractorIndicatorsQuery;
import com.pluzenergia.visits.platform.analytics.domain.model.queries.GetTechnicianIndicatorsQuery;
import com.pluzenergia.visits.platform.analytics.domain.model.valueobjects.Period;
import com.pluzenergia.visits.platform.analytics.domain.model.valueobjects.StatusCounts;
import com.pluzenergia.visits.platform.analytics.domain.model.valueobjects.VisitRecord;
import com.pluzenergia.visits.platform.analytics.domain.services.IndicatorsCalculator;
import com.pluzenergia.visits.platform.analytics.interfaces.rest.resources.*;
import com.pluzenergia.visits.platform.scheduling.interfaces.acl.AppointmentSnapshot;
import com.pluzenergia.visits.platform.scheduling.interfaces.acl.SchedulingContextFacade;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Language;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.TechnicianSnapshot;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.WorkforceContextFacade;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.*;
import java.util.stream.Collectors;

import static com.pluzenergia.visits.platform.analytics.domain.services.IndicatorsCalculator.*;

/** Read side that builds the live indicators of the contractor panel and the technician app. */
@Service
public class IndicatorsQueryService {

    private static final Locale ES_PE = Locale.forLanguageTag("es-PE");
    private static final int TREND_WEEKS = 8;
    private static final int SPARK_POINTS = 7;
    private static final int MIX_DAYS = 28;

    private final SchedulingContextFacade schedulingContextFacade;
    private final WorkforceContextFacade workforceContextFacade;
    private final Clock clock;

    public IndicatorsQueryService(SchedulingContextFacade schedulingContextFacade, WorkforceContextFacade workforceContextFacade,
                                  Clock clock) {
        this.schedulingContextFacade = schedulingContextFacade;
        this.workforceContextFacade = workforceContextFacade;
        this.clock = clock;
    }

    public ContractorIndicatorsResource handle(GetContractorIndicatorsQuery q) {
        var period = q.period();
        var from = period.start(q.date());
        var to = period.end(q.date());
        var trendFrom = Period.WEEK.start(q.date()).minusWeeks(TREND_WEEKS - 1);
        var sparkFrom = period == Period.DAY ? q.date().minusDays(SPARK_POINTS - 1) : Period.WEEK.start(q.date()).minusWeeks(SPARK_POINTS - 1);
        var earliest = min(trendFrom, sparkFrom, q.date().minusDays(MIX_DAYS - 1));
        var all = schedulingContextFacade.fetchAllContractorAppointments(q.contractorId());
        var records = all.stream().map(IndicatorsQueryService::toRecord).toList();
        var history = records.stream().filter(inRange(earliest, to)).toList();

        var counts = count(history, from, to);
        var previous = count(history, period.start(period.previous(q.date())), period.end(period.previous(q.date())));

        var sparkAttended = new ArrayList<Integer>();
        var sparkPending = new ArrayList<Integer>();
        var sparkRescheduled = new ArrayList<Integer>();
        var sparkAbsent = new ArrayList<Integer>();
        for (int i = SPARK_POINTS - 1; i >= 0; i--) {
            var d = period == Period.DAY ? q.date().minusDays(i) : q.date().minusWeeks(i);
            var c = count(history, period.start(d), period.end(d));
            sparkAttended.add(c.attended());
            sparkPending.add(c.pending());
            sparkRescheduled.add(c.rescheduled());
            sparkAbsent.add(c.absent());
        }

        var trend = new ArrayList<TrendPointResource>();
        for (int i = 0; i < TREND_WEEKS; i++) {
            var weekStart = trendFrom.plusWeeks(i);
            trend.add(new TrendPointResource("S" + (i + 1), weekStart,
                    count(history, weekStart, weekStart.plusDays(6)).presencePercent()));
        }

        var inPeriod = history.stream().filter(inRange(from, to)).filter(v -> !v.cancelled()).toList();
        int confirmed = inPeriod.size();
        int withTechnician = (int) inPeriod.stream().filter(v -> v.technicianId() != null).count();
        int performed = counts.attended() + counts.absent();
        var funnelValues = List.of(confirmed, withTechnician, performed, counts.attended());
        var funnelLabels = List.of("Citas confirmadas", "Con técnico asignado", "Visitas realizadas", "Con cliente presente");
        var funnel = new ArrayList<FunnelStepResource>();
        for (int i = 0; i < funnelValues.size(); i++) {
            Integer conversion = i == 0 || funnelValues.get(i - 1) == 0 ? null
                    : (int) Math.round(funnelValues.get(i) * 100.0 / funnelValues.get(i - 1));
            funnel.add(new FunnelStepResource(funnelLabels.get(i), funnelValues.get(i), conversion));
        }

        var mix = history.stream().filter(inRange(q.date().minusDays(MIX_DAYS - 1), q.date())).toList();
        var byZone = Arrays.stream(Zone.values()).map(z -> {
            var c = count(mix.stream().filter(v -> v.zone() == z).toList());
            return new ZonePresenceResource(z.name(), z.label(), c.presencePercent(), c.attended() + c.absent());
        }).toList();
        var customers = mix.stream().filter(v -> !v.cancelled()).toList();
        var languages = Arrays.stream(Language.values()).map(l -> {
            int n = (int) customers.stream().filter(v -> v.language() == l).count();
            int pct = customers.isEmpty() ? 0 : (int) Math.round(n * 100.0 / customers.size());
            return new LanguageShareResource(l.name(), l.label(), n, pct);
        }).toList();

        var today = LocalDate.now(clock);
        var technicians = workforceContextFacade.fetchTechniciansByContractor(q.contractorId()).stream().map(t -> {
            var own = history.stream().filter(v -> t.id().equals(v.technicianId())).toList();
            var c = count(own, from, to);
            int visitsToday = (int) records.stream()
                    .filter(v -> t.id().equals(v.technicianId()) && today.equals(v.date()) && !v.cancelled()).count();
            return new TechnicianPerformanceResource(t.id(), t.fullName(), initials(t.fullName()), languageLabels(t),
                    t.zone().label(), c.attended(), c.pending(), c.rescheduled(), c.absent(), c.presencePercent(), visitsToday);
        }).toList();

        int unassigned = (int) all.stream().filter(a -> a.isWaiting() && a.technicianId() == null
                && a.visitDate() != null && !a.visitDate().isBefore(today)).count();
        int notContacted = (int) all.stream().filter(a -> "NO_CONTACTADO".equals(a.status())).count();

        return new ContractorIndicatorsResource(period.name(), from, to, toResource(counts), toResource(previous),
                presence(counts), new SparklinesResource(sparkAttended, sparkPending, sparkRescheduled, sparkAbsent),
                trend, funnel, byZone, languages, technicians, unassigned, notContacted);
    }

    public TechnicianIndicatorsResource handle(GetTechnicianIndicatorsQuery q) {
        var from = q.period().start(q.date());
        var to = q.period().end(q.date());
        var weekStart = Period.WEEK.start(q.date());
        var rangeFrom = min(from, weekStart);
        var rangeTo = to.isAfter(weekStart.plusDays(6)) ? to : weekStart.plusDays(6);
        var records = schedulingContextFacade.fetchContractorAppointments(q.contractorId(), rangeFrom, rangeTo).stream()
                .filter(a -> q.technicianId().equals(a.technicianId()))
                .map(IndicatorsQueryService::toRecord).toList();
        var counts = count(records, from, to);
        var today = LocalDate.now(clock);
        var week = new ArrayList<DayBarResource>();
        for (int i = 0; i < 5; i++) {
            var day = weekStart.plusDays(i);
            var dayVisits = records.stream().filter(v -> day.equals(v.date()) && !v.cancelled()).toList();
            int attended = (int) dayVisits.stream().filter(VisitRecord::attended).count();
            int absent = (int) dayVisits.stream().filter(VisitRecord::absent).count();
            var label = capitalize(day.getDayOfWeek().getDisplayName(TextStyle.SHORT, ES_PE).replace(".", ""));
            week.add(new DayBarResource(day, label, day.equals(today), attended, absent,
                    dayVisits.size() - attended - absent, dayVisits.size()));
        }
        return new TechnicianIndicatorsResource(q.period().name(), from, to, toResource(counts), presence(counts), week);
    }

    private static VisitRecord toRecord(AppointmentSnapshot a) {
        return new VisitRecord(a.visitDate(), a.status(), a.zone(), a.language(), a.technicianId());
    }

    private static CountsResource toResource(StatusCounts c) {
        return new CountsResource(c.attended(), c.pending(), c.rescheduled(), c.absent());
    }

    private static PresenceResource presence(StatusCounts c) {
        var value = c.presencePercent();
        return new PresenceResource(value, BASELINE_PRESENCE, GOAL_PRESENCE, gapToGoal(value),
                value != null && value >= GOAL_PRESENCE);
    }

    private static List<String> languageLabels(TechnicianSnapshot t) {
        return t.languages().stream().sorted(Comparator.comparingInt(Enum::ordinal)).map(Language::label).toList();
    }

    private static String initials(String name) {
        return Arrays.stream(name.split("\\s+")).limit(2).map(w -> w.substring(0, 1).toUpperCase()).collect(Collectors.joining());
    }

    private static String capitalize(String v) { return v.isEmpty() ? v : Character.toUpperCase(v.charAt(0)) + v.substring(1); }

    private static LocalDate min(LocalDate... dates) {
        return Arrays.stream(dates).min(Comparator.naturalOrder()).orElseThrow();
    }

}
