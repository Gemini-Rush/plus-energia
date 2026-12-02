package com.pluzenergia.visits.platform.iam.application.internal.commandservices;

import com.pluzenergia.visits.platform.iam.application.internal.outboundservices.hashing.HashingService;
import com.pluzenergia.visits.platform.iam.application.internal.outboundservices.tokens.TokenService;
import com.pluzenergia.visits.platform.iam.domain.model.aggregates.User;
import com.pluzenergia.visits.platform.iam.domain.model.commands.SignInCommand;
import com.pluzenergia.visits.platform.iam.domain.model.commands.SignUpCommand;
import com.pluzenergia.visits.platform.iam.domain.services.UserCommandService;
import com.pluzenergia.visits.platform.iam.infrastructure.persistence.jpa.repositories.UserRepository;
import com.pluzenergia.visits.platform.shared.domain.exceptions.BusinessRuleViolationException;
import com.pluzenergia.visits.platform.iam.domain.model.valueobjects.AuthenticatedUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class UserCommandServiceImpl implements UserCommandService {

    private final UserRepository userRepository;
    private final HashingService hashingService;
    private final TokenService tokenService;

    public UserCommandServiceImpl(UserRepository userRepository, HashingService hashingService, TokenService tokenService) {
        this.userRepository = userRepository;
        this.hashingService = hashingService;
        this.tokenService = tokenService;
    }

    @Override
    @Transactional
    public Optional<User> handle(SignUpCommand command) {
        var username = command.username().trim().toLowerCase();
        if (userRepository.existsByUsername(username))
            throw new BusinessRuleViolationException("El usuario ya existe: " + username);
        var user = new User(username, hashingService.encode(command.password()), command.fullName(), command.role());
        return Optional.of(userRepository.save(user));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AuthenticatedUser> handle(SignInCommand command) {
        if (command.username() == null || command.password() == null) return Optional.empty();
        return userRepository.findByUsername(command.username().trim().toLowerCase())
                .filter(user -> hashingService.matches(command.password(), user.getPassword()))
                .map(user -> new AuthenticatedUser(user, tokenService.generateToken(user.getUsername(), user.getRole().name())));
    }
}
