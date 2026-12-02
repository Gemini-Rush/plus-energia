package com.pluzenergia.visits.platform.iam.interfaces.rest;

import com.pluzenergia.visits.platform.iam.domain.model.commands.SignInCommand;
import com.pluzenergia.visits.platform.iam.domain.services.UserCommandService;
import com.pluzenergia.visits.platform.iam.interfaces.rest.resources.AuthenticatedUserResource;
import com.pluzenergia.visits.platform.iam.interfaces.rest.resources.SignInResource;
import com.pluzenergia.visits.platform.iam.interfaces.rest.transform.AuthenticatedUserResourceFromEntityAssembler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequestMapping(value = "/api/v1/authentication", produces = APPLICATION_JSON_VALUE)
@Tag(name = "Authentication", description = "Inicio de sesión de coordinadores, técnicos y del asistente")
public class AuthenticationController {

    private final UserCommandService userCommandService;

    public AuthenticationController(UserCommandService userCommandService) { this.userCommandService = userCommandService; }

    @Operation(summary = "Sign in and get a bearer token")
    @PostMapping("/sign-in")
    public ResponseEntity<AuthenticatedUserResource> signIn(@Valid @RequestBody SignInResource resource) {
        return userCommandService.handle(new SignInCommand(resource.username(), resource.password()))
                .map(AuthenticatedUserResourceFromEntityAssembler::toResourceFromEntity)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario o contraseña incorrectos"));
    }
}
