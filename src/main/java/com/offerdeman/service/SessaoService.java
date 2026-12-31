package com.offerdeman.service;

import com.offerdeman.dto.DispositivoDTO;
import com.offerdeman.dto.LocalizacaoRequestDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.SessaoDispositivo;
import com.offerdeman.model.User;
import com.offerdeman.repository.SessaoDispositivoRepository;
import com.offerdeman.security.DadosDoAcesso;
import com.offerdeman.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Sessões de login e a tela "Meus dispositivos". Um dispositivo = todas as sessões do mesmo navegador (aparelhoId). */
@Service
@RequiredArgsConstructor
public class SessaoService {

    /** Atributo da requisição em que o JwtAuthenticationFilter deixa o id da sessão atual. */
    public static final String SESSAO_ATUAL = "sessaoAtual";

    // As telas abertas consultam o servidor o tempo todo: grava o último acesso no máximo uma vez por minuto
    static final Duration INTERVALO_ULTIMO_ACESSO = Duration.ofMinutes(1);
    static final Duration GUARDAR_POR = Duration.ofDays(90);

    private final SessaoDispositivoRepository repository;
    private final JwtService jwtService;
    private final RegiaoPorCoordenada regiaoPorCoordenada;

    /** Registra o login e devolve o token ligado a essa sessão. */
    @Transactional
    public String abrir(User usuario, DadosDoAcesso acesso) {
        Instant agora = Instant.now();
        IdentificadorDeDispositivo.Dispositivo d = IdentificadorDeDispositivo.identificar(acesso.userAgent());
        SessaoDispositivo sessao = repository.save(SessaoDispositivo.builder()
            .usuario(usuario)
            .aparelhoId(acesso.aparelhoId())
            .tipo(d.tipo()).sistema(d.sistema()).navegador(d.navegador())
            .localizacao(acesso.localizacao())
            .criadaEm(agora).ultimoAcesso(agora)
            .expiraEm(agora.plusMillis(jwtService.getExpiration()))
            .build());
        return jwtService.generateToken(usuario.getId().toString(), usuario.getRole().name(), sessao.getId());
    }

    /** O token desta sessão ainda vale? Se sim, atualiza o último acesso. Chamado a cada requisição com login. */
    @Transactional
    public boolean registrarAcesso(UUID sessaoId, User usuario, String localizacao) {
        SessaoDispositivo sessao = repository.findById(sessaoId).orElse(null);
        if (sessao == null || sessao.getEncerradaEm() != null
                || !sessao.getUsuario().getId().equals(usuario.getId())) return false;
        Instant agora = Instant.now();
        if (sessao.getUltimoAcesso().plus(INTERVALO_ULTIMO_ACESSO).isBefore(agora)) {
            sessao.setUltimoAcesso(agora);
            sessao.setLocalizacao(localizacao);
        }
        return true;
    }

    /** O dispositivo atual primeiro, depois os de sessão ativa e por fim os encerrados; cada grupo do mais recente ao mais antigo. */
    @Transactional(readOnly = true)
    public List<DispositivoDTO> listar(User usuario, UUID sessaoAtual) {
        Instant agora = Instant.now();
        Map<UUID, List<SessaoDispositivo>> porAparelho = repository.findByUsuarioOrderByUltimoAcessoDesc(usuario).stream()
            .collect(Collectors.groupingBy(SessaoDispositivo::getAparelhoId, LinkedHashMap::new, Collectors.toList()));
        return porAparelho.values().stream()
            .map(sessoes -> {
                SessaoDispositivo ultima = sessoes.get(0);
                return new DispositivoDTO(ultima.getId(), ultima.getTipo(), ultima.getSistema(), ultima.getNavegador(),
                    ultima.getLocalizacao(), ultima.getRegiao(), ultima.getUltimoAcesso(),
                    sessoes.stream().anyMatch(s -> estaAtiva(s, usuario, agora)),
                    sessoes.stream().anyMatch(s -> s.getId().equals(sessaoAtual)));
            })
            .sorted(Comparator.comparing(DispositivoDTO::atual).thenComparing(DispositivoDTO::ativa).reversed())
            .toList();
    }

