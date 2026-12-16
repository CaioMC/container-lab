package io.github.caiomc.containerlab.core.conversation.domain.policy;

import java.util.Map;

/**
 * O modelo cita os arquivos como {@code sandbox:/mnt/data/nome.pdf}, um caminho que só existe no
 * container. Troca cada um pelo link de download do servidor.
 */
public final class SandboxLinks {

    private static final String PREFIX = "sandbox:/mnt/data/";

    private SandboxLinks() {
    }

    /**
     * @param links nome do arquivo → URL de download
     */
    public static String rewrite(
            String text,
            Map<String, String> links
    ) {
        String result = text;

        for (Map.Entry<String, String> link : links.entrySet()) {
            result = result.replace(PREFIX + link.getKey(), link.getValue());
        }

        return result;
    }
}
