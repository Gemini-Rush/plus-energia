package com.pluzenergia.visits.platform.scheduling.infrastructure.persistence.jpa.repositories;

import com.pluzenergia.visits.platform.scheduling.domain.model.aggregates.Appointment;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.AppointmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

@Repository
public interface AppointmentRepository extends JpaRepository<Appointment, Long> {
    List<Appointment> findByContractorIdAndVisitDateBetween(Long contractorId, LocalDate from, LocalDate to);
    List<Appointment> findByContractorId(Long contractorId);
    List<Appointment> findByTechnicianIdAndVisitDateBetween(Long technicianId, LocalDate from, LocalDate to);
    List<Appointment> findByTechnicianIdAndVisitDate(Long technicianId, LocalDate date);
    List<Appointment> findByContractorIdAndVisitDateAndStatusIn(Long contractorId, LocalDate date, Collection<AppointmentStatus> statuses);
    List<Appointment> findByCustomerPhone(String phone);
    boolean existsByRequestNumber(String requestNumber);
}
