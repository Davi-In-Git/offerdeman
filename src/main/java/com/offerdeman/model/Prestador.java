package com.offerdeman.model;

import lombok.*;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "prestadores")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Prestador extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false, unique = true)
    private User usuario;

    @Column(length = 50)
    private Categoria categoria;

    // Onde o prestador atende. Ele pode combinar: "todo o DF", regiões inteiras (ex.: toda
    // Taguatinga, guardadas pela chave do grupo) e locais específicos (ex.: Samambaia Sul).
    @Column(nullable = false)
    @Builder.Default
    private boolean atendeTodoDf = false;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "prestador_regioes_inteiras", joinColumns = @JoinColumn(name = "prestador_id"))
    @Column(name = "grupo", length = 100)
    @Builder.Default
    private Set<String> regioesInteiras = new LinkedHashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "prestador_locais", joinColumns = @JoinColumn(name = "prestador_id"))
    @Column(name = "local_atendimento", length = 50)
    @Builder.Default
    private Set<RegiaoAtendimento> locais = new LinkedHashSet<>();

    @Column(length = 9)
    private String cep;

    @Column(length = 200)
    private String logradouro;

    @Column(columnDefinition = "TEXT")
    private String descricao;

    @Column(length = 500)
    private String fotoPerfil;

    // Preço de referência ("a partir de"): o prestador define; o valor final é combinado entre as partes.
    @Column(precision = 10, scale = 2)
    private BigDecimal precoBase;

    @Column(length = 20)
    private UnidadePreco unidadePreco;

    @Column(length = 200)
    private String observacaoPreco;

    @Column(nullable = false)
    @Builder.Default
    private boolean ativo = true;

    @Column(nullable = false)
    @Builder.Default
    private boolean verificado = false;

    /** Este prestador atende o local informado? (local nulo = sem filtro, atende.) */
    public boolean atende(RegiaoAtendimento local) {
        if (local == null) return true;
        return atendeTodoDf || locais.contains(local) || regioesInteiras.contains(local.getGrupoKey());
    }

    public boolean temAreasDeAtendimento() {
        return atendeTodoDf || !locais.isEmpty() || !regioesInteiras.isEmpty();
    }

    /** Áreas de atendimento em texto pronto para exibir (ex.: "Taguatinga (toda a região)", "Samambaia Sul"). */
    public List<String> descreverAreas() {
        List<String> areas = new ArrayList<>();
        if (atendeTodoDf) {
            areas.add("Todo o Distrito Federal");
            return areas;
        }
        for (String grupo : RegiaoAtendimento.grupos()) {
            if (regioesInteiras.contains(RegiaoAtendimento.chaveDoGrupo(grupo))) {
                areas.add(grupo + " (toda a região)");
            }
        }
        for (RegiaoAtendimento r : RegiaoAtendimento.values()) {
            // um local já coberto por "toda a região" marcada não precisa aparecer de novo
            if (locais.contains(r) && !regioesInteiras.contains(r.getGrupoKey())) {
                areas.add(r.getLabel());
            }
        }
        return areas;
    }

    /** Versão curta para cards: a primeira área e quantas mais existem (ex.: "Taguatinga (toda a região) +2"). */
    public String resumirAreas() {
        List<String> areas = descreverAreas();
        if (areas.isEmpty()) return null;
        return areas.size() == 1 ? areas.get(0) : areas.get(0) + " +" + (areas.size() - 1);
    }

    /** Preço de referência em texto para os cards (ex.: "A partir de R$ 180/diária"); null se não informou. */
    public String resumirPreco() {
        if (precoBase == null || unidadePreco == null) return null;
        Locale ptBr = Locale.of("pt", "BR");
        boolean inteiro = precoBase.stripTrailingZeros().scale() <= 0;
        String valor = inteiro
            ? String.format(ptBr, "%,.0f", precoBase)
            : String.format(ptBr, "%,.2f", precoBase);
        return "A partir de R$ " + valor + "/" + unidadePreco.getSufixo();
    }

    /** Como o prestador cobra o preço de referência. "label" aparece no formulário; "sufixo" depois da barra no card. */
    public enum UnidadePreco {
        HORA("Por hora", "hora"),
        DIARIA("Por diária de 8 h", "diária"),
        VISITA("Por visita técnica", "visita"),
        SERVICO("Por serviço", "serviço");

        private final String label;
        private final String sufixo;

        UnidadePreco(String label, String sufixo) {
            this.label = label;
            this.sufixo = sufixo;
        }

        public String getLabel() {
            return label;
        }

        public String getSufixo() {
            return sufixo;
        }
    }

    /**
     * Serviços que o site oferece. "label" é o nome mostrado nas telas, "icone" o emoji do serviço e
     * "destaque" diz se aparece nos atalhos em destaque (os demais ficam em "Mostrar todos os serviços").
     * Para incluir um novo serviço, basta acrescentá-lo aqui:
     * a lista de serviços de todas as telas vem de GET /api/categorias.
     */
    public enum Categoria {
        // O último número (quando existe) é de quantos em quantos dias o serviço costuma se repetir:
        // "Minha equipe" lembra o cliente de agendar de novo com o profissional salvo depois desse tempo.
        // Os 9 primeiros são "destaque" (menu Explorar e chips principais); todos os 33 aparecem na esteira
        // animada da página inicial, em "Mostrar todos os serviços" e nos seletores de cadastro/busca.
        DIARISTA("Diarista", "🧹", true, 30),
        ELETRICISTA("Eletricista", "⚡", true),
        ENCANADOR("Encanador", "🔧", true),
        PINTOR("Pintor", "🎨", true),
        PEDREIRO("Pedreiro", "🧱", true),
        MARIDO_DE_ALUGUEL("Marido de aluguel", "🛠️", true),
        DEDETIZADOR("Dedetizador", "🐜", true, 180),
        PISCINEIRO("Piscineiro", "🏊", true, 30),
        TECNICO_ELETRODOMESTICOS("Técnico de eletrodomésticos", "🧊", true),

        // Urgências & Manutenção
        CHAVEIRO("Chaveiro", "🔑", false),
        DESENTUPIDOR("Desentupidor", "🪠", false),
        TECNICO_AR_CONDICIONADO("Técnico de ar-condicionado", "❄️", false, 180),
        TELHADISTA_CALHEIRO("Telhadista e calheiro", "🏠", false),
        IMPERMEABILIZADOR("Impermeabilizador", "💧", false),
        TECNICO_PORTAO_INTERFONE("Técnico de portão e interfone", "🚪", false),
        TECNICO_CAMERAS_ALARMES("Técnico de câmeras e alarmes", "📹", false),

        // Instalação & Reparos em Casa
        MONTADOR_MOVEIS("Montador de móveis", "🪛", false),
        MARCENEIRO("Marceneiro", "🪚", false),
        SERRALHEIRO("Serralheiro", "🔥", false),
        VIDRACEIRO("Vidraceiro", "🪟", false),
        GESSEIRO_DRYWALL("Gesseiro / Drywall", "🧱", false),
        AZULEJISTA("Azulejista", "🔲", false),
        REDES_PROTECAO_PERSIANAS("Redes de proteção e persianas", "🕸️", false),

        // Limpeza Pesada & Quintal
        HIGIENIZACAO_ESTOFADOS("Higienização de estofados", "🧼", false, 180),
        LIMPEZA_CAIXA_DAGUA("Limpeza de caixa d'água", "🚰", false, 180),
        LIMPEZA_POS_OBRA("Limpeza pós-obra", "✨", false),
        JARDINEIRO_PODADOR("Jardineiro e podador", "🌿", false, 30),

        // Tecnologia, Frete, Carro & Práticos
        TECNICO_INFORMATICA_WIFI("Técnico de informática e Wi-Fi", "💻", false),
        TECNICO_CELULAR("Técnico de celular", "📱", false),
        FRETE_MUDANCAS("Frete e mudanças", "🚚", false),
        MECANICO_SOCORRO("Mecânico / Socorro automotivo", "🚗", false),
        COSTUREIRA("Costureira", "🧵", false),
        CHURRASQUEIRO("Churrasqueiro", "🥩", false);

        private final String label;
        private final String icone;
        private final boolean destaque;
        // 0 = serviço que não se repete por rotina (sem lembrete)
        private final int diasParaRepetir;

        Categoria(String label, String icone, boolean destaque) {
            this(label, icone, destaque, 0);
        }

        Categoria(String label, String icone, boolean destaque, int diasParaRepetir) {
            this.label = label;
            this.icone = icone;
            this.destaque = destaque;
            this.diasParaRepetir = diasParaRepetir;
        }

        public int getDiasParaRepetir() {
            return diasParaRepetir;
        }

        public String getLabel() {
            return label;
        }

        public String getIcone() {
            return icone;
        }

        public boolean isDestaque() {
            return destaque;
        }
    }

    /**
     * Locais de atendimento no DF: as Regiões Administrativas (RAs) e as subdivisões das maiores
     * (ex.: Taguatinga Norte/Sul/Centro). "label" é o texto mostrado nos seletores e "grupo" é a RA
     * a que o local pertence (usada para agrupar a lista em GET /api/regioes). Constantes do mesmo
     * grupo ficam seguidas, e os grupos em ordem alfabética, porque o front monta a lista nessa ordem.
     * Para incluir um novo local, basta acrescentá-lo aqui.
     *
     * ATENÇÃO: o texto do grupo vira a "chave" salva nos prestadores que escolheram "toda a região"
     * (ex.: "Taguatinga" -> TAGUATINGA). Não renomeie um grupo que já existe sem migrar esses dados.
     */
    public enum RegiaoAtendimento {
        AGUA_QUENTE("Água Quente"),
        AGUAS_CLARAS("Águas Claras"),
        ARAPOANGA("Arapoanga"),
        ARNIQUEIRA("Arniqueira"),
        BRAZLANDIA("Brazlândia"),
        CANDANGOLANDIA("Candangolândia"),

        CEILANDIA_CENTRO("Ceilândia Centro", "Ceilândia"),
        CEILANDIA_NORTE("Ceilândia Norte", "Ceilândia"),
        CEILANDIA_SUL("Ceilândia Sul", "Ceilândia"),
        CEILANDIA_P_NORTE("Ceilândia - P Norte", "Ceilândia"),
        CEILANDIA_P_SUL("Ceilândia - P Sul", "Ceilândia"),
        CEILANDIA_SETOR_O("Ceilândia - Setor O", "Ceilândia"),
        CEILANDIA_EXPANSAO_SETOR_O("Ceilândia - Expansão do Setor O", "Ceilândia"),
        CEILANDIA_PRIVE("Ceilândia - Setor Privê", "Ceilândia"),

        CRUZEIRO_NOVO("Cruzeiro Novo", "Cruzeiro"),
        CRUZEIRO_VELHO("Cruzeiro Velho", "Cruzeiro"),

        ESTRUTURAL("Estrutural (SCIA)"),
        FERCAL("Fercal"),

        GAMA_CENTRO("Gama Centro", "Gama"),
        GAMA_NORTE("Gama Norte", "Gama"),
        GAMA_SUL("Gama Sul", "Gama"),
        GAMA_LESTE("Gama Leste", "Gama"),
        GAMA_OESTE("Gama Oeste", "Gama"),
        GAMA_PONTE_ALTA("Gama - Ponte Alta", "Gama"),

        GUARA_I("Guará I", "Guará"),
        GUARA_II("Guará II", "Guará"),

        ITAPOA("Itapoã"),
        JARDIM_BOTANICO("Jardim Botânico"),
        LAGO_NORTE("Lago Norte"),
        LAGO_OESTE("Lago Oeste"),
        LAGO_SUL("Lago Sul"),
        NUCLEO_BANDEIRANTE("Núcleo Bandeirante"),
        PARANOA("Paranoá"),
        PARK_WAY("Park Way"),
        PLANALTINA("Planaltina"),

        ASA_SUL("Asa Sul", "Plano Piloto"),
        ASA_NORTE("Asa Norte", "Plano Piloto"),
        NOROESTE("Noroeste", "Plano Piloto"),
        VILA_PLANALTO("Vila Planalto", "Plano Piloto"),
        SETOR_MILITAR_URBANO("Setor Militar Urbano", "Plano Piloto"),

        RECANTO_DAS_EMAS("Recanto das Emas"),

        RIACHO_FUNDO_I("Riacho Fundo I", "Riacho Fundo"),
        RIACHO_FUNDO_II("Riacho Fundo II", "Riacho Fundo"),

        SAMAMBAIA_CENTRO("Samambaia Centro", "Samambaia"),
        SAMAMBAIA_NORTE("Samambaia Norte", "Samambaia"),
        SAMAMBAIA_SUL("Samambaia Sul", "Samambaia"),

        SANTA_MARIA_NORTE("Santa Maria Norte", "Santa Maria"),
        SANTA_MARIA_SUL("Santa Maria Sul", "Santa Maria"),

        SAO_SEBASTIAO("São Sebastião"),
        SIA("SIA (Setor de Indústria e Abastecimento)"),

        SOBRADINHO("Sobradinho"),
        SOBRADINHO_II("Sobradinho II", "Sobradinho"),

        SOL_NASCENTE("Sol Nascente", "Sol Nascente / Pôr do Sol"),
        POR_DO_SOL("Pôr do Sol", "Sol Nascente / Pôr do Sol"),

        SUDOESTE("Sudoeste", "Sudoeste / Octogonal"),
        OCTOGONAL("Octogonal", "Sudoeste / Octogonal"),

        TAGUATINGA_CENTRO("Taguatinga Centro", "Taguatinga"),
        TAGUATINGA_NORTE("Taguatinga Norte", "Taguatinga"),
        TAGUATINGA_SUL("Taguatinga Sul", "Taguatinga"),
        TAGUATINGA_MANSOES("Taguatinga - Setor de Mansões", "Taguatinga"),

        VARJAO("Varjão"),
        VICENTE_PIRES("Vicente Pires");

        private final String label;
        private final String grupo;

        RegiaoAtendimento(String label) {
            this(label, label);
        }

        RegiaoAtendimento(String label, String grupo) {
            this.label = label;
            this.grupo = grupo;
        }

        public String getLabel() {
            return label;
        }

        public String getGrupo() {
            return grupo;
        }

        /** Chave estável do grupo, sem acento e em maiúsculas (ex.: "Sol Nascente / Pôr do Sol" -> SOL_NASCENTE_POR_DO_SOL). */
        public String getGrupoKey() {
            return chaveDoGrupo(grupo);
        }

        public static String chaveDoGrupo(String grupo) {
            String semAcento = Normalizer.normalize(grupo, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
            return semAcento.toUpperCase().replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
        }

        /** Nomes dos grupos, sem repetir, na ordem em que aparecem no enum. */
        public static List<String> grupos() {
            List<String> grupos = new ArrayList<>();
            for (RegiaoAtendimento r : values()) {
                if (!grupos.contains(r.grupo)) grupos.add(r.grupo);
            }
            return grupos;
        }

        public static boolean grupoExiste(String chave) {
            if (chave == null) return false;
            for (RegiaoAtendimento r : values()) {
                if (r.getGrupoKey().equals(chave)) return true;
            }
            return false;
        }

        /** Converte o nome (ex.: "TAGUATINGA_NORTE") no local; devolve null se for vazio ou não existir. */
        public static RegiaoAtendimento deNome(String nome) {
            if (nome == null || nome.isBlank()) return null;
            try {
                return valueOf(nome.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }
}
