package io.github.caiomc.containerlab.adapters.shared.openai;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ProxyIdsTest {

    /** Id real devolvido pelo proxy (docs/sonda/1_geracao.json). */
    private static final String LITELLM = "cntr_bGl0ZWxsbTpjdXN0b21fbGxtX3Byb3ZpZGVyOm9wZW5haTttb2RlbF9pZDpncHQtNS40LW1pbmktb3BlbmFpLW9yZy0xO2NvbnRhaW5lcl9pZDpjbnRyXzZiMjFhNjcwMzgyMDgxOTM4ZDY3YTNhNGI3MDAyNzdlMGUyYTBjNTc2N2U1ZjI5Mg==";

    @Test
    void abreOIdDoLiteLlmNoIdCruENoDeploymentQueCriouOContainer() {
        ProxyIds.Decoded decoded = ProxyIds.decode(LITELLM);

        assertThat(LITELLM).hasSize(189);
        assertThat(decoded.rawId()).isEqualTo("cntr_6b21a670382081938d67a3a4b700277e0e2a0c5767e5f292");
        assertThat(decoded.rawId().length()).isLessThanOrEqualTo(64);
        assertThat(decoded.deployment()).isEqualTo("gpt-5.4-mini-openai-org-1");
    }

    @Test
    void idDaOpenAiDiretaVoltaComoEstaSemDeployment() {
        ProxyIds.Decoded decoded = ProxyIds.decode("cntr_6b21a670382081938d67a3a4b700277e0e2a0c5767e5f292");

        assertThat(decoded.rawId()).isEqualTo("cntr_6b21a670382081938d67a3a4b700277e0e2a0c5767e5f292");
        assertThat(decoded.deployment()).isNull();
    }

    @Test
    void nuloContinuaNulo() {
        assertThat(ProxyIds.decode(null).rawId()).isNull();
    }
}
