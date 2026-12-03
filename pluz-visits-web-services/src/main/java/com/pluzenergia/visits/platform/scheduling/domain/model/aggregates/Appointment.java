package com.pluzenergia.visits.platform.scheduling.domain.model.aggregates;

import com.pluzenergia.visits.platform.scheduling.domain.model.entities.PhotoEvidence;
import com.pluzenergia.visits.platform.scheduling.domain.model.events.*;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.*;
import com.pluzenergia.visits.platform.shared.domain.exceptions.BusinessRuleViolationException;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ForbiddenOperationException;
import com.pluzenergia.visits.platform.shared.domain.model.aggregates.AuditableAbstractAggregateRoot;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.GeoLocation;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.AppointmentStatus.*;

/**
 * Feasibility visit appointment. Aggregate root of the scheduling context.
 * <p>
 * Flow: the WhatsApp assistant schedules it (CONFIRMADO), the contractor assigns a technician, the
 * technician starts the route (customer is notified "en camino" with a 4 digit code), the customer
 * gives the code on arrival (ATENDIENDO) and the technician closes it (ATENDIDO or AUSENTE).
 */
@Getter
@Entity
@Table(name = "appointments", indexes = {
        @Index(name = "ix_appointments_tech_date", columnList = "technician_id,visit_date"),
        @Index(name = "ix_appointments_contractor_date", columnList = "contractor_id,visit_date")})
@NoArgsConstructor
public class Appointment extends AuditableAbstractAggregateRoot<Appointment> {

    private static final SecureRandom RANDOM = new SecureRandom();

    @Column(nullable = false, unique = true, length = 20)
    private String requestNumber;

    @Column(nullable = false)
    private Long contractorId;

    @Embedded
    private Customer customer;

    @Embedded
    private ServiceAddress address;

    @Embedded
    private GeoLocation location;

    private LocalDate visitDate;

    @Embedded
    private TimeWindow window;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AppointmentStatus status;

    private Long technicianId;
    private Instant assignedAt;

    @Column(length = 4)
    private String visitCode;

    /** Position in the technician's daily route (1-based) and estimated arrival, kept by the routing context. */
    private Integer routeOrder;
    private LocalTime estimatedArrival;

    private Instant onTheWayAt;
    private Instant startedAt;
    private Instant closedAt;

    private int rescheduleCount;

