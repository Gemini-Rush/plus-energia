package com.pluzenergia.visits.platform.iam.application.acl;

import com.pluzenergia.visits.platform.iam.domain.model.commands.SignUpCommand;
import com.pluzenergia.visits.platform.iam.domain.model.queries.GetUserByIdQuery;
import com.pluzenergia.visits.platform.iam.domain.model.valueobjects.Roles;
import com.pluzenergia.visits.platform.iam.domain.services.UserCommandService;
import com.pluzenergia.visits.platform.iam.domain.services.UserQueryService;
import com.pluzenergia.visits.platform.iam.infrastructure.authorization.sfs.model.UserDetailsImpl;
import com.pluzenergia.visits.platform.iam.interfaces.acl.IamContextFacade;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class IamContextFacadeImpl implements IamContextFacade {

    private final UserCommandService userCommandService;
    private final UserQueryService userQueryService;

    public IamContextFacadeImpl(UserCommandService userCommandService, UserQueryService userQueryService) {
        this.userCommandService = userCommandService;
        this.userQueryService = userQueryService;
    }

    @Override
    public Long createUser(String username, String password, String fullName, String role) {
        return userCommandService.handle(new SignUpCommand(username, password, fullName, Roles.fromShortName(role)))
                .map(user -> user.getId())
                .orElseThrow();
    }

    @Override
    public Optional<Long> currentUserId() {
        return currentPrincipal().map(UserDetailsImpl::getId);
    }

    @Override
    public Optional<String> currentUserRole() {
        return currentPrincipal().map(UserDetailsImpl::getRole);
    }

    @Override
    public Optional<String> fetchFullNameByUserId(Long userId) {
        return userQueryService.handle(new GetUserByIdQuery(userId)).map(user -> user.getFullName());
    }

    private Optional<UserDetailsImpl> currentPrincipal() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof UserDetailsImpl details)) return Optional.empty();
        return Optional.of(details);
    }
}
