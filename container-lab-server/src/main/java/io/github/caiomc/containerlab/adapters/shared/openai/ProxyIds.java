package io.github.caiomc.containerlab.adapters.shared.openai;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static java.util.Objects.isNull;

/**
 * O LiteLLM devolve os ids da OpenAI embrulhados: {@code cntr_} + base64 de
 * {@code litellm:custom_llm_provider:openai;model_id:gpt-5.4-mini-openai-org-1;container_id:cntr_...}
 * (189 caracteres). A OpenAI só aceita até 64, então o container precisa voltar cru, e o
 * {@code model_id} diz qual deployment (org) o criou.
 */
public final class ProxyIds {

    private static final String PREFIX = "cntr_";
    private static final String MARKER = "litellm:";

    private ProxyIds() {
    }

    /**
     * @return o id cru e o deployment; ids que não vieram do LiteLLM voltam como estão, sem deployment
     */
    public static Decoded decode(String id) {
        if (isNull(id) || !id.startsWith(PREFIX)) {
            return new Decoded(id, null);
        }

        String text;

        try {
            text = new String(Base64.getDecoder().decode(id.substring(PREFIX.length())), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return new Decoded(id, null);
        }

        if (!text.startsWith(MARKER)) {
            return new Decoded(id, null);
        }

        String raw = id;
        String deployment = null;

        for (String part : text.substring(MARKER.length()).split(";")) {
            int colon = part.indexOf(':');

            if (colon < 0) {
                continue;
            }

            String key = part.substring(0, colon);
            String value = part.substring(colon + 1);

            if ("container_id".equals(key)) {
                raw = value;
            } else if ("model_id".equals(key)) {
                deployment = value;
            }
        }

        return new Decoded(raw, deployment);
    }

    /**
     * @param deployment nulo quando o id não veio do LiteLLM
     */
    public record Decoded(
            String rawId,
            String deployment
    ) {
    }
}