    /** Dates offered in round 2 when the customer was not contacted. */
    @Column(length = 200)
    private String offeredDates;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "appointment_photos", joinColumns = @JoinColumn(name = "appointment_id"))
    @OrderColumn(name = "photo_order")
    private List<PhotoEvidence> photos = new ArrayList<>();

    private Appointment(String requestNumber, Long contractorId, Customer customer, ServiceAddress address,
                        GeoLocation location, LocalDate visitDate, TimeWindow window) {
        if (contractorId == null) throw new IllegalArgumentException("Contractor is required");
        if (customer == null || address == null || location == null)
            throw new IllegalArgumentException("Customer, address and location are required");
        if ((visitDate == null) != (window == null))
            throw new IllegalArgumentException("Visit date and time window go together");
        this.requestNumber = requestNumber;
        this.contractorId = contractorId;
        this.customer = customer;
        this.address = address;
        this.location = location;
        this.visitDate = visitDate;
        this.window = window;
        this.status = visitDate == null ? PENDIENTE : CONFIRMADO;
        this.visitCode = generateVisitCode();
    }

    /**
     * Creates an appointment from the assistant. With a date and window it is CONFIRMADO (round 1 succeeded);
     * without them it stays PENDIENTE until the customer picks a slot.
     */
    public static Appointment schedule(String requestNumber, Long contractorId, Customer customer, ServiceAddress address,
                                       GeoLocation location, LocalDate visitDate, TimeWindow window) {
        var appointment = new Appointment(requestNumber, contractorId, customer, address, location, visitDate, window);
        appointment.addDomainEvent(new AppointmentScheduledEvent(null, contractorId, visitDate));
        return appointment;
    }

    // ----- Assistant actions ---------------------------------------------------------------------------------

    /** Customer that was pending or not contacted finally picks a slot. */
    public void confirmSchedule(LocalDate date, TimeWindow newWindow) {
        if (status != PENDIENTE && status != NO_CONTACTADO)
            throw new BusinessRuleViolationException("Solo se confirma fecha de una cita pendiente o no contactada");
        requireDateAndWindow(date, newWindow);
        this.visitDate = date;
        this.window = newWindow;
        this.status = CONFIRMADO;
        this.offeredDates = null;
    }

    /** After 3 days of reminders without answer the customer is marked as not contacted (round 2 starts). */
    public void markNotContacted(String offeredDates) {
        if (status != PENDIENTE)
            throw new BusinessRuleViolationException("Solo una cita pendiente puede quedar como no contactada");
        this.status = NO_CONTACTADO;
        this.offeredDates = offeredDates;
    }

    /** Customer asks for another date. Allowed only while Pendiente, Confirmado or Reprogramado. */
    public void reschedule(LocalDate newDate, TimeWindow newWindow) {
        if (!RESCHEDULABLE.contains(status))
            throw new BusinessRuleViolationException("La cita está " + status.label().toLowerCase()
                    + ", por eso no se puede reprogramar");
        requireDateAndWindow(newDate, newWindow);
        var previousDate = this.visitDate;
        this.visitDate = newDate;
        this.window = newWindow;
        this.status = REPROGRAMADO;
        this.rescheduleCount++;
        clearRoutePosition();
        this.onTheWayAt = null;
        addDomainEvent(new AppointmentRescheduledEvent(getId(), technicianId, previousDate, newDate));
    }

    public void cancel() {
        if (status == ATENDIENDO || status.isClosed())
            throw new BusinessRuleViolationException("La cita ya no se puede cancelar");
        this.status = CANCELADO;
        this.closedAt = Instant.now();
        clearRoutePosition();
        addDomainEvent(new AppointmentCancelledEvent(getId(), technicianId, visitDate));
    }

    public void registerPhoto(PhotoEvidence photo) {
        if (status.isClosed()) throw new BusinessRuleViolationException("La cita ya está cerrada");
        // A new accepted photo of the same type replaces the previous one.
        if (photo.isAccepted()) photos.removeIf(p -> p.getType() == photo.getType());
        photos.add(photo);
    }

    /**
     * The customer says the technician is not at the right house ("no es ahí"): the reference and/or the
     * location are corrected. Allowed until the appointment is closed. Latitude and longitude go together.
     */
    public void updateAddressDetails(String newReference, Double latitude, Double longitude) {
        if (status.isClosed()) throw new BusinessRuleViolationException("La cita ya está cerrada, no se puede corregir la dirección");
        if ((latitude == null) != (longitude == null)) throw new IllegalArgumentException("Latitud y longitud deben enviarse juntas");
        if (newReference == null && latitude == null) throw new IllegalArgumentException("Indica una referencia o una ubicación");
        if (newReference != null) {
            var reference = newReference.isBlank() ? null : newReference.trim();
            if (reference != null && reference.length() > 200) throw new IllegalArgumentException("La referencia supera los 200 caracteres");
            this.address = new ServiceAddress(address.street(), reference, address.district(), address.zone());
        }
        if (latitude != null) this.location = new GeoLocation(latitude, longitude);
    }

    // ----- Contractor actions --------------------------------------------------------------------------------

    /** Contractor assigns (or reassigns) a technician. Only confirmed or rescheduled appointments can be assigned. */
    public void assignTechnician(Long newTechnicianId, Instant now) {
        if (newTechnicianId == null) throw new IllegalArgumentException("Technician is required");
        if (!SCHEDULED.contains(status))
            throw new BusinessRuleViolationException("Solo se asignan citas confirmadas o reprogramadas");
        if (onTheWayAt != null)
            throw new BusinessRuleViolationException("El técnico ya va en camino, no se puede reasignar");
        if (newTechnicianId.equals(technicianId)) return;
        var previous = this.technicianId;
        this.technicianId = newTechnicianId;
        this.assignedAt = now;
        clearRoutePosition();
        addDomainEvent(new TechnicianAssignedEvent(getId(), newTechnicianId, previous, visitDate));
    }

    // ----- Routing -------------------------------------------------------------------------------------------

    public void updateRoutePosition(Integer order, LocalTime eta) {
        this.routeOrder = order;
        this.estimatedArrival = eta;
    }

    /** The technician heads to this customer: the customer receives map, ETA and visit code. */
    public void markOnTheWay(int etaMinutes, Instant now) {
        if (technicianId == null || !SCHEDULED.contains(status))
            throw new BusinessRuleViolationException("La cita no está lista para la ruta");
        if (onTheWayAt != null) return;
        this.onTheWayAt = now;
        addDomainEvent(new TechnicianOnTheWayEvent(getId(), technicianId, Math.max(etaMinutes, 1)));
    }

    public void delayArrival(int minutes) {
        if (estimatedArrival != null && minutes > 0) this.estimatedArrival = estimatedArrival.plusMinutes(minutes);
    }

    // ----- Technician actions --------------------------------------------------------------------------------

    /** The customer gives the 4 digit code: the visit starts (Atendiendo). */
    public void confirmVisitCode(Long actingTechnicianId, String code, LocalDate today, Instant now) {
        requireAssignedTo(actingTechnicianId);
        if (status == ATENDIENDO) return;
        if (!SCHEDULED.contains(status))
            throw new BusinessRuleViolationException("La visita está " + status.label().toLowerCase());
        if (!today.equals(visitDate))
            throw new BusinessRuleViolationException("La visita no es para hoy");
        if (code == null || !code.trim().equals(visitCode))
            throw new IllegalArgumentException("El código no coincide. Pídele al cliente que lo revise.");
        this.status = ATENDIENDO;
        this.startedAt = now;
        if (onTheWayAt == null) onTheWayAt = now;
        addDomainEvent(new VisitStartedEvent(getId(), technicianId, visitDate));
    }

    /** The technician finishes the inspection with the customer present. */
    public void complete(Long actingTechnicianId, Instant now) {
        requireAssignedTo(actingTechnicianId);
        if (status != ATENDIENDO)
            throw new BusinessRuleViolationException("Primero confirma el código del cliente");
        this.status = ATENDIDO;
        this.closedAt = now;
        addDomainEvent(new VisitClosedEvent(getId(), technicianId, visitDate, VisitOutcome.ATTENDED));
    }

    /** Nobody answered at the property. */
    public void markCustomerAbsent(Long actingTechnicianId, LocalDate today, Instant now) {
        requireAssignedTo(actingTechnicianId);
        if (status != ATENDIENDO && !SCHEDULED.contains(status))
            throw new BusinessRuleViolationException("La visita está " + status.label().toLowerCase());
        if (!today.equals(visitDate))
            throw new BusinessRuleViolationException("Solo se marca ausente el día de la visita");
        this.status = AUSENTE;
        this.closedAt = now;
        addDomainEvent(new VisitClosedEvent(getId(), technicianId, visitDate, VisitOutcome.CUSTOMER_ABSENT));
    }

    // ----- Queries -------------------------------------------------------------------------------------------

    public boolean isAssigned() { return technicianId != null; }

    public boolean canBeRescheduled() { return RESCHEDULABLE.contains(status); }

    /** The chat with the technician opens when he is on the way and closes when the visit ends. */
    public boolean isChatOpen() {
        return onTheWayAt != null && (SCHEDULED.contains(status) || status == ATENDIENDO);
    }

    public boolean hasAcceptedPhoto(PhotoType type) {
        return photos.stream().anyMatch(p -> p.getType() == type && p.isAccepted());
    }

    /**
     * Short summary for the technician. Only the facade photo is required: "Fotos listas" once it is accepted,
     * "Falta la foto de la fachada" otherwise. A meter photo is still accepted but does not count here.
     */
    public String photosSummary() {
        return hasAcceptedPhoto(PhotoType.FACHADA) ? "Fotos listas" : "Falta la foto de la fachada";
    }

    /** Domain events registered and not yet published (read-only view, used by tests). */
    public java.util.Collection<Object> domainEventsForTest() { return java.util.List.copyOf(domainEvents()); }

    /** Removes domain events (used when importing historical data). */
    public void discardDomainEvents() { clearDomainEvents(); }

    private void requireAssignedTo(Long actingTechnicianId) {
        if (technicianId == null || !Objects.equals(technicianId, actingTechnicianId))
            throw new ForbiddenOperationException("Esta visita no está asignada a ti");
    }

    private static void requireDateAndWindow(LocalDate date, TimeWindow window) {
        if (date == null || window == null) throw new IllegalArgumentException("Date and time window are required");
    }

    private void clearRoutePosition() {
        this.routeOrder = null;
        this.estimatedArrival = null;
    }

    private static String generateVisitCode() {
        return String.format("%04d", 1000 + RANDOM.nextInt(9000));
    }

    /** Test and seed helper to set a known code. */
    public void overrideVisitCode(String code) {
        if (code == null || !code.matches("\\d{4}")) throw new IllegalArgumentException("Visit code must have 4 digits");
        this.visitCode = code;
    }
}
