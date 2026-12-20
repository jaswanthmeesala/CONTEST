package com.cartpool.community;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/communities")
class CommunityController {
    private final JdbcTemplate db;

    CommunityController(JdbcTemplate db) {
        this.db = db;
    }

    record Community(UUID id, String name, boolean owner) {}
    record Create(@NotBlank @Size(max=100) String name) {}
    record Invite(@NotNull @Pattern(regexp="[0-9a-f]{64}") String code) {
        @Override public String toString() { return "Invite[redacted]"; }
    }

    record Member(String name, boolean owner, boolean me) {}

    @GetMapping("/{id}/members")
    List<Member> members(Principal actor, @PathVariable UUID id) {
        var result = db.query("""
                SELECT u.display_name, m.is_owner, m.user_id=viewer.user_id
                FROM community_member viewer
                JOIN community_member m ON m.community_id=viewer.community_id
                JOIN app_user u ON u.id=m.user_id
                WHERE viewer.community_id=? AND viewer.user_id=?
                ORDER BY m.is_owner DESC, lower(u.display_name), u.id
                """, (rs,i) -> new Member(rs.getString(1),rs.getBoolean(2),rs.getBoolean(3)),
                id, UUID.fromString(actor.getName()));
        if (result.isEmpty()) throw new NoSuchElementException();
        return result;
    }

    @GetMapping
    List<Community> list(Principal actor) {
        return db.query("""
                SELECT c.id, c.name, m.is_owner FROM community c
                JOIN community_member m ON m.community_id=c.id
                WHERE m.user_id=? ORDER BY c.name,c.id
                """, (rs, i) -> new Community(rs.getObject(1, UUID.class), rs.getString(2), rs.getBoolean(3)),
                UUID.fromString(actor.getName()));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Community create(Principal actor, @RequestBody @Valid Create input) {
        String name = input.name().strip();
        UUID id = db.queryForObject("INSERT INTO community(name) VALUES (?) RETURNING id", UUID.class, name);
        db.update("INSERT INTO community_member(community_id,user_id,is_owner) VALUES (?,?,true)",
                id, UUID.fromString(actor.getName()));
        return new Community(id, name, true);
    }

    @PostMapping("/{id}/invites")
    @ResponseStatus(HttpStatus.CREATED)
    Invite invite(Principal actor, @PathVariable UUID id) {
        byte[] bytes = new byte[32];
        new java.security.SecureRandom().nextBytes(bytes);
        String code = HexFormat.of().formatHex(bytes);
        int created = db.update("""
                INSERT INTO community_invite(token_hash,community_id)
                SELECT sha256(convert_to(?, 'UTF8')),community_id FROM community_member
                WHERE community_id=? AND user_id=? AND is_owner
                """, code, id, UUID.fromString(actor.getName()));
        if (created == 0) throw new NoSuchElementException();
        return new Invite(code);
    }

    @PostMapping("/join")
    @Transactional
    public Community join(Principal actor, @RequestBody @Valid Invite input) {
        // Atomic redemption. A duplicate membership rolls back the deletion.
        UUID id = db.query("""
                DELETE FROM community_invite WHERE token_hash=sha256(convert_to(?, 'UTF8'))
                AND expires_at > clock_timestamp() RETURNING community_id
                """, (rs, n) -> rs.getObject(1, UUID.class), input.code()).stream().findFirst().orElseThrow();
        db.update("INSERT INTO community_member(community_id,user_id) VALUES (?,?)",
                id, UUID.fromString(actor.getName()));
        return new Community(id, db.queryForObject("SELECT name FROM community WHERE id=?", String.class, id), false);
    }
}
