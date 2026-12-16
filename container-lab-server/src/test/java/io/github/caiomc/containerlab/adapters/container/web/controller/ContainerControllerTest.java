package io.github.caiomc.containerlab.adapters.container.web.controller;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import io.github.caiomc.containerlab.adapters.container.web.handler.ContainerExceptionHandler;
import io.github.caiomc.containerlab.adapters.container.web.mapper.ContainerWebMapper;
import io.github.caiomc.containerlab.core.container.domain.exception.ContainerFileNotFoundException;
import io.github.caiomc.containerlab.core.container.domain.model.ContainerFile;
import io.github.caiomc.containerlab.core.container.domain.model.ContainerSession;
import io.github.caiomc.containerlab.core.container.domain.model.FileDelivery;
import io.github.caiomc.containerlab.core.container.usecase.GetContainerFileUseCase;
import io.github.caiomc.containerlab.core.container.usecase.ListContainersUseCase;
import io.github.caiomc.containerlab.core.container.usecase.result.ContainerPanel;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ContainerController.class)
@Import({ContainerWebMapper.class, ContainerExceptionHandler.class})
class ContainerControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");
    private static final UUID CONVERSATION = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ListContainersUseCase list;

    @MockitoBean
    private GetContainerFileUseCase file;

    @Test
    void painelMostraCicloDeVidaEPrecoDaSessao() throws Exception {
        ContainerSession session = ContainerSession.opened("cntr_a", CONVERSATION, "gpt-5.4-mini-openai-org-1", NOW, Duration.ofMinutes(20))
                .reused(NOW.plusSeconds(60), Duration.ofMinutes(20));

        when(this.list.list(CONVERSATION)).thenReturn(new ContainerPanel(List.of(session), Duration.ofMinutes(20), 0.03, true));

        this.mvc.perform(get("/api/conversations/{id}/containers", CONVERSATION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idleTimeoutSeconds").value(1200))
                .andExpect(jsonPath("$.sessionPriceUsd").value(0.03))
                .andExpect(jsonPath("$.containers[0].containerId").value("cntr_a"))
                .andExpect(jsonPath("$.containers[0].reuses").value(1))
                .andExpect(jsonPath("$.containers[0].expiresAt").value("2026-12-16T12:21:00Z"))
                .andExpect(jsonPath("$.containers[0].lostReason").doesNotExist());
    }

    @Test
    void baixaOArquivoComNomeETipo() throws Exception {
        when(this.file.get("cfile_1")).thenReturn(
                new ContainerFile("cfile_1", "cntr_a", CONVERSATION, "relatório.docx", "PK".getBytes(StandardCharsets.US_ASCII), FileDelivery.BASE64, 2.5, NOW)
        );

        this.mvc.perform(get("/api/files/cfile_1"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(content().bytes("PK".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    void arquivoInexistenteE404() throws Exception {
        when(this.file.get("cfile_x")).thenThrow(new ContainerFileNotFoundException("cfile_x"));

        this.mvc.perform(get("/api/files/cfile_x"))
                .andExpect(status().isNotFound());
    }
}
