package com.pluzenergia.visits.platform.iam.application.internal.outboundservices.tokens;

public interface TokenService {
    String generateToken(String username, String role);
    String getUsernameFromToken(String token);
    boolean validateToken(String token);
}
