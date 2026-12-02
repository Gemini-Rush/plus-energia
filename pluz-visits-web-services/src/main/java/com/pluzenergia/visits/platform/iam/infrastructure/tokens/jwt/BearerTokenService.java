package com.pluzenergia.visits.platform.iam.infrastructure.tokens.jwt;

import com.pluzenergia.visits.platform.iam.application.internal.outboundservices.tokens.TokenService;
import jakarta.servlet.http.HttpServletRequest;

public interface BearerTokenService extends TokenService {
    String getBearerTokenFrom(HttpServletRequest request);
}
