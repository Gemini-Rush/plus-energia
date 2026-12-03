package com.pluzenergia.visits.platform.scheduling.domain.services;

import com.pluzenergia.visits.platform.scheduling.domain.model.aggregates.Appointment;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.AvailabilitySlot;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.TimeWindow;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.AppointmentStatus.CANCELADO;
import static java.time.DayOfWeek.SATURDAY;
import static java.time.DayOfWeek.SUNDAY;

/**
 * Time blocks the WhatsApp assistant can offer. The caller supplies the capacity (technicians of the zone times
 * visits per technician per window) and the appointments of the contractor; this class only applies the rules.
 */
public final class AvailabilityCalculator {

    public static final int DEFAULT_DAYS = 3;
    public static final int MAX_DAYS = 14;

    public static final List<TimeWindow> BLOCKS = List.of(
            new TimeWindow(LocalTime.of(9, 0), LocalTime.of(11, 0)),
            new TimeWindow(LocalTime.of(11, 0), LocalTime.of(13, 0)),
            new TimeWindow(LocalTime.of(14, 0), LocalTime.of(16, 0)),
            new TimeWindow(LocalTime.of(16, 0), LocalTime.of(18, 0)));

    private AvailabilityCalculator() { }

    /**
     * Blocks with free capacity for {@code days} calendar days starting at {@code from}, Monday to Friday only.
     * Days before today are skipped, and so are blocks that already started today. Cancelled appointments do not
     * occupy capacity; any other appointment that overlaps a block does.
     */
    public static List<AvailabilitySlot> calculate(LocalDate from, int days, LocalDateTime now, int capacity,
                                                   List<Appointment> appointments) {
        if (days < 1 || days > MAX_DAYS) throw new IllegalArgumentException("Los días deben estar entre 1 y " + MAX_DAYS);
        var today = now.toLocalDate();
        var slots = new ArrayList<AvailabilitySlot>();
        for (int i = 0; i < days; i++) {
            var date = from.plusDays(i);
            if (date.getDayOfWeek() == SATURDAY || date.getDayOfWeek() == SUNDAY) continue;
            if (date.isBefore(today)) continue;
            for (var block : BLOCKS) {
                if (date.equals(today) && !block.startTime().isAfter(now.toLocalTime())) continue;
                int booked = (int) appointments.stream().filter(a -> occupies(a, date, block)).count();
                if (capacity - booked > 0) {
                    slots.add(new AvailabilitySlot(date, block.startTime(), block.endTime(), capacity, booked));
                }
            }
        }
        return slots;
    }

    private static boolean occupies(Appointment appointment, LocalDate date, TimeWindow block) {
        if (appointment.getStatus() == CANCELADO || appointment.getVisitDate() == null || appointment.getWindow() == null) {
            return false;
        }
        return appointment.getVisitDate().equals(date)
                && appointment.getWindow().startTime().isBefore(block.endTime())
                && appointment.getWindow().endTime().isAfter(block.startTime());
    }
}
