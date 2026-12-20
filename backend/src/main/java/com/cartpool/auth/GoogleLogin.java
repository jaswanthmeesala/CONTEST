package com.cartpool.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth/google")
class GoogleLogin {
    private final JdbcTemplate db;
    private final JwtDecoder verifier;
    private final String clientId;

    GoogleLogin(JdbcTemplate db, JwtDecoder verifier,
                @Value("${cartpool.google.client-id:}") String clientId) {
        this.db = db;
        this.verifier = verifier;
        this.clientId = clientId.strip();
    }

    record Credential(@NotBlank @Size(max=8192) String credential) {
        @Override public String toString() { return "Google credential [redacted]"; }
    }

    @GetMapping
    Map<String,String> config(HttpServletRequest request) {
        if (clientId.isEmpty()) return Map.of();
        String nonce = UUID.randomUUID().toString();
        request.getSession().setAttribute("google.nonce",nonce);
        return Map.of("clientId",clientId,"nonce",nonce);
    }

    @PostMapping({"","/link"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void login(@RequestBody @Valid Credential input, HttpServletRequest request,
               HttpServletResponse response, Principal actor) {
        if ((actor != null) != request.getServletPath().endsWith("/link")) throw new IllegalStateException();
        var session = request.getSession();
        String nonce = (String)session.getAttribute("google.nonce");
        if (nonce == null || clientId.isEmpty()) throw new IllegalArgumentException();
        Jwt jwt;
        try {
            jwt = verifier.decode(input.credential());
        } catch (JwtException e) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY);
        }
        String email = jwt.getClaimAsString("email");
        String subject = jwt.getSubject();
        if (!"https://accounts.google.com".equals(jwt.getClaimAsString("iss"))
                || jwt.getAudience() == null || !jwt.getAudience().contains(clientId)
                || (jwt.hasClaim("azp") && !clientId.equals(jwt.getClaimAsString("azp")))
                || jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(java.time.Instant.now())
                || !nonce.equals(jwt.getClaimAsString("nonce"))
                || !Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified"))
                || email == null || email.isBlank() || email.length()>254
                || subject == null || subject.isBlank() || subject.length()>255)
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY);

        email = AuthController.normalize(email);
        // Linking requires proof of both logins. Never merge on an email match alone.
        if (actor != null) {
            if (db.update("""
                    UPDATE account SET google_subject=? WHERE user_id=? AND email=?
                    AND (google_subject IS NULL OR google_subject=?)
                    """,subject, UUID.fromString(actor.getName()),email,subject) != 1)
                throw new IllegalStateException();
            session.removeAttribute("google.nonce");
            return;
        }
        var ids = db.queryForList("SELECT user_id FROM account WHERE google_subject=?", UUID.class, subject);
        UUID user;
        if (ids.isEmpty()) {
            String name = jwt.getClaimAsString("name");
            if (name == null || name.isBlank()) name = "Member";
            user = db.queryForObject("""
                    WITH created AS (
                        INSERT INTO app_user(display_name) VALUES (left(?,80)) RETURNING id
                    )
                    INSERT INTO account(user_id,email,google_subject) SELECT id,?,? FROM created RETURNING user_id
                    """,UUID.class,name.strip(),email,subject);
        } else user = ids.getFirst();

        session.invalidate();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                user.toString(),null,List.of(new SimpleGrantedAuthority("ROLE_MEMBER"))));
        SecurityContextHolder.setContext(context);
        new HttpSessionSecurityContextRepository().saveContext(context,request,response);
    }
}
