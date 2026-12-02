package com.pluzenergia.visits.platform.iam.interfaces.acl;

import java.util.Optional;

/** Anti-corruption layer exposed by IAM to other bounded contexts. */
public interface IamContextFacade {
    /** Creates a user and returns its id. */
    Long createUser(String username, String password, String fullName, String role);

    /** Returns the id of the authenticated user of the current request, if any. */
    Optional<Long> currentUserId();

    /** Returns the short role name (CONTRACTOR, TECHNICIAN, ASSISTANT) of the current user, if any. */
    Optional<String> currentUserRole();

    Optional<String> fetchFullNameByUserId(Long userId);
}
