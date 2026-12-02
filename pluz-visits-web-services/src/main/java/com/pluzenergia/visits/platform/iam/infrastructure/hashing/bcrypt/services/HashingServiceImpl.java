package com.pluzenergia.visits.platform.iam.infrastructure.hashing.bcrypt.services;

import com.pluzenergia.visits.platform.iam.infrastructure.hashing.bcrypt.BCryptHashingService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class HashingServiceImpl implements BCryptHashingService {
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @Override
    public String encode(CharSequence rawPassword) { return encoder.encode(rawPassword); }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) { return encoder.matches(rawPassword, encodedPassword); }
}
