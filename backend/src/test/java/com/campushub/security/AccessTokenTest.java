package com.campushub.security;

import com.campushub.config.JwtConfiguration;
import com.campushub.config.JwtProperties;
import com.campushub.user.enums.AuthStatus;
import com.campushub.user.enums.UserRole;
import com.campushub.user.service.AccessTokenService;
import com.campushub.user.service.impl.AccessTokenServiceImpl;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 访问令牌单元测试：验证签发-解析的身份还原，以及过期、篡改、缺密钥的失败行为。
 *
 * <p>纯单元测试，直接构造 {@link JwtProperties}，不加载 Spring 上下文、不依赖数据库。
 */
class AccessTokenTest {

    /** 32 字节（256 位）密钥，满足 HS256 长度要求。 */
    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    private final JwtConfiguration configuration = new JwtConfiguration();
    private JwtProperties properties() {
        var properties = new JwtProperties();
        properties.setSecret(SECRET);
        return properties;
    }
    private JwtDecoder decoder() {
        return configuration.jwtDecoder(configuration.jwtSigningKey(properties()));
    }
    private AccessTokenService issuer() {
        return new AccessTokenServiceImpl(configuration.jwtEncoder(
                configuration.jwtSigningKey(properties())), properties());
    }

    @Test
    void generateThenParse_restoresIdentity() {

        String token = issuer().generateToken(42L, UserRole.ADMIN, AuthStatus.APPROVED, "session");
        var context = decoder().decode(token);

        assertThat(context.getSubject()).isEqualTo("42");
        assertThat(context.getClaimAsString("sid")).isEqualTo("session");
        assertThat(context.getClaimAsString("role")).isEqualTo("ADMIN");
        assertThat(context.getClaimAsString("authStatus")).isEqualTo("APPROVED");
    }

    @Test
    void expiredToken_failsToParse() {
        // 使用已经到期的时间范围验证过期拒绝。
        var key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        var claims = JwtClaimsSet.builder().subject("1")
                .issuedAt(Instant.now().minusSeconds(120)).expiresAt(Instant.now().minusSeconds(60)).build();
        String expired = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();

        assertThatThrownBy(() -> decoder().decode(expired)).isInstanceOf(JwtException.class);
    }

    @Test
    void tamperedToken_failsToParse() {
        String token = issuer().generateToken(1L, UserRole.USER, AuthStatus.APPROVED, "session");

        // 改动签名段使验签失败
        String tampered = token + "tampered";

        assertThatThrownBy(() -> decoder().decode(tampered)).isInstanceOf(JwtException.class);
    }

    @Test
    void blankSecret_failsFast() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("  ");

        assertThatThrownBy(() -> configuration.jwtSigningKey(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("jwt.secret");
    }
}
