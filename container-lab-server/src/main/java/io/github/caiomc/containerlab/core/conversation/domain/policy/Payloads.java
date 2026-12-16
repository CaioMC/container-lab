package io.github.caiomc.containerlab.core.conversation.domain.policy;

import java.util.LinkedHashMap;
import java.util.Map;

import static java.util.Objects.nonNull;

/**
 * Monta o payload dos eventos a partir de pares chave/valor, deixando de fora os valores nulos.
 */
public final class Payloads {

    private Payloads() {
    }

    public static Map<String, Object> of(Object... pairs) {
        if (pairs.length % 2 != 0) {
            throw new IllegalArgumentException("Payload precisa de pares chave/valor");
        }

        Map<String, Object> payload = new LinkedHashMap<>();

        for (int i = 0; i < pairs.length; i += 2) {
            if (nonNull(pairs[i + 1])) {
                payload.put(String.valueOf(pairs[i]), pairs[i + 1]);
            }
        }

        return payload;
    }
}
