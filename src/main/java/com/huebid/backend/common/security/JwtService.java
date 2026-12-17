package com.huebid.backend.common.security;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private static final long REMEMBER_LOGIN_DAYS = 7;

    private final JwtEncoder jwtEncoder;
    private final JwtProperties jwtProperties;

    public JwtService(
            JwtEncoder jwtEncoder,
            JwtProperties jwtProperties
    ) {
        this.jwtEncoder = jwtEncoder;
        this.jwtProperties = jwtProperties;
    }

    /** Standard access token, using the configured short lifetime. */
    public String generateAccessToken(
            Long userId,
            String username,
            List<String> roles
    ) {
        Instant now = Instant.now();
        return generateAccessToken(userId, username, roles, 0, now,
                now.plus(jwtProperties.accessTokenMinutes(), ChronoUnit.MINUTES));
    }

    /** Persistent login token. The server-side JWT itself expires after seven days. */
    public String generateRememberedAccessToken(
            Long userId,
            String username,
            List<String> roles
    ) {
        Instant now = Instant.now();
        return generateAccessToken(userId, username, roles, 0, now,
                now.plus(REMEMBER_LOGIN_DAYS, ChronoUnit.DAYS));
    }

    public String generateAccessToken(Long userId,String username,List<String> roles,int version){
        Instant now=Instant.now();
        return generateAccessToken(userId,username,roles,version,now,
                now.plus(jwtProperties.accessTokenMinutes(),ChronoUnit.MINUTES));
    }

    public String generateRememberedAccessToken(Long userId,String username,List<String> roles,int version){
        Instant now=Instant.now();
        return generateAccessToken(userId,username,roles,version,now,
                now.plus(REMEMBER_LOGIN_DAYS,ChronoUnit.DAYS));
    }

    private String generateAccessToken(
            Long userId,
            String username,
            List<String> roles,
            int version,
            Instant now,
            Instant expiresAt
    ) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("huebid-backend")
                .issuedAt(now)
                .expiresAt(expiresAt)
                .subject(String.valueOf(userId))
                .claim("username", username)
                .claim("roles", roles)
                .claim("credentialVersion", version)
                .build();

        JwsHeader header = JwsHeader
                .with(MacAlgorithm.HS256)
                .type("JWT")
                .build();

        return jwtEncoder
                .encode(
                        JwtEncoderParameters.from(
                                header,
                                claims
                        )
                )
                .getTokenValue();
    }
}
