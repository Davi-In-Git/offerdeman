package com.offerdeman.service;

import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.CadastroIncompletoException;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import com.offerdeman.repository.DisponibilidadePrestadorRepository;
import com.offerdeman.repository.PrestadorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Única fonte da regra "cadastro completo". Quem está incompleto navega à vontade, mas não conversa, não
 * agenda, não aceita nem manda proposta. É sempre calculada com os dados do banco (não existe coluna
 * "completo"), então não há como a tela, o localStorage ou uma chamada direta à API fingirem o contrário.
 *
 * Cliente: onde mora. Profissional: serviço, CEP, onde atende e pelo menos um horário que caiba um atendimento.
 */
@Service
@RequiredArgsConstructor
public class CadastroService {

    static final String FALTA_LOCAL_DO_CLIENTE = "onde você mora";
    static final String FALTA_SERVICO = "o serviço que você faz";
    static final String FALTA_CEP = "CEP";
    static final String FALTA_AREAS = "onde você atende";
    static final String FALTA_HORARIOS = "dias e horários de atendimento";

    private static final Pattern CEP = Pattern.compile("\\d{5}-?\\d{3}");

    private final PrestadorRepository prestadorRepository;
    private final DisponibilidadePrestadorRepository disponibilidadeRepository;

    /** O que falta para esta pessoa usar o site por completo (vazio = nada). Textos prontos para a tela. */
    @Transactional(readOnly = true)
    public List<String> pendencias(User user) {
        if (user.getRole() == User.Role.PRESTADOR) {
            return prestadorRepository.findByUsuario(user)
                .map(this::pendencias)
                .orElse(List.of(FALTA_SERVICO, FALTA_CEP, FALTA_AREAS, FALTA_HORARIOS));
        }
        if (user.getRole() == User.Role.CONSUMIDOR && user.getRegiao() == null) {
            return List.of(FALTA_LOCAL_DO_CLIENTE);
        }
        return List.of();
    }

    @Transactional(readOnly = true)
    public List<String> pendencias(Prestador prestador) {
        List<String> faltam = new ArrayList<>();
        if (prestador.getCategoria() == null) faltam.add(FALTA_SERVICO);
        if (!cepValido(prestador.getCep())) faltam.add(FALTA_CEP);
        if (!prestador.temAreasDeAtendimento()) faltam.add(FALTA_AREAS);
        // Uma faixa menor que um atendimento (ex.: 08:00 às 08:30) não gera horário nenhum: não conta.
        boolean temHorario = disponibilidadeRepository
            .findByPrestadorOrderByDiaSemanaAscHoraInicioAsc(prestador).stream()
            .anyMatch(d -> !DisponibilidadeService.iniciosDeAtendimento(d.getHoraInicio(), d.getHoraFim()).isEmpty());
        if (!temHorario) faltam.add(FALTA_HORARIOS);
        return faltam;
    }

    /** Chame no começo de toda ação que exige cadastro completo. */
    @Transactional(readOnly = true)
    public void exigirCompleto(User user) {
        List<String> faltam = pendencias(user);
        if (!faltam.isEmpty()) throw new CadastroIncompletoException(faltam);
    }

    /** Este profissional pode ser encontrado e contratado agora? (conta e anúncio ativos, não suspenso, cadastro completo) */
    @Transactional(readOnly = true)
    public boolean estaAtendendo(Prestador prestador) {
        return prestador.isAtivo()
            && prestador.getUsuario().isActive()
            && !prestador.getUsuario().estaSuspenso(AntiFuroRegras.agora())
            && pendencias(prestador).isEmpty();
    }

    /** Para ações do cliente que miram um profissional (chamar no chat, agendar, aceitar proposta). */
    @Transactional(readOnly = true)
    public void exigirAtendendo(Prestador prestador) {
        if (!estaAtendendo(prestador)) {
            throw new BusinessException("Este profissional não está atendendo pelo site no momento");
        }
    }

    static boolean cepValido(String cep) {
        return cep != null && CEP.matcher(cep.trim()).matches();
    }

    /** "70000010" ou "70000-010" -> "70000-010"; em branco -> null; qualquer outra coisa é recusada. */
    static String normalizarCep(String cep) {
        if (cep == null || cep.isBlank()) return null;
        if (!cepValido(cep)) throw new BusinessException("CEP inválido: use 8 números, como 70000-010");
        String numeros = cep.replaceAll("\\D", "");
        return numeros.substring(0, 5) + "-" + numeros.substring(5);
    }
}
