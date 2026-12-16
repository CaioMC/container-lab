package io.github.caiomc.containerlab.adapters.container.web.controller;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.caiomc.containerlab.adapters.container.web.mapper.ContainerWebMapper;
import io.github.caiomc.containerlab.adapters.container.web.response.ContainerPanelResponse;
import io.github.caiomc.containerlab.core.container.domain.model.ContainerFile;
import io.github.caiomc.containerlab.core.container.usecase.GetContainerFileUseCase;
import io.github.caiomc.containerlab.core.container.usecase.ListContainersUseCase;

/** Painel de containers da conversa e download dos arquivos gerados. */
@RestController
@RequestMapping("/api")
public class ContainerController {

    private final ListContainersUseCase list;
    private final GetContainerFileUseCase file;

    private final ContainerWebMapper mapper;

    public ContainerController(
            ListContainersUseCase list,
            GetContainerFileUseCase file,
            ContainerWebMapper mapper
    ) {
        this.list = list;
        this.file = file;
        this.mapper = mapper;
    }

    @GetMapping("/conversations/{id}/containers")
    public ContainerPanelResponse containers(@PathVariable UUID id) {
        return this.mapper.toResponse(this.list.list(id));
    }

    @GetMapping("/files/{fileId}")
    public ResponseEntity<byte[]> download(@PathVariable String fileId) {
        ContainerFile found = this.file.get(fileId);

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(found.contentType()))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(found.filename(), StandardCharsets.UTF_8).build().toString()
                )
                .body(found.content());
    }
}