    /** Grava a região do dispositivo atual. Devolve null se fica fora do DF ou se não dá para saber. */
    @Transactional
    public String informarLocalizacao(UUID sessaoAtual, User usuario, LocalizacaoRequestDTO posicao) {
        SessaoDispositivo atual = daConta(sessaoAtual, usuario);
        if (atual == null) throw new BusinessException("Saia e entre de novo na conta para mostrar sua região.");
        String regiao = regiaoPorCoordenada.encontrar(posicao.latitude(), posicao.longitude(), posicao.precisaoMetros());
        atual.setRegiao(regiao);
        return regiao;
    }

    /** Encerra outro dispositivo da própria conta: ele perde o acesso e continua na lista, como encerrado. */
    @Transactional
    public void encerrar(UUID sessaoId, User usuario, UUID sessaoAtual) {
        encerrarAparelho(outroDispositivo(sessaoId, usuario, sessaoAtual));
    }

    /** "Não reconheço esse dispositivo": perde o acesso (token sem sessão é recusado) e some da lista. Vale para os já encerrados. */
    @Transactional
    public void remover(UUID sessaoId, User usuario, UUID sessaoAtual) {
        repository.deleteByUsuarioAndAparelhoId(usuario, outroDispositivo(sessaoId, usuario, sessaoAtual).getAparelhoId());
    }

    // O dispositivo atual sai pelo "Sair" do menu
    private SessaoDispositivo outroDispositivo(UUID sessaoId, User usuario, UUID sessaoAtual) {
        SessaoDispositivo alvo = daConta(sessaoId, usuario);
        if (alvo == null) throw new ResourceNotFoundException("Dispositivo", "id", sessaoId);
        SessaoDispositivo atual = daConta(sessaoAtual, usuario);
        if (atual != null && atual.getAparelhoId().equals(alvo.getAparelhoId())) {
            throw new BusinessException("Este é o dispositivo que você está usando. Para sair dele, use \"Sair\" no menu.");
        }
        return alvo;
    }

    /** "Sair da conta" neste navegador. */
    @Transactional
    public void sair(UUID sessaoAtual, User usuario) {
        SessaoDispositivo atual = daConta(sessaoAtual, usuario);
        if (atual != null) encerrarAparelho(atual);
    }

    /** Antes de excluir a conta. */
    @Transactional
    public void apagarDoUsuario(User usuario) {
        repository.deleteByUsuario(usuario);
    }

    @Scheduled(initialDelay = 10 * 60_000, fixedDelay = 24 * 60 * 60_000)
    @Transactional
    public void apagarAntigas() {
        repository.deleteByUltimoAcessoBefore(Instant.now().minus(GUARDAR_POR));
    }

    private SessaoDispositivo daConta(UUID sessaoId, User usuario) {
        if (sessaoId == null) return null;
        return repository.findById(sessaoId)
            .filter(s -> s.getUsuario().getId().equals(usuario.getId())).orElse(null);
    }

    private void encerrarAparelho(SessaoDispositivo sessao) {
        Instant agora = Instant.now();
        repository.findByUsuarioAndAparelhoIdAndEncerradaEmIsNull(sessao.getUsuario(), sessao.getAparelhoId())
            .forEach(s -> s.setEncerradaEm(agora));
    }

    // Mesmas regras do JwtAuthenticationFilter: token vencido ou anterior à troca de senha não vale mais
    private static boolean estaAtiva(SessaoDispositivo s, User usuario, Instant agora) {
        return s.getEncerradaEm() == null && s.getExpiraEm().isAfter(agora)
            && (usuario.getSenhaAlteradaEm() == null
                || s.getCriadaEm().getEpochSecond() >= usuario.getSenhaAlteradaEm().getEpochSecond());
    }
}
