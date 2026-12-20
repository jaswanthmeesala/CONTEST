package com.cartpool.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
class AuthController {
    private final JdbcTemplate db;
    private final PasswordEncoder passwords;

    AuthController(JdbcTemplate db, PasswordEncoder passwords) {
        this.db = db;
        this.passwords = passwords;
    }

    record Registration(@NotBlank @Size(max=80) String displayName,
                        @NotBlank @Email @Size(max=254) String email,
                        @NotBlank @Size(min=12, max=128) String password) {
        @Override public String toString() { return "Registration[redacted]"; }
    }
    record Profile(UUID id, String displayName, String email) {}
    record Token(String token, String headerName) {}

    static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    @GetMapping("/csrf")
    Token csrf(CsrfToken token) {
        return new Token(token.getToken(), token.getHeaderName());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    void register(@Valid @RequestBody Registration request) {
        // One statement makes both inserts atomic, even on duplicate email.
        db.update("""
                WITH created AS (
                    INSERT INTO app_user(display_name) VALUES (?) RETURNING id
                )
                INSERT INTO account(user_id,email,password_hash) SELECT id,?,? FROM created
                """, request.displayName().strip(), normalize(request.email()), passwords.encode(request.password()));
    }

    @GetMapping("/me")
    Profile me(Principal principal) {
        return db.queryForObject("""
                SELECT u.id, u.display_name, a.email FROM app_user u JOIN account a ON a.user_id=u.id WHERE u.id=?
                """, (rs, i) -> new Profile(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3)),
                UUID.fromString(principal.getName()));
    }
}
