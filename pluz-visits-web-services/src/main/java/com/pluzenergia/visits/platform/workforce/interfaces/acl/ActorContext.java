package com.pluzenergia.visits.platform.workforce.interfaces.acl;

/**
 * Who is calling the API: the user, its role and, depending on the role, the contractor it coordinates
 * or the technician profile it owns.
 */
public record ActorContext(Long userId, String role, Long contractorId, Long technicianId) {
    public boolean isContractor() { return "CONTRACTOR".equals(role); }
    public boolean isTechnician() { return "TECHNICIAN".equals(role); }
    public boolean isAssistant() { return "ASSISTANT".equals(role); }
}
