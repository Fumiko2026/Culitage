package com.culitage.invite;

import com.culitage.security.AppUser;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** 招待リンクの API。仕様は docs/api/openapi.yaml の invites。 */
@RestController
class InviteController {

    private final InviteService service;

    InviteController(InviteService service) {
        this.service = service;
    }

    @GetMapping("/api/brigades/{brigadeId}/invites")
    List<InviteService.Invite> list(@AuthenticationPrincipal AppUser me, @PathVariable UUID brigadeId) {
        return service.listActive(brigadeId, me.id());
    }

    @PostMapping("/api/brigades/{brigadeId}/invites")
    ResponseEntity<InviteService.Invite> create(@AuthenticationPrincipal AppUser me, @PathVariable UUID brigadeId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(brigadeId, me.id()));
    }

    @PostMapping("/api/brigades/{brigadeId}/invites/{inviteId}/revoke")
    ResponseEntity<Void> revoke(@AuthenticationPrincipal AppUser me, @PathVariable UUID brigadeId,
            @PathVariable UUID inviteId) {
        service.revoke(brigadeId, inviteId, me.id());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/invites/{inviteId}")
    InviteService.InvitePreview preview(@AuthenticationPrincipal AppUser me, @PathVariable UUID inviteId) {
        return service.preview(inviteId, me.id());
    }

    @PostMapping("/api/invites/{inviteId}/accept")
    com.culitage.brigade.BrigadeViews.BrigadeSummary accept(@AuthenticationPrincipal AppUser me, @PathVariable UUID inviteId) {
        return service.accept(inviteId, me.id());
    }
}
