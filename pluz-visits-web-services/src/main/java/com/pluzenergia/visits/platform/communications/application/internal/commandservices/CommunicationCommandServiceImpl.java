package com.pluzenergia.visits.platform.communications.application.internal.commandservices;

import com.pluzenergia.visits.platform.communications.application.internal.outboundservices.messaging.OutgoingWhatsApp;
import com.pluzenergia.visits.platform.communications.application.internal.outboundservices.messaging.WhatsAppGateway;
import com.pluzenergia.visits.platform.communications.domain.model.aggregates.ConversationMessage;
import com.pluzenergia.visits.platform.communications.domain.model.aggregates.CustomerNotification;
import com.pluzenergia.visits.platform.communications.domain.model.commands.NotifyCustomerCommand;
import com.pluzenergia.visits.platform.communications.domain.model.commands.RegisterCustomerReplyCommand;
import com.pluzenergia.visits.platform.communications.domain.model.commands.SendTechnicianMessageCommand;
import com.pluzenergia.visits.platform.communications.domain.model.valueobjects.MessageSender;
import com.pluzenergia.visits.platform.communications.domain.model.valueobjects.NotificationKind;
import com.pluzenergia.visits.platform.communications.domain.services.CommunicationCommandService;
import com.pluzenergia.visits.platform.communications.domain.services.MessageTemplates;
import com.pluzenergia.visits.platform.communications.infrastructure.persistence.jpa.repositories.ConversationMessageRepository;
import com.pluzenergia.visits.platform.communications.infrastructure.persistence.jpa.repositories.CustomerNotificationRepository;
import com.pluzenergia.visits.platform.scheduling.interfaces.acl.AppointmentSnapshot;
import com.pluzenergia.visits.platform.scheduling.interfaces.acl.SchedulingContextFacade;
import com.pluzenergia.visits.platform.shared.domain.exceptions.BusinessRuleViolationException;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ForbiddenOperationException;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ResourceNotFoundException;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.TechnicianSnapshot;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.WorkforceContextFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@Transactional
public class CommunicationCommandServiceImpl implements CommunicationCommandService {

    public static final String QUICK_CANNOT_FIND = "No encuentro la casa";
    public static final String QUICK_DELAYED = "Voy a demorar un poco más";
    private static final int DELAY_MINUTES = 10;

    private final CustomerNotificationRepository notificationRepository;
    private final ConversationMessageRepository messageRepository;
    private final SchedulingContextFacade schedulingContextFacade;
    private final WorkforceContextFacade workforceContextFacade;
    private final WhatsAppGateway whatsAppGateway;
    private final Clock clock;

    public CommunicationCommandServiceImpl(CustomerNotificationRepository notificationRepository,
                                           ConversationMessageRepository messageRepository,
                                           SchedulingContextFacade schedulingContextFacade,
                                           WorkforceContextFacade workforceContextFacade,
                                           WhatsAppGateway whatsAppGateway, Clock clock) {
        this.notificationRepository = notificationRepository;
        this.messageRepository = messageRepository;
        this.schedulingContextFacade = schedulingContextFacade;
        this.workforceContextFacade = workforceContextFacade;
        this.whatsAppGateway = whatsAppGateway;
        this.clock = clock;
    }

    @Override
    public CustomerNotification handle(NotifyCustomerCommand command) {
        var appointment = appointment(command.appointmentId());
        whatsAppGateway.send(new OutgoingWhatsApp(appointment.customerPhone(), command.body(), appointment.id(),
                command.kind().name(), OutgoingWhatsApp.ORIGIN_PLUZ, command.data()));
        return notificationRepository.save(new CustomerNotification(appointment.id(), appointment.contractorId(),
                appointment.attendeeName(), appointment.customerPhone(), command.kind(), command.body(), clock.instant()));
    }

    @Override
    public List<ConversationMessage> handle(SendTechnicianMessageCommand command) {
        var appointment = appointment(command.appointmentId());
        if (!command.technicianId().equals(appointment.technicianId()))
            throw new ForbiddenOperationException("Esta visita no está asignada a ti");
        if (!appointment.isChatOpen())
            throw new BusinessRuleViolationException(appointment.isClosed() ? "Chat cerrado"
                    : "El chat se abre cuando inicias la ruta hacia este cliente");
        var created = new ArrayList<ConversationMessage>();
        created.add(messageRepository.save(new ConversationMessage(appointment.id(), MessageSender.TECHNICIAN,
                command.text(), clock.instant())));
        whatsAppGateway.send(new OutgoingWhatsApp(appointment.customerPhone(), command.text(), appointment.id(),
                OutgoingWhatsApp.TECHNICIAN_CHAT, OutgoingWhatsApp.ORIGIN_TECHNICIAN, Map.of()));

        var technicianName = workforceContextFacade.fetchTechnician(command.technicianId())
                .map(TechnicianSnapshot::fullName).orElse("El técnico");
        var firstName = technicianName.split("\\s+")[0];
        String assistantText = null;
        if (QUICK_CANNOT_FIND.equalsIgnoreCase(command.text().trim())) {
            assistantText = MessageTemplates.technicianCannotFindHouse(firstName);
        } else if (QUICK_DELAYED.equalsIgnoreCase(command.text().trim())) {
            schedulingContextFacade.delayArrival(appointment.id(), DELAY_MINUTES);
            assistantText = MessageTemplates.technicianDelayed(firstName, DELAY_MINUTES);
        }
        if (assistantText != null) {
            created.add(messageRepository.save(new ConversationMessage(appointment.id(), MessageSender.ASSISTANT,
                    assistantText, clock.instant())));
            handle(new NotifyCustomerCommand(appointment.id(), NotificationKind.CHAT_RELAY, assistantText));
        }
        return created;
    }

    @Override
    public ConversationMessage handle(RegisterCustomerReplyCommand command) {
        var appointment = appointment(command.appointmentId());
        if (!appointment.isChatOpen()) throw new BusinessRuleViolationException("Chat cerrado");
        return messageRepository.save(new ConversationMessage(appointment.id(), MessageSender.CUSTOMER, command.text(), clock.instant()));
    }

    private AppointmentSnapshot appointment(Long id) {
        return schedulingContextFacade.fetchAppointment(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cita no encontrada: " + id));
    }
}
