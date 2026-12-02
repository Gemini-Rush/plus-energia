package com.pluzenergia.visits.platform.iam.interfaces.rest.transform;

import com.pluzenergia.visits.platform.iam.domain.model.valueobjects.AuthenticatedUser;
import com.pluzenergia.visits.platform.iam.interfaces.rest.resources.AuthenticatedUserResource;

public class AuthenticatedUserResourceFromEntityAssembler {
    public static AuthenticatedUserResource toResourceFromEntity(AuthenticatedUser authenticated) {
        var user = authenticated.user();
        return new AuthenticatedUserResource(user.getId(), user.getUsername(), user.getFullName(),
                user.getRole().shortName(), authenticated.token());
    }
}
