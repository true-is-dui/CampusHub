package com.campushub.config;

import com.campushub.security.CurrentUserContext;
import com.campushub.security.SecurityErrorHandler;
import com.campushub.user.enums.AuthStatus;
import com.campushub.user.enums.UserRole;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.util.StringUtils;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SessionProperties.class)
public class SecurityConfig {
    private static final PathPatternRequestMatcher.Builder PATHS = PathPatternRequestMatcher.withDefaults();
    private static final RequestMatcher AUTH = PATHS.matcher("/auth/**");
    private static final RequestMatcher PUBLIC = new OrRequestMatcher(
            AUTH, PATHS.matcher("/v3/api-docs/**"), PATHS.matcher("/v3/api-docs.yaml"),
            PATHS.matcher("/error"),
            PATHS.matcher(HttpMethod.GET, "/users/*/avatar"),
            PATHS.matcher(HttpMethod.GET, "/pickup-requests"),
            PATHS.matcher(HttpMethod.GET, "/pickup-requests/*"),
            PATHS.matcher(HttpMethod.GET, "/users/*/profile"),
            PATHS.matcher(HttpMethod.GET, "/users/*/rating-summary"),
            PATHS.matcher(HttpMethod.GET, "/users/*/evaluations"));

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtDecoder decoder, ObjectMapper mapper,
                                            CookieCsrfTokenRepository csrf) throws Exception {
        var errors = new SecurityErrorHandler(mapper);
        var bearer = new DefaultBearerTokenResolver();
        http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .logout(logout -> logout.disable())
                .csrf(config -> config.csrfTokenRepository(csrf).csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
                        .requireCsrfProtectionMatcher(request -> AUTH.matches(request)
                                && CsrfFilter.DEFAULT_CSRF_MATCHER.matches(request)))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(PUBLIC).permitAll()
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(config -> config.authenticationEntryPoint(errors).accessDeniedHandler(errors))
                .oauth2ResourceServer(resource -> resource
                        .bearerTokenResolver(request -> PUBLIC.matches(request) ? null : bearer.resolve(request))
                        .authenticationEntryPoint(errors).accessDeniedHandler(errors)
                        .jwt(jwt -> jwt.decoder(decoder).jwtAuthenticationConverter(token -> {
                            try {
                                long id = Long.parseLong(token.getSubject());
                                if (id <= 0) throw new IllegalArgumentException("Invalid subject");
                                var role = UserRole.valueOf(token.getClaimAsString("role"));
                                var status = AuthStatus.valueOf(token.getClaimAsString("authStatus"));
                                var user = new CurrentUserContext(id, role, status, token.getClaimAsString("sid"));
                                return UsernamePasswordAuthenticationToken.authenticated(user, null,
                                        List.of(new SimpleGrantedAuthority("ROLE_" + role.name())));
                            } catch (IllegalArgumentException | NullPointerException exception) {
                                throw new BadCredentialsException("Invalid token identity", exception);
                            }
                        })));
        return http.build();
    }

    @Bean
    CookieCsrfTokenRepository csrfTokenRepository(SessionProperties sessions) {
        var csrf = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrf.setCookiePath("/");
        csrf.setCookieCustomizer(cookie -> cookie.secure(sessions.isCookieSecure()).sameSite("Strict"));
        return csrf;
    }

    private static final class SpaCsrfTokenRequestHandler implements CsrfTokenRequestHandler {
        private final CsrfTokenRequestHandler plain = new CsrfTokenRequestAttributeHandler();
        private final CsrfTokenRequestHandler xor = new XorCsrfTokenRequestAttributeHandler();

        @Override
        public void handle(HttpServletRequest request, HttpServletResponse response,
                           Supplier<CsrfToken> token) {
            xor.handle(request, response, token);
        }

        @Override
        public String resolveCsrfTokenValue(HttpServletRequest request,
                                            CsrfToken token) {
            return (StringUtils.hasText(request.getHeader(token.getHeaderName())) ? plain : xor)
                    .resolveCsrfTokenValue(request, token);
        }
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
