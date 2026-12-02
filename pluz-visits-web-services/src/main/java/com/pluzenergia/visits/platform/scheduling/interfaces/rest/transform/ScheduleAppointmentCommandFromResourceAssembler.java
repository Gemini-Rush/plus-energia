package com.pluzenergia.visits.platform.scheduling.interfaces.rest.transform;

import com.pluzenergia.visits.platform.scheduling.domain.model.commands.ScheduleAppointmentCommand;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.Customer;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.ServiceAddress;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.TimeWindow;
import com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources.ScheduleAppointmentResource;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.GeoLocation;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Language;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;

public class ScheduleAppointmentCommandFromResourceAssembler {
    public static ScheduleAppointmentCommand toCommandFromResource(ScheduleAppointmentResource r) {
        var language = r.language() == null || r.language().isBlank() ? Language.ESPANOL : Language.valueOf(r.language().trim().toUpperCase());
        var window = r.windowStart() == null && r.windowEnd() == null ? null : new TimeWindow(r.windowStart(), r.windowEnd());
        return new ScheduleAppointmentCommand(r.contractorId(),
                new Customer(r.customerName(), r.customerPhone(), r.attendeeName(), language),
                new ServiceAddress(r.street(), r.reference(), r.district(), Zone.valueOf(r.zone().trim().toUpperCase())),
                new GeoLocation(r.latitude(), r.longitude()), r.visitDate(), window);
    }
}
