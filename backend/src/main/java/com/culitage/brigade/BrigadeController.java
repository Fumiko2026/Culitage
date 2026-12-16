package com.culitage.brigade;

import com.culitage.brigade.BrigadeViews.Brigade;
import com.culitage.brigade.BrigadeViews.BrigadeSummary;
import com.culitage.brigade.BrigadeViews.Member;
import com.culitage.security.AppUser;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 旅団と団員の API。仕様は docs/api/openapi.yaml の brigades。 */
@RestController
class BrigadeController {

    private final BrigadeService service;

    BrigadeController(BrigadeService service) {
        this.service = service;
    }

    record NameRequest(String name) {
    }

    record TopicRequest(Integer siteId) {
    }

    @PutMapping("/api/brigades/{brigadeId}/topic")
    BrigadeViews.Topic setTopic(@AuthenticationPrincipal AppUser me, @PathVariable UUID brigadeId,
            @RequestBody TopicRequest body) {
        return service.setTopic(brigadeId, me.id(), body.siteId());
    }

    @GetMapping("/api/brigades")
    List<BrigadeSummary> list(@AuthenticationPrincipal AppUser me) {
        return service.listFor(me.id());
    }

    @PostMapping("/api/brigades")
    ResponseEntity<Brigade> create(@AuthenticationPrincipal AppUser me, @RequestBody NameRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(me.id(), body.name()));
    }

    @GetMapping("/api/brigades/{brigadeId}")
    Brigade get(@AuthenticationPrincipal AppUser me, @PathVariable UUID brigadeId) {
        return service.get(brigadeId, me.id());
    }

    @PatchMapping("/api/brigades/{brigadeId}")
    Brigade rename(@AuthenticationPrincipal AppUser me, @PathVariable UUID brigadeId, @RequestBody NameRequest body) {
        return service.rename(brigadeId, me.id(), body.name());
    }

    @DeleteMapping("/api/brigades/{brigadeId}")
    ResponseEntity<Void> delete(@AuthenticationPrincipal AppUser me, @PathVariable UUID brigadeId) {
        service.delete(brigadeId, me.id());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/brigades/{brigadeId}/members")
    List<Member> members(@AuthenticationPrincipal AppUser me, @PathVariable UUID brigadeId) {
        return service.members(brigadeId, me.id());
    }

    @DeleteMapping("/api/brigades/{brigadeId}/members/{userId}")
    ResponseEntity<Void> kick(@AuthenticationPrincipal AppUser me, @PathVariable UUID brigadeId, @PathVariable UUID userId) {
        service.kick(brigadeId, me.id(), userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/brigades/{brigadeId}/leave")
    ResponseEntity<Void> leave(@AuthenticationPrincipal AppUser me, @PathVariable UUID brigadeId) {
        service.leave(brigadeId, me.id());
        return ResponseEntity.noContent().build();
    }
}
