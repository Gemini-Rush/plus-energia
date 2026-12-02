package com.pluzenergia.visits.platform.iam.domain.services;

import com.pluzenergia.visits.platform.iam.domain.model.aggregates.User;
import com.pluzenergia.visits.platform.iam.domain.model.commands.SignInCommand;
import com.pluzenergia.visits.platform.iam.domain.model.commands.SignUpCommand;
import com.pluzenergia.visits.platform.iam.domain.model.valueobjects.AuthenticatedUser;

import java.util.Optional;

public interface UserCommandService {
    Optional<User> handle(SignUpCommand command);
    Optional<AuthenticatedUser> handle(SignInCommand command);
}
