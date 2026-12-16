package com.culitage.photo;

import com.culitage.security.AppUser;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 写真のアップロードの API。仕様は docs/api/openapi.yaml の uploads。 */
@RestController
class PhotoController {

    private final PhotoService service;

    PhotoController(PhotoService service) {
        this.service = service;
    }

    record StartRequest(String purpose, String contentType, Long sizeBytes) {
    }

    @PostMapping("/api/uploads")
    ResponseEntity<PhotoService.UploadTicket> start(@AuthenticationPrincipal AppUser me, @RequestBody StartRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.start(me.id(), body.purpose(), body.contentType(), body.sizeBytes()));
    }

    @PostMapping("/api/uploads/{photoId}/complete")
    PhotoService.Photo complete(@AuthenticationPrincipal AppUser me, @PathVariable UUID photoId) {
        return service.complete(me.id(), photoId);
    }
}
