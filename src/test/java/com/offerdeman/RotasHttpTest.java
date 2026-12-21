package com.offerdeman;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Regras do SecurityConfig vistas de fora, por requisições HTTP (o que a migração para o Boot 3 mexeu). */
@SpringBootTest
@AutoConfigureMockMvc
class RotasHttpTest {

    @Autowired MockMvc mvc;

    @Test
    void rotasPublicasAbremSemLogin() throws Exception {
        mvc.perform(get("/api/prestadores")).andExpect(status().isOk());
        mvc.perform(get("/api/categorias")).andExpect(status().isOk());
        mvc.perform(get("/api/regioes")).andExpect(status().isOk());
        mvc.perform(get("/index.html")).andExpect(status().isOk());
    }

    @Test
    void rotasMeExigemLoginMesmoParecendoComAsPublicas() throws Exception {
        // "/api/prestadores/{id}" e "*/disponibilidade" são públicas e também casam com "me"
        mvc.perform(get("/api/prestadores/me")).andExpect(status().isForbidden());
        mvc.perform(get("/api/prestadores/me/disponibilidade")).andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/me")).andExpect(status().isForbidden());
        mvc.perform(get("/api/agendamentos/me")).andExpect(status().isForbidden());
    }

    @Test
    void enderecoInexistenteDa404ENao500() throws Exception {
        // Dentro das áreas públicas o pedido chega ao Spring MVC; no Spring 6 isso era 500 (NoResourceFoundException)
        mvc.perform(get("/api/categorias/ELETRICISTA/nao-existe")).andExpect(status().isNotFound());
        mvc.perform(get("/pages/pagina-que-nao-existe.html")).andExpect(status().isNotFound());
        // Fora delas, sem login, o pedido nem chega lá (403), o que também não revela nada
        mvc.perform(get("/api/nao-existe")).andExpect(status().isForbidden());
    }

    @Test
    void cabecalhosDeSeguranca() throws Exception {
        mvc.perform(get("/index.html"))
            .andExpect(header().string("X-Frame-Options", "DENY"))
            .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
            .andExpect(header().string("Content-Security-Policy",
                "object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'"))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void loginComJsonQuebradoOuInvalidoDa400() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{quebrado"))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"nao-e-email\",\"password\":\"x\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.email").exists());
    }
}
