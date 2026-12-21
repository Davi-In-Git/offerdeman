package com.offerdeman;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Com H2_CONSOLE_ENABLED=true (só uso local) o app ganha um segundo servlet; no Spring Security 6 isso já
 * impediu o app de subir por causa dos requestMatchers. Aqui o app precisa subir e as regras continuarem.
 */
@SpringBootTest(properties = "spring.h2.console.enabled=true")
@AutoConfigureMockMvc
class ConsoleH2LigadoTest {

    @Autowired MockMvc mvc;

    @Test
    void appSobeComOConsoleEAsRegrasContinuam() throws Exception {
        mvc.perform(get("/api/prestadores")).andExpect(status().isOk());
        mvc.perform(get("/api/prestadores/me")).andExpect(status().isForbidden());
        // o console pode aparecer num quadro do próprio site (só com ele ligado)
        mvc.perform(get("/index.html")).andExpect(header().string("X-Frame-Options", "SAMEORIGIN"));
    }
}
