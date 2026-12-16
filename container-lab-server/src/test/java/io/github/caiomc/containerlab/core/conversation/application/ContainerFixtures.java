package io.github.caiomc.containerlab.core.conversation.application;

import java.time.Instant;
import java.util.List;

import io.github.caiomc.containerlab.core.conversation.port.model.ModelListener;
import io.github.caiomc.containerlab.core.conversation.port.model.dto.GeneratedFile;
import io.github.caiomc.containerlab.core.conversation.port.model.dto.ModelResult;
import io.github.caiomc.containerlab.core.conversation.port.model.dto.ModelUsage;

/**
 * Roteiros de stream parecidos com o que o proxy devolve (docs/sonda).
 */
final class ContainerFixtures {

    static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");
    static final String ORG_1 = "gpt-5.4-mini-openai-org-1";
    static final String ORG_2 = "gpt-5.4-mini-openai-org-2";

    private ContainerFixtures() {
    }

    static void codeRun(
            ModelListener listener,
            String containerId,
            String deployment
    ) {
        listener.onContainer(containerId, deployment);
        listener.onCodeStarted("ci_1");

        for (String piece : "from reportlab.pdfgen import canvas\nc = canvas.Canvas('/mnt/data/vendas.pdf')\nc.save()\n".split("(?<=\\G.{4})")) {
            listener.onCodeDelta("ci_1", piece);
        }

        listener.onCodeDone("ci_1", "codigo");
        listener.onCodeRunning("ci_1");
        listener.onCodeCompleted("ci_1", "completed", List.of("ok\n"));
        listener.onTextDelta("Pronto");
    }

    static ModelResult pdf(
            String containerId,
            String deployment
    ) {
        return new ModelResult(
                "Pronto: [vendas.pdf](sandbox:/mnt/data/vendas.pdf)",
                List.of(
                        new GeneratedFile(containerId, "cfile_1", "vendas.pdf"),
                        new GeneratedFile(containerId, "cfile_1", "vendas.pdf")
                ),
                new ModelUsage(2_500, 1_200),
                containerId,
                deployment
        );
    }
}
