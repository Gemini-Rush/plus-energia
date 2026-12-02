package com.pluzenergia.visits.platform.iam.infrastructure.tokens.jwt.services;

import com.pluzenergia.visits.platform.iam.infrastructure.tokens.jwt.BearerTokenService;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;

/** Issues and validates HS256 JSON Web Tokens. */
@Service
public class TokenServiceImpl implements BearerTokenService {

    private static final String AUTHORIZATION_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private final SecretKey key;
    private final int expirationDays;

    public TokenServiceImpl(@Value("${authorization.jwt.secret}") String secret,
                            @Value("${authorization.jwt.expiration.days}") int expirationDays) {
        this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
        this.expirationDays = expirationDays;
    }

    @Override
    public String generateToken(String username, String role) {
        var now = new Date();
        var expiration = new Date(now.getTime() + expirationDays * 24L * 60 * 60 * 1000);
        return Jwts.builder().subject(username).claim("role", role).issuedAt(now).expiration(expiration)
                .signWith(key).compact();
    }

    @Override
    public String getUsernameFromToken(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload().getSubject();
    }

    @Override
    public boolean validateToken(String token) {
        try {
            Jwts.parser().verifyWith(key).build().parseSignedClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    @Override
    public String getBearerTokenFrom(HttpServletRequest request) {
        var header = request.getHeader(AUTHORIZATION_HEADER);
        if (header != null && header.startsWith(BEARER_PREFIX)) return header.substring(BEARER_PREFIX.length());
        return null;
    }
}
