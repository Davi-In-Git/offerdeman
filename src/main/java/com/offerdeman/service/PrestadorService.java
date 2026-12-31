package com.offerdeman.service;

import com.offerdeman.dto.PrestadorRequestDTO;
import com.offerdeman.dto.PrestadorResponseDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.Review;
import com.offerdeman.model.User;
import com.offerdeman.repository.AgendamentoRepository;
import com.offerdeman.repository.PrestadorRepository;
import com.offerdeman.repository.ReviewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PrestadorService {

    private final PrestadorRepository prestadorRepository;
    private final ReviewRepository reviewRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final RespostaService respostaService;
    private final DisponibilidadeService disponibilidadeService;
    private final CadastroService cadastroService;
    private final PrestadorDashboardService prestadorDashboardService;

    @Transactional
    public PrestadorResponseDTO criar(PrestadorRequestDTO dto, User usuario) {
        if (usuario.getRole() != User.Role.PRESTADOR) {
            throw new BusinessException("Apenas usuários com perfil PRESTADOR podem criar um perfil de prestador");
        }
        if (prestadorRepository.existsByUsuario(usuario)) {
            throw new BusinessException("Usuário já possui um perfil de prestador");
        }

        Prestador.Categoria categoria = dto.getCategoria() != null ? parseCategoria(dto.getCategoria()) : null;

        Prestador prestador = Prestador.builder()
            .usuario(usuario)
            .categoria(categoria)
            .cep(CadastroService.normalizarCep(dto.getCep()))
            .logradouro(dto.getLogradouro())
            .descricao(dto.getDescricao())
            .fotoPerfil(dto.getFotoPerfil())
            .ativo(true)
            .build();
        aplicarAreas(prestador, dto);
        aplicarPreco(prestador, dto);

        return toResponseDTO(prestadorRepository.save(prestador));
    }

    @Transactional
    public PrestadorResponseDTO atualizar(UUID id, PrestadorRequestDTO dto, User usuario) {
        Prestador prestador = prestadorRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", id));

        if (!prestador.getUsuario().getId().equals(usuario.getId())) {
            throw new BusinessException("Você só pode editar seu próprio perfil de prestador");
        }

        if (dto.getCategoria() != null) prestador.setCategoria(parseCategoria(dto.getCategoria()));
        aplicarAreas(prestador, dto);
        aplicarPreco(prestador, dto);
        if (dto.getCep() != null) prestador.setCep(CadastroService.normalizarCep(dto.getCep()));
        if (dto.getLogradouro() != null) prestador.setLogradouro(dto.getLogradouro());
        if (dto.getDescricao() != null) prestador.setDescricao(dto.getDescricao());
        // Sem o campo, a foto fica como está (ligar/desligar o anúncio no painel apagava a foto); "" remove
        if (dto.getFotoPerfil() != null) prestador.setFotoPerfil(dto.getFotoPerfil().isBlank() ? null : dto.getFotoPerfil());
        if (dto.getAtivo() != null) prestador.setAtivo(dto.getAtivo());

        return toResponseDTO(prestadorRepository.save(prestador));
    }

    @Transactional(readOnly = true)
    public PrestadorResponseDTO buscarPorId(UUID id) {
        Prestador prestador = prestadorRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", id));
        return toResponseDTO(prestador);
    }

    @Transactional(readOnly = true)
    public PrestadorResponseDTO buscarPorUsuario(User usuario) {
        Prestador prestador = prestadorRepository.findByUsuario(usuario)
            .orElseThrow(() -> new ResourceNotFoundException("Perfil de prestador não encontrado para o usuário"));
        return toResponseDTO(prestador);
    }

    // "solicitante" é quem está olhando a lista (pode ser null: visitante sem conta). Se for um cliente
    // com local informado, só voltam os prestadores que atendem esse local.
    @Transactional(readOnly = true)
    public List<PrestadorResponseDTO> listarAtivos(String categoria, User solicitante) {
        return buscarAtivos(categoria, solicitante).stream()
            .map(this::toResponseDTO)
            .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<UUID> listarDisponiveisHoje(String categoria, User solicitante) {
        LocalDate hoje = AntiFuroRegras.agora().toLocalDate();
        return buscarAtivos(categoria, solicitante).stream()
            .filter(p -> !disponibilidadeService.listarSlotsLivres(p.getId(), hoje).isEmpty())
            .map(Prestador::getId)
            .collect(Collectors.toList());
    }

    @Transactional
    public PrestadorResponseDTO verificar(UUID id, boolean verificado, User authenticatedUser) {
        if (authenticatedUser.getRole() != User.Role.ROLE_ADMIN) {
            throw new BusinessException("Apenas administradores podem verificar prestadores");
        }
        Prestador prestador = prestadorRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", id));
        prestador.setVerificado(verificado);
        return toResponseDTO(prestadorRepository.save(prestador));
    }

    private List<Prestador> buscarAtivos(String categoria, User solicitante) {
        // Anúncio ligado não basta: quem não terminou o cadastro ainda não aparece para os clientes
        List<Prestador> ativos = (categoria != null && !categoria.isBlank()
            ? prestadorRepository.findByAtivoTrueAndCategoria(parseCategoria(categoria))
            : prestadorRepository.findByAtivoTrue()).stream()
            .filter(cadastroService::estaAtendendo)
            .collect(Collectors.toList());

        // Só clientes com local informado são filtrados; visitantes e prestadores veem todos.
        boolean filtrarPorLocal = solicitante != null
            && solicitante.getRole() == User.Role.CONSUMIDOR
            && solicitante.getRegiao() != null;
        if (!filtrarPorLocal) return ativos;

        return ativos.stream()
            .filter(p -> p.atende(solicitante.getRegiao()))
            .collect(Collectors.toList());
    }

    // Substitui as áreas de atendimento quando o pedido traz alguma delas (o front sempre manda as três).
    private void aplicarAreas(Prestador prestador, PrestadorRequestDTO dto) {
        if (dto.getAtendeTodoDf() == null && dto.getRegioesInteiras() == null && dto.getLocais() == null) return;

        Set<String> regioesInteiras = new LinkedHashSet<>();
        if (dto.getRegioesInteiras() != null) {
            for (String chave : dto.getRegioesInteiras()) {
                String normalizada = chave == null ? "" : chave.trim().toUpperCase();
                if (!Prestador.RegiaoAtendimento.grupoExiste(normalizada)) {
                    throw new BusinessException("Região de atendimento inválida: " + chave);
                }
                regioesInteiras.add(normalizada);
            }
        }

        Set<Prestador.RegiaoAtendimento> locais = new LinkedHashSet<>();
        if (dto.getLocais() != null) {
            for (String nome : dto.getLocais()) {
                Prestador.RegiaoAtendimento local = Prestador.RegiaoAtendimento.deNome(nome);
                if (local == null) {
                    throw new BusinessException("Local de atendimento inválido: " + nome);
                }
                locais.add(local);
            }
        }

        boolean todoDf = Boolean.TRUE.equals(dto.getAtendeTodoDf());
        if (!todoDf && regioesInteiras.isEmpty() && locais.isEmpty()) {
            throw new BusinessException("Escolha pelo menos uma área de atendimento");
        }

        prestador.setAtendeTodoDf(todoDf);
        prestador.setRegioesInteiras(regioesInteiras);
        prestador.setLocais(locais);
    }

    // Preço de referência: só mexe quando o pedido traz algum dos três campos (o front sempre manda os três).
    // Sem precoBase, o preço é apagado; com precoBase a unidade é obrigatória.
    private void aplicarPreco(Prestador prestador, PrestadorRequestDTO dto) {
        if (dto.getPrecoBase() == null && dto.getUnidadePreco() == null && dto.getObservacaoPreco() == null) return;

        if (dto.getPrecoBase() == null) {
            prestador.setPrecoBase(null);
            prestador.setUnidadePreco(null);
            prestador.setObservacaoPreco(null);
            return;
        }

        if (dto.getUnidadePreco() == null || dto.getUnidadePreco().isBlank()) {
            throw new BusinessException("Escolha como você cobra o preço (por hora, por diária, por visita ou por serviço)");
        }
        Prestador.UnidadePreco unidade;
        try {
            unidade = Prestador.UnidadePreco.valueOf(dto.getUnidadePreco().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Unidade de preço inválida: " + dto.getUnidadePreco());
        }

        String observacao = dto.getObservacaoPreco() == null ? null : dto.getObservacaoPreco().trim();
        prestador.setPrecoBase(dto.getPrecoBase().setScale(2, RoundingMode.HALF_UP));
        prestador.setUnidadePreco(unidade);
        prestador.setObservacaoPreco(observacao == null || observacao.isEmpty() ? null : observacao);
    }

    private Prestador.Categoria parseCategoria(String value) {
        try {
            if (value == null) throw new BusinessException("Informe a categoria do serviço");
            return Prestador.Categoria.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Categoria inválida: " + value);
        }
    }

    public PrestadorResponseDTO toResponseDTO(Prestador prestador) {
        List<Review> reviews = reviewRepository.findByPrestadorOrderByCreatedAtDesc(prestador);
        double media = reviews.stream().mapToInt(Review::getRating).average().orElse(0.0);
        media = Math.round(media * 10.0) / 10.0;
        RespostaService.MetricasResposta resposta = respostaService.calcularMetricas(prestador);
        long comparecidos = agendamentoRepository.countByPrestadorAndPrestadorCompareceuTrue(prestador);
        long registrados = agendamentoRepository.countByPrestadorAndPrestadorCompareceuNotNull(prestador);
        PrestadorNivelRegras.ResultadoNivel nivel = prestadorDashboardService.calcularNivel(
            prestador, media, comparecidos, registrados, resposta.taxaRespostaPercentual());

        return PrestadorResponseDTO.builder()
            .id(prestador.getId())
            .usuarioId(prestador.getUsuario().getId())
            .usuarioNome(prestador.getUsuario().getName())
            .categoria(prestador.getCategoria() != null ? prestador.getCategoria().name() : null)
            .categoriaLabel(prestador.getCategoria() != null ? prestador.getCategoria().getLabel() : null)
            .atendeTodoDf(prestador.isAtendeTodoDf())
            .regioesInteiras(new ArrayList<>(prestador.getRegioesInteiras()))
            .locais(prestador.getLocais().stream().map(Enum::name).collect(Collectors.toList()))
            .areasAtendimento(prestador.descreverAreas())
            .areasResumo(prestador.resumirAreas())
            .cep(prestador.getCep())
            .logradouro(prestador.getLogradouro())
            .descricao(prestador.getDescricao())
            .fotoPerfil(prestador.getFotoPerfil())
            .precoBase(prestador.getPrecoBase())
            .unidadePreco(prestador.getUnidadePreco() != null ? prestador.getUnidadePreco().name() : null)
            .unidadePrecoLabel(prestador.getUnidadePreco() != null ? prestador.getUnidadePreco().getLabel() : null)
            .observacaoPreco(prestador.getObservacaoPreco())
            .precoResumo(prestador.resumirPreco())
            .ativo(prestador.isAtivo())
            .verificado(prestador.isVerificado())
            .cadastroCompleto(cadastroService.pendencias(prestador).isEmpty())
            .mediaAvaliacoes(media)
            .totalAvaliacoes(reviews.size())
            .tempoMedioRespostaMinutos(resposta.tempoMedianoMinutos())
            .taxaRespostaPercentual(resposta.taxaRespostaPercentual())
            .totalRespostasAvaliadas(resposta.totalRespostasAvaliadas())
            .nivelResposta(resposta.nivelResposta())
            .servicosComparecidos(comparecidos)
            .servicosRegistrados(registrados)
            .nivel(nivel.codigo())
            .nivelLabel(nivel.label())
            .nivelIcone(nivel.icone())
            .build();
    }
}
