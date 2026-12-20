package com.cartpool.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.password.*;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import static jakarta.servlet.DispatcherType.ERROR;

@Configuration
class SecurityConfig {
    @Bean
    JwtDecoder googleDecoder() {
        return NimbusJwtDecoder.withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs").build();
    }

    @Bean
    PasswordEncoder passwords() {
        return Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean
    UserDetailsService users(JdbcTemplate db) {
        // Authenticate by email but keep only the stable user ID as the principal name.
        return email -> db.query("SELECT user_id, password_hash FROM account WHERE email=? AND password_hash IS NOT NULL",
                (rs, i) -> User.withUsername(rs.getString(1)).password(rs.getString(2))
                        .roles("MEMBER").build(), AuthController.normalize(email))
                .stream().findFirst().orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
    }

    @Bean
    SecurityFilterChain api(HttpSecurity http) throws Exception {
        return http
                .requestCache(cache -> cache.disable())
                .csrf(csrf -> csrf.ignoringRequestMatchers("/api/quotes"))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/assets/**", "/market.svg", "/api/demo", "/api/auth/csrf", "/api/auth/google", "/api/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/google", "/api/auth/register", "/api/auth/login", "/api/quotes").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(errors -> errors.authenticationEntryPoint((req, res, e) -> res.setStatus(401)))
                .formLogin(login -> login.loginProcessingUrl("/api/auth/login")
                        .usernameParameter("email")
                        .successHandler((req, res, auth) -> res.setStatus(204))
                        .failureHandler((req, res, ex) -> res.setStatus(401)))
                .logout(logout -> logout.logoutUrl("/api/auth/logout")
                        .logoutSuccessHandler((req, res, auth) -> res.setStatus(204)))
                .build();
    }
}
