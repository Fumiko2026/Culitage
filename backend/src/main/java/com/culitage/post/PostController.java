package com.culitage.post;

import com.culitage.security.AppUser;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** ごはん投稿の API。仕様は docs/api/openapi.yaml の posts。 */
@RestController
class PostController {

    private final PostService service;

    PostController(PostService service) {
        this.service = service;
    }

    @GetMapping("/api/brigades/{brigadeId}/posts")
    PostService.PostPage list(@AuthenticationPrincipal AppUser me, @PathVariable UUID brigadeId,
            @RequestParam(required = false) Integer siteId, @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) UUID before) {
        return service.list(brigadeId, me.id(), siteId, limit, before);
    }

    @PostMapping("/api/brigades/{brigadeId}/posts")
    ResponseEntity<PostService.CreatedPost> create(@AuthenticationPrincipal AppUser me, @PathVariable UUID brigadeId,
            @RequestBody JsonNode body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(brigadeId, me.id(), body));
    }

    @GetMapping("/api/posts/{postId}")
    PostService.Post get(@AuthenticationPrincipal AppUser me, @PathVariable UUID postId) {
        return service.get(postId, me.id());
    }

    @PatchMapping("/api/posts/{postId}")
    PostService.Post update(@AuthenticationPrincipal AppUser me, @PathVariable UUID postId, @RequestBody JsonNode body) {
        return service.update(postId, me.id(), body);
    }

    @DeleteMapping("/api/posts/{postId}")
    ResponseEntity<Void> delete(@AuthenticationPrincipal AppUser me, @PathVariable UUID postId) {
        service.delete(postId, me.id());
        return ResponseEntity.noContent().build();
    }
}
