package com.pluzenergia.visits.platform.iam.domain.model.commands;

import com.pluzenergia.visits.platform.iam.domain.model.valueobjects.Roles;

public record SignUpCommand(String username, String password, String fullName, Roles role) { }
