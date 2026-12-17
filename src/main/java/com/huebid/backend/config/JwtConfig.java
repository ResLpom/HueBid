package com.huebid.backend.config;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.huebid.backend.common.security.JwtProperties;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import com.huebid.backend.account.repository.NguoiDungRepository;
import com.huebid.backend.account.entity.TrangThaiTaiKhoan;

@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfig {

    @Bean
    public SecretKey jwtSecretKey(JwtProperties properties) {

        byte[] secretBytes =
                properties.secret().getBytes(StandardCharsets.UTF_8);

        if (secretBytes.length < 32) {
            throw new IllegalStateException(
                    "JWT secret phải có ít nhất 32 bytes cho HS256"
            );
        }

        return new SecretKeySpec(
                secretBytes,
                "HmacSHA256"
        );
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey secretKey) {

        return NimbusJwtEncoder
                .withSecretKey(secretKey)
                .algorithm(MacAlgorithm.HS256)
                .build();
    }

    @Bean
    public JwtDecoder jwtDecoder(SecretKey secretKey,NguoiDungRepository users) {
        NimbusJwtDecoder decoder=NimbusJwtDecoder.withSecretKey(secretKey)
                .macAlgorithm(MacAlgorithm.HS256).build();
        var versionValidator=(org.springframework.security.oauth2.core.OAuth2TokenValidator<org.springframework.security.oauth2.jwt.Jwt>) token -> {
            try {
                Long uid=Long.valueOf(token.getSubject());
                var user=users.findById(uid).orElse(null);
                if(user==null||user.getTrangThaiTaiKhoan()==TrangThaiTaiKhoan.LOCKED
                        || user.getTrangThaiTaiKhoan()==TrangThaiTaiKhoan.UNVERIFIED)
                    return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token","Account unavailable",null));
                Number tokenVersion=token.getClaim("credentialVersion");
                int version=tokenVersion==null?0:tokenVersion.intValue();
                if(version!=user.getPhienBanMatKhau())
                    return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token","Session revoked after password change",null));
                return OAuth2TokenValidatorResult.success();
            }catch(Exception error){
                return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token","Unable to validate user session",null));
            }
        };
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer("huebid-backend"),versionValidator));
        return decoder;
    }
}