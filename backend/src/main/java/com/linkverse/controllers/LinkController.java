package com.linkverse.controllers;

import com.google.zxing.*;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import com.linkverse.dto.Api.*;
import com.linkverse.services.LinkService;

import io.swagger.v3.oas.annotations.Operation;

import jakarta.validation.Valid;

import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.io.ByteArrayOutputStream;
import java.util.*;

@RestController
@RequestMapping("/api/links")
public class LinkController {
    private final LinkService links;

    public LinkController(LinkService links) {
        this.links = links;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Envelope<LinkView> create(
            @AuthenticationPrincipal UUID owner, @Valid @RequestBody LinkInput input) {
        return Envelope.of(links.create(owner, input));
    }

    @GetMapping
    public Envelope<PageView<LinkView>> list(
            @AuthenticationPrincipal UUID owner,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String tag,
            @RequestParam(defaultValue = "all") String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Envelope.of(links.list(owner, search, category, tag, status, page, size));
    }

    @GetMapping("/{id}")
    public Envelope<LinkView> get(@AuthenticationPrincipal UUID owner, @PathVariable UUID id) {
        return Envelope.of(links.get(owner, id));
    }

    @PutMapping("/{id}")
    @Operation(
            summary =
                    "Replace mutable link fields; null password removes protection; consumption cannot be reset")
    public Envelope<LinkView> update(
            @AuthenticationPrincipal UUID owner,
            @PathVariable UUID id,
            @Valid @RequestBody LinkInput input) {
        return Envelope.of(links.update(owner, id, input));
    }

    @DeleteMapping("/{id}")
    public Envelope<Map<String, Boolean>> delete(
            @AuthenticationPrincipal UUID owner, @PathVariable UUID id) {
        links.delete(owner, id);
        return Envelope.of(Map.of("deleted", true));
    }

    @GetMapping(value = "/{id}/qr", produces = MediaType.IMAGE_PNG_VALUE)
    @Operation(summary = "Download a 320px QR PNG containing the short URL")
    public byte[] qr(@AuthenticationPrincipal UUID owner, @PathVariable UUID id) throws Exception {
        String url = links.get(owner, id).shortUrl();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(
                new QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, 320, 320), "PNG", out);
        return out.toByteArray();
    }
}
