package com.offerdeman;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.offerdeman.model.SessaoDispositivo;
import com.offerdeman.model.User;
import com.offerdeman.repository.SessaoDispositivoRepository;
import com.offerdeman.repository.UserRepository;
import com.offerdeman.security.JwtService;
import com.offerdeman.service.AdminService;
import com.offerdeman.service.SessaoService;
import com.offerdeman.service.UserService;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Configurações → Meus dispositivos, por requisições HTTP: registro do login, lista e encerramento. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.audit.file-enabled=false")
class MeusDispositivosFluxoTest {

    static final String WINDOWS = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36";
    static final String ANDROID = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Mobile Safari/537.36";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JwtService jwtService;
    @Autowired UserRepository userRepository;
    @Autowired SessaoDispositivoRepository sessaoRepository;
    @Autowired SessaoService sessaoService;
    @Autowired UserService userService;
    @Autowired AdminService adminService;
    @Autowired EntityManager em;

    record Login(String token, Cookie aparelho) {}

    private Login entrar(String email, String userAgent, Cookie aparelho) throws Exception {
        var pedido = post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).header("User-Agent", userAgent)
            .content("{\"email\":\"" + email + "\",\"password\":\"123456\"}");
        if (aparelho != null) pedido.cookie(aparelho);
        MockHttpServletResponse r = mvc.perform(pedido).andExpect(status().isOk()).andReturn().getResponse();
        Cookie cookie = r.getCookie("od_aparelho");
        assertTrue(cookie.isHttpOnly());
        return new Login("Bearer " + json.readTree(r.getContentAsString()).get("token").asText(), cookie);
    }

    private JsonNode listar(Login login) throws Exception {
        return json.readTree(mvc.perform(get("/api/dispositivos").header("Authorization", login.token()))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    private int entraNaConta(Login login) throws Exception {
        return mvc.perform(get("/api/auth/me").header("Authorization", login.token())).andReturn().getResponse().getStatus();
    }

    private User usuario(String email) {
        return userRepository.findByEmail(email).orElseThrow();
    }

    @Test
    void mostraOsAparelhosEEncerraOOutroNaHora() throws Exception {
        Login celular = entrar("lucas@email.com", ANDROID, null);
        Login pc = entrar("lucas@email.com", WINDOWS, null);

        JsonNode lista = listar(pc);
        assertEquals(2, lista.size());
        assertEquals("Windows", lista.get(0).get("sistema").asText(), "o atual vem primeiro");
        assertEquals("Chrome", lista.get(0).get("navegador").asText());
        assertTrue(lista.get(0).get("atual").asBoolean());
        assertEquals("Rede local", lista.get(0).get("localizacao").asText());
        assertEquals("Android", lista.get(1).get("sistema").asText());
        assertEquals("CELULAR", lista.get(1).get("tipo").asText());
        assertFalse(lista.get(1).get("atual").asBoolean());
        assertTrue(lista.get(1).get("ativa").asBoolean());
        assertTrue(Duration.between(Instant.parse(lista.get(0).get("ultimoAcesso").asText()), Instant.now()).toMinutes() < 1);

        assertEquals(200, entraNaConta(celular));
        mvc.perform(delete("/api/dispositivos/" + lista.get(1).get("id").asText()).header("Authorization", pc.token()))
            .andExpect(status().isNoContent());

        assertEquals(403, entraNaConta(celular), "o token do celular deixou de valer na hora");
        assertEquals(200, entraNaConta(pc), "o atual continua logado");
        assertFalse(listar(pc).get(1).get("ativa").asBoolean(), "continua na lista, como encerrada");

        // o celular entra de novo: o mesmo aparelho volta a ficar ativo, sem repetir na lista
        Login celularDeNovo = entrar("lucas@email.com", ANDROID, celular.aparelho());
        assertEquals(2, listar(pc).size());
        assertTrue(listar(pc).get(1).get("ativa").asBoolean());
        assertEquals(200, entraNaConta(celularDeNovo));
        assertEquals(403, entraNaConta(celular), "o token antigo não volta a valer");
    }

    @Test
    void mostraARegiaoQueOAparelhoInformou() throws Exception {
        Login celular = entrar("lucas@email.com", ANDROID, null);
        Login pc = entrar("lucas@email.com", WINDOWS, null);
        assertTrue(listar(pc).get(1).get("regiao").isNull());

        assertEquals("Taguatinga, Distrito Federal", informar(celular, "-15.8336,\"longitude\":-48.0568,\"precisaoMetros\":30").get("regiao").asText());
        JsonNode lista = listar(pc);
        assertEquals("Taguatinga, Distrito Federal", lista.get(1).get("regiao").asText());
        assertTrue(lista.get(0).get("regiao").isNull(), "não passa para o outro aparelho");

        assertTrue(informar(celular, "-23.5505,\"longitude\":-46.6333,\"precisaoMetros\":30").get("regiao").isNull(), "fora do DF");
        assertTrue(listar(pc).get(1).get("regiao").isNull(), "não deixa a região antiga na tela");

        mvc.perform(put("/api/dispositivos/atual/localizacao").contentType(MediaType.APPLICATION_JSON).content("{}")
            .header("Authorization", celular.token())).andExpect(status().isBadRequest());
        mvc.perform(put("/api/dispositivos/atual/localizacao").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isForbidden());
    }

    private JsonNode informar(Login login, String posicao) throws Exception {
        return json.readTree(mvc.perform(put("/api/dispositivos/atual/localizacao").contentType(MediaType.APPLICATION_JSON)
                .content("{\"latitude\":" + posicao + "}").header("Authorization", login.token()))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test
    void removerDesconectaETiraDaListaAteOsJaEncerrados() throws Exception {
        Login pc = entrar("lucas@email.com", WINDOWS, null);
        Login celular = entrar("lucas@email.com", ANDROID, null);
        String idPc = listar(pc).get(0).get("id").asText(), idCelular = listar(pc).get(1).get("id").asText();

        Login fernanda = entrar("fernanda@email.com", WINDOWS, null);
        remover(idCelular, fernanda, 404);
        remover(idPc, pc, 400);
        assertEquals(200, entraNaConta(celular));

        remover(idCelular, pc, 204);
        assertEquals(403, entraNaConta(celular));
        assertEquals(1, listar(pc).size());

        Login deNovo = entrar("lucas@email.com", ANDROID, celular.aparelho());
        mvc.perform(post("/api/auth/logout").header("Authorization", deNovo.token())).andExpect(status().isNoContent());
        assertFalse(listar(pc).get(1).get("ativa").asBoolean());
        remover(listar(pc).get(1).get("id").asText(), pc, 204);
        assertEquals(1, listar(pc).size());
        assertEquals(200, entraNaConta(pc));
        assertEquals(1, listar(fernanda).size());
    }

    private void remover(String id, Login quem, int esperado) throws Exception {
        mvc.perform(delete("/api/dispositivos/" + id + "/registro").header("Authorization", quem.token())).andExpect(status().is(esperado));
        em.flush();
        em.clear();
    }

    @Test
    void naoEncerraOAtualNemODeOutraPessoa() throws Exception {
        Login lucas = entrar("lucas@email.com", WINDOWS, null);
        Login lucasOutraAba = entrar("lucas@email.com", WINDOWS, lucas.aparelho());
        assertEquals(1, listar(lucas).size(), "dois logins no mesmo navegador são um dispositivo");
        assertTrue(listar(lucas).get(0).get("atual").asBoolean());
        String idLucas = listar(lucasOutraAba).get(0).get("id").asText();

        mvc.perform(delete("/api/dispositivos/" + idLucas).header("Authorization", lucas.token())).andExpect(status().isBadRequest());
        Login fernanda = entrar("fernanda@email.com", WINDOWS, null);
        mvc.perform(delete("/api/dispositivos/" + idLucas).header("Authorization", fernanda.token())).andExpect(status().isNotFound());
        mvc.perform(delete("/api/dispositivos/" + UUID.randomUUID()).header("Authorization", lucas.token())).andExpect(status().isNotFound());
        mvc.perform(delete("/api/dispositivos/" + idLucas)).andExpect(status().isForbidden());
        mvc.perform(get("/api/dispositivos")).andExpect(status().isForbidden());

        assertEquals(200, entraNaConta(lucas));
        assertEquals(200, entraNaConta(lucasOutraAba));
        assertEquals(1, listar(fernanda).size(), "cada um só vê os próprios");
    }

    @Test
    void sairEncerraASessaoNoServidor() throws Exception {
        Login pc = entrar("lucas@email.com", WINDOWS, null);
        Login celular = entrar("lucas@email.com", ANDROID, null);
        mvc.perform(post("/api/auth/logout").header("Authorization", celular.token())).andExpect(status().isNoContent());
        assertEquals(403, entraNaConta(celular));
        assertEquals(200, entraNaConta(pc));
        assertFalse(listar(pc).get(1).get("ativa").asBoolean());
        mvc.perform(post("/api/auth/logout")).andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/logout").header("Authorization", celular.token())).andExpect(status().isNoContent());
    }

    @Test
    void cadastroNovoJaRegistraODispositivo() throws Exception {
        String resposta = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).header("User-Agent", ANDROID)
                .content("{\"name\":\"Nova Conta\",\"email\":\"nova.sessao@email.com\",\"password\":\"123456\",\"role\":\"consumidor\",\"regiao\":\"ASA_NORTE\"}"))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        JsonNode lista = listar(new Login("Bearer " + json.readTree(resposta).get("token").asText(), null));
        assertEquals(1, lista.size());
        assertTrue(lista.get(0).get("atual").asBoolean());
    }

    @Test
    void tokenAnteriorAEstaTelaContinuaValendo() throws Exception {
        User lucas = usuario("lucas@email.com");
        Login antigo = new Login("Bearer " + jwtService.generateToken(lucas.getId().toString(), lucas.getRole().name()), null);
        assertEquals(200, entraNaConta(antigo), "a atualização do site não desloga ninguém");
        assertEquals(0, listar(antigo).size());
        mvc.perform(post("/api/auth/logout").header("Authorization", antigo.token())).andExpect(status().isNoContent());
    }

    @Test
    void trocarASenhaMostraAsSessoesAntigasComoEncerradas() throws Exception {
        Login pc = entrar("lucas@email.com", WINDOWS, null);
        User lucas = usuario("lucas@email.com");
        lucas.setSenhaAlteradaEm(Instant.now().plusSeconds(2));
        assertFalse(sessaoService.listar(lucas, null).get(0).ativa());
        userRepository.saveAndFlush(lucas);
        assertEquals(403, entraNaConta(pc));
    }

    @Test
    void ultimoAcessoAvancaVencidaFicaEncerradaEAntigaEApagada() throws Exception {
        Login pc = entrar("lucas@email.com", WINDOWS, null);
        User lucas = usuario("lucas@email.com");
        SessaoDispositivo sessao = sessaoRepository.findByUsuarioOrderByUltimoAcessoDesc(lucas).get(0);

        Instant antes = Instant.now().minus(Duration.ofMinutes(10));
        sessao.setUltimoAcesso(antes);
        assertEquals(200, entraNaConta(pc));
        assertTrue(sessao.getUltimoAcesso().isAfter(antes));

        sessao.setExpiraEm(Instant.now().minusSeconds(1));
        assertFalse(sessaoService.listar(lucas, null).get(0).ativa());

        sessao.setUltimoAcesso(Instant.now().minus(Duration.ofDays(91)));
        em.flush();
        sessaoService.apagarAntigas();
        assertTrue(sessaoRepository.findByUsuarioOrderByUltimoAcessoDesc(lucas).isEmpty());
    }

    @Test
    void excluirAContaContinuaFuncionandoComSessoesRegistradas() throws Exception {
        for (String email : List.of("apaga.eu@email.com", "apaga.admin@email.com")) {
            mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Apagar\",\"email\":\"" + email + "\",\"password\":\"123456\",\"role\":\"consumidor\",\"regiao\":\"ASA_NORTE\"}"))
                .andExpect(status().isCreated());
        }
        userService.delete(usuario("apaga.eu@email.com").getId());
        adminService.excluirUsuario(usuario("apaga.admin@email.com").getId(), usuario("admin@offerdeman.com"), "127.0.0.1", "JUnit");
        em.flush();
        assertTrue(userRepository.findByEmail("apaga.eu@email.com").isEmpty());
        assertTrue(userRepository.findByEmail("apaga.admin@email.com").isEmpty());
    }
}
