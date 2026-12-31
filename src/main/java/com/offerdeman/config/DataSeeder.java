package com.offerdeman.config;

import com.offerdeman.model.Agendamento;
import com.offerdeman.model.DisponibilidadePrestador;
import com.offerdeman.model.Conversation;
import com.offerdeman.model.Message;
import com.offerdeman.model.Notification;
import com.offerdeman.model.Pedido;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.Review;
import com.offerdeman.model.User;
import com.offerdeman.repository.ConversationRepository;
import com.offerdeman.repository.AgendamentoRepository;
import com.offerdeman.repository.DisponibilidadePrestadorRepository;
import com.offerdeman.repository.MessageRepository;
import com.offerdeman.repository.NotificationRepository;
import com.offerdeman.repository.PedidoRepository;
import com.offerdeman.repository.PrestadorRepository;
import com.offerdeman.repository.ReviewRepository;
import com.offerdeman.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Dados de teste para desenvolvimento local. Nunca roda no perfil "prod" e pode ser desligado com
 * APP_SEED_ENABLED=false. Os usuários de demonstração usam a senha 123456; a do admin é sorteada
 * (ou vem de SEED_ADMIN_PASSWORD) e aparece no log ao iniciar.
 */
@Slf4j
@Component
@Profile("!prod")
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private static final String SENHA_DEMO = "123456";

    @Value("${app.seed.admin-password:}")
    private String senhaAdminConfigurada;

    private final UserRepository userRepository;
    private final PrestadorRepository prestadorRepository;
    private final ReviewRepository reviewRepository;
    private final PedidoRepository pedidoRepository;
    private final DisponibilidadePrestadorRepository disponibilidadeRepository;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final NotificationRepository notificationRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        if (userRepository.count() > 0) return;

        // Admin de desenvolvimento, só para testar endpoints restritos a ROLE_ADMIN localmente.
        // A senha não fica escrita no código: é sorteada a cada início (ou vem de SEED_ADMIN_PASSWORD).
        String senhaAdmin = senhaAdminConfigurada == null || senhaAdminConfigurada.isBlank()
            ? gerarSenhaAleatoria() : senhaAdminConfigurada;
        userRepository.save(User.builder()
            .name("Admin Offerdeman")
            .email("admin@offerdeman.com")
            .password(passwordEncoder.encode(senhaAdmin))
            .role(User.Role.ROLE_ADMIN)
            .active(true).build());

        User u1 = userRepository.save(User.builder()
            .name("Carlos Silva")
            .email("carlos@email.com")
            .password(passwordEncoder.encode(SENHA_DEMO))
            .role(User.Role.PRESTADOR)
            .active(true).build());

        User u2 = userRepository.save(User.builder()
            .name("Ana Oliveira")
            .email("ana@email.com")
            .password(passwordEncoder.encode(SENHA_DEMO))
            .role(User.Role.PRESTADOR)
            .active(true).build());

        User u3 = userRepository.save(User.builder()
            .name("João Santos")
            .email("joao@email.com")
            .password(passwordEncoder.encode(SENHA_DEMO))
            .role(User.Role.PRESTADOR)
            .active(true).build());

        User u4 = userRepository.save(User.builder()
            .name("Maria Costa")
            .email("maria@email.com")
            .password(passwordEncoder.encode(SENHA_DEMO))
            .role(User.Role.PRESTADOR)
            .active(true).build());

        User u5 = userRepository.save(User.builder()
            .name("Pedro Almeida")
            .email("pedro@email.com")
            .password(passwordEncoder.encode(SENHA_DEMO))
            .role(User.Role.PRESTADOR)
            .active(true).build());

        Prestador p1 = prestadorRepository.save(Prestador.builder()
            .usuario(u1).categoria(Prestador.Categoria.ELETRICISTA)
            // Carlos atende todo o Plano Piloto + Lago Sul e Lago Norte
            .regioesInteiras(setDeChaves("PLANO_PILOTO"))
            .locais(setDeLocais(Prestador.RegiaoAtendimento.LAGO_SUL, Prestador.RegiaoAtendimento.LAGO_NORTE))
            .cep("70000-010").logradouro("CLS 101, Bloco A")
            .descricao("Eletricista com 10 anos de experiência. Faço instalações, reparos e manutenção elétrica residencial e comercial.")
            .precoBase(new BigDecimal("150.00")).unidadePreco(Prestador.UnidadePreco.VISITA)
            .observacaoPreco("Visita com diagnóstico. Material cobrado à parte.")
            .ativo(true).verificado(true).build());

        Prestador p2 = prestadorRepository.save(Prestador.builder()
            .usuario(u2).categoria(Prestador.Categoria.DIARISTA)
            // Ana atende toda Taguatinga + Samambaia Sul e Águas Claras
            .regioesInteiras(setDeChaves("TAGUATINGA"))
            .locais(setDeLocais(Prestador.RegiaoAtendimento.SAMAMBAIA_SUL, Prestador.RegiaoAtendimento.AGUAS_CLARAS))
            .cep("72000-100").logradouro("QNB 12, Casa 5")
            .descricao("Diarista dedicada e eficiente. Realizo limpeza pesada, organização e faxina geral com muito capricho.")
            .precoBase(new BigDecimal("180.00")).unidadePreco(Prestador.UnidadePreco.DIARIA)
            .observacaoPreco("Material de limpeza por conta do cliente.")
            .ativo(true).build());

        Prestador p3 = prestadorRepository.save(Prestador.builder()
            .usuario(u3).categoria(Prestador.Categoria.ENCANADOR)
            // João atende toda Ceilândia + Sol Nascente
            .regioesInteiras(setDeChaves("CEILANDIA"))
            .locais(setDeLocais(Prestador.RegiaoAtendimento.SOL_NASCENTE))
            .cep("72200-200").logradouro("QNM 5, Conjunto B")
            .descricao("Encanador profissional. Resolvo vazamentos, entupimentos, instalo torneiras e faço reformas hidráulicas.")
            .ativo(true).verificado(true).build());

        Prestador p4 = prestadorRepository.save(Prestador.builder()
            .usuario(u4).categoria(Prestador.Categoria.PINTOR)
            // Maria atende só locais específicos: Águas Claras e Guará I/II
            .locais(setDeLocais(Prestador.RegiaoAtendimento.AGUAS_CLARAS,
                Prestador.RegiaoAtendimento.GUARA_I, Prestador.RegiaoAtendimento.GUARA_II))
            .cep("71900-300").logradouro("Rua 12, Lote 8, Apt 201")
            .descricao("Pintora com experiência em paredes, texturas e acabamentos finos. Trabalho com tintas de qualidade e segurança.")
            .precoBase(new BigDecimal("300.00")).unidadePreco(Prestador.UnidadePreco.SERVICO)
            .observacaoPreco("Para um cômodo pequeno. Tinta por conta do cliente.")
            .ativo(true).build());

        Prestador p5 = prestadorRepository.save(Prestador.builder()
            .usuario(u5).categoria(Prestador.Categoria.PINTOR)
            // Pedro atende todo o Distrito Federal
            .atendeTodoDf(true)
            .cep("71000-400").logradouro("QE 25, Bloco D, Loja 2")
            .descricao("Pintor residencial e comercial: paredes, muros, portas e janelas, com acabamento limpo. Orçamento sem compromisso.")
            .precoBase(new BigDecimal("45.00")).unidadePreco(Prestador.UnidadePreco.HORA)
            .observacaoPreco("Mínimo de 2 horas.")
            .ativo(true).build());

        // Ghost client users
        // Cada cliente mora num lugar diferente: assim dá pra ver a busca mostrando só quem atende o local dele
        User c1 = userRepository.save(User.builder()
            .name("Lucas Mendes").email("lucas@email.com").regiao(Prestador.RegiaoAtendimento.TAGUATINGA_NORTE)
            .password(passwordEncoder.encode(SENHA_DEMO)).role(User.Role.CONSUMIDOR).active(true).build());
        User c2 = userRepository.save(User.builder()
            .name("Fernanda Rocha").email("fernanda@email.com").regiao(Prestador.RegiaoAtendimento.ASA_NORTE)
            .password(passwordEncoder.encode(SENHA_DEMO)).role(User.Role.CONSUMIDOR).active(true).build());
        User c3 = userRepository.save(User.builder()
            .name("Rafael Lima").email("rafael@email.com").regiao(Prestador.RegiaoAtendimento.CEILANDIA_NORTE)
            .password(passwordEncoder.encode(SENHA_DEMO)).role(User.Role.CONSUMIDOR).active(true).build());
        User c4 = userRepository.save(User.builder()
            .name("Juliana Castro").email("juliana@email.com").regiao(Prestador.RegiaoAtendimento.AGUAS_CLARAS)
            .password(passwordEncoder.encode(SENHA_DEMO)).role(User.Role.CONSUMIDOR).active(true).build());
        User c5 = userRepository.save(User.builder()
            .name("Thiago Barbosa").email("thiago@email.com").regiao(Prestador.RegiaoAtendimento.SAMAMBAIA_SUL)
            .password(passwordEncoder.encode(SENHA_DEMO)).role(User.Role.CONSUMIDOR).active(true).build());

        // Reviews for Carlos Silva (ELETRICISTA)
        reviewRepository.save(Review.builder().prestador(p1).cliente(c1).rating(5)
            .comment("Excelente profissional! Resolveu meu problema elétrico rapidamente e ainda deu dicas de manutenção. Preço justo.").build());
        reviewRepository.save(Review.builder().prestador(p1).cliente(c3).rating(4)
            .comment("Bom serviço, pontual e educado. Só não dou 5 estrelas porque demorou um pouco pra responder no chat.").build());
        reviewRepository.save(Review.builder().prestador(p1).cliente(c5).rating(5)
            .comment("Contratei para instalar uns lustres novos e ficou perfeito. Super recomendo!").build());
        reviewRepository.save(Review.builder().prestador(p1).cliente(c2).rating(4)
            .comment("Profissional atencioso, explicou tudo antes de fazer. Voltarei a contratar.").build());

        // Reviews for Ana Oliveira (DIARISTA)
        reviewRepository.save(Review.builder().prestador(p2).cliente(c2).rating(5)
            .comment("Ana é uma diarista incrível! Minha casa ficou impecável, tudo organizado e cheiroso. Contratei ela para toda semana.").build());
        reviewRepository.save(Review.builder().prestador(p2).cliente(c4).rating(5)
            .comment("Melhor diarista que já contratei. Muito eficiente e cuidadosa com os objetos.").build());
        reviewRepository.save(Review.builder().prestador(p2).cliente(c1).rating(4)
            .comment("Ótimo trabalho, pontual e muito educada. Recomendo!").build());

        // Reviews for João Santos (ENCANADOR)
        reviewRepository.save(Review.builder().prestador(p3).cliente(c3).rating(3)
            .comment("Resolveu o vazamento, mas o preço ficou um pouco salgado. Serviço ok.").build());
        reviewRepository.save(Review.builder().prestador(p3).cliente(c5).rating(5)
            .comment("João é muito bom! Desentupiu meu banheiro em 30 minutos. Preço justo e trabalho de qualidade.").build());

        // Reviews for Maria Costa (PINTOR)
        reviewRepository.save(Review.builder().prestador(p4).cliente(c4).rating(5)
            .comment("Maria pintou meu apartamento inteiro e ficou lindo! Cores perfeitas, acabamento profissional. Super recomendo.").build());
        reviewRepository.save(Review.builder().prestador(p4).cliente(c1).rating(5)
            .comment("Serviço de primera! Pintura lisa sem marcas, ambiente limpo após o serviço. Nota 10.").build());
        reviewRepository.save(Review.builder().prestador(p4).cliente(c2).rating(4)
            .comment("Muito talentosa! Fez textura na sala e ficou maravilhoso. Só atrasou um dia na entrega.").build());

        // Reviews for Pedro Almeida (PINTOR)
        reviewRepository.save(Review.builder().prestador(p5).cliente(c5).rating(5)
            .comment("Pedro pintou meu escritório com muita paciência e cuidado. Acabamento perfeito!").build());
        reviewRepository.save(Review.builder().prestador(p5).cliente(c3).rating(4)
            .comment("Bom profissional, pintou o quarto e a sala aqui em casa. Preço acessível e trabalho bem feito.").build());

        // Histórico de serviços concluídos (para estimativa de preço)
        // ELETRICISTA em ASA_SUL
        concluirPedido(p1, c1, Prestador.Categoria.ELETRICISTA, Prestador.RegiaoAtendimento.ASA_SUL, "Troca de disjuntor geral", 150);
        concluirPedido(p1, c2, Prestador.Categoria.ELETRICISTA, Prestador.RegiaoAtendimento.ASA_SUL, "Instalação de luminárias", 200);
        concluirPedido(p1, c3, Prestador.Categoria.ELETRICISTA, Prestador.RegiaoAtendimento.ASA_SUL, "Reparo em tomadas", 180);
        concluirPedido(p1, c4, Prestador.Categoria.ELETRICISTA, Prestador.RegiaoAtendimento.ASA_SUL, "Instalação elétrica de cozinha", 250);
        concluirPedido(p1, c5, Prestador.Categoria.ELETRICISTA, Prestador.RegiaoAtendimento.ASA_SUL, "Troca de quadro de distribuição", 220);
        concluirPedido(p1, c1, Prestador.Categoria.ELETRICISTA, Prestador.RegiaoAtendimento.ASA_SUL, "Ponto de energia para ar-condicionado", 300);
        concluirPedido(p1, c2, Prestador.Categoria.ELETRICISTA, Prestador.RegiaoAtendimento.TAGUATINGA_CENTRO, "Reparo em chuveiro", 170);

        // DIARISTA em TAGUATINGA
        concluirPedido(p2, c2, Prestador.Categoria.DIARISTA, Prestador.RegiaoAtendimento.TAGUATINGA_CENTRO, "Faxina geral", 120);
        concluirPedido(p2, c4, Prestador.Categoria.DIARISTA, Prestador.RegiaoAtendimento.TAGUATINGA_CENTRO, "Limpeza pesada pós-obra", 100);
        concluirPedido(p2, c1, Prestador.Categoria.DIARISTA, Prestador.RegiaoAtendimento.TAGUATINGA_CENTRO, "Organização de armários", 140);
        concluirPedido(p2, c5, Prestador.Categoria.DIARISTA, Prestador.RegiaoAtendimento.TAGUATINGA_CENTRO, "Faxina semanal", 110);
        concluirPedido(p2, c3, Prestador.Categoria.DIARISTA, Prestador.RegiaoAtendimento.TAGUATINGA_CENTRO, "Limpeza de cozinha", 130);
        concluirPedido(p2, c1, Prestador.Categoria.DIARISTA, Prestador.RegiaoAtendimento.TAGUATINGA_CENTRO, "Faxina completa", 150);
        concluirPedido(p2, c4, Prestador.Categoria.DIARISTA, Prestador.RegiaoAtendimento.GUARA_I, "Faxina geral", 125);

        // ENCANADOR em CEILANDIA
        concluirPedido(p3, c3, Prestador.Categoria.ENCANADOR, Prestador.RegiaoAtendimento.CEILANDIA_CENTRO, "Conserto de vazamento", 180);
        concluirPedido(p3, c5, Prestador.Categoria.ENCANADOR, Prestador.RegiaoAtendimento.CEILANDIA_CENTRO, "Desentupimento de banheiro", 250);
        concluirPedido(p3, c1, Prestador.Categoria.ENCANADOR, Prestador.RegiaoAtendimento.CEILANDIA_CENTRO, "Troca de torneira", 200);
        concluirPedido(p3, c2, Prestador.Categoria.ENCANADOR, Prestador.RegiaoAtendimento.CEILANDIA_CENTRO, "Instalação de aquecedor", 350);
        concluirPedido(p3, c4, Prestador.Categoria.ENCANADOR, Prestador.RegiaoAtendimento.CEILANDIA_CENTRO, "Reforma hidráulica de banheiro", 300);
        concluirPedido(p3, c5, Prestador.Categoria.ENCANADOR, Prestador.RegiaoAtendimento.CEILANDIA_CENTRO, "Desentupimento de pia", 400);
        concluirPedido(p3, c1, Prestador.Categoria.ENCANADOR, Prestador.RegiaoAtendimento.ASA_SUL, "Conserto de vazamento", 220);

        // PINTOR em AGUAS_CLARAS
        concluirPedido(p4, c4, Prestador.Categoria.PINTOR, Prestador.RegiaoAtendimento.AGUAS_CLARAS, "Pintura de sala", 150);
        concluirPedido(p4, c1, Prestador.Categoria.PINTOR, Prestador.RegiaoAtendimento.AGUAS_CLARAS, "Pintura completa de apartamento", 300);
        concluirPedido(p4, c2, Prestador.Categoria.PINTOR, Prestador.RegiaoAtendimento.AGUAS_CLARAS, "Textura em parede", 250);
        concluirPedido(p4, c5, Prestador.Categoria.PINTOR, Prestador.RegiaoAtendimento.AGUAS_CLARAS, "Pintura de quartos", 400);
        concluirPedido(p4, c3, Prestador.Categoria.PINTOR, Prestador.RegiaoAtendimento.AGUAS_CLARAS, "Pintura de fachada", 350);
        concluirPedido(p4, c1, Prestador.Categoria.PINTOR, Prestador.RegiaoAtendimento.AGUAS_CLARAS, "Pintura de cozinha e banheiro", 500);
        concluirPedido(p4, c2, Prestador.Categoria.PINTOR, Prestador.RegiaoAtendimento.TAGUATINGA_CENTRO, "Pintura de sala", 180);

        // PINTOR (Pedro) em GUARA
        concluirPedido(p5, c5, Prestador.Categoria.PINTOR, Prestador.RegiaoAtendimento.GUARA_I, "Pintura de quarto", 200);
        concluirPedido(p5, c3, Prestador.Categoria.PINTOR, Prestador.RegiaoAtendimento.GUARA_I, "Pintura de muro", 180);
        concluirPedido(p5, c1, Prestador.Categoria.PINTOR, Prestador.RegiaoAtendimento.GUARA_I, "Pintura de portas e janelas", 120);
        concluirPedido(p5, c2, Prestador.Categoria.PINTOR, Prestador.RegiaoAtendimento.GUARA_I, "Textura em sala", 250);
        concluirPedido(p5, c4, Prestador.Categoria.PINTOR, Prestador.RegiaoAtendimento.GUARA_I, "Retoque de paredes", 130);
        concluirPedido(p5, c5, Prestador.Categoria.PINTOR, Prestador.RegiaoAtendimento.GUARA_I, "Pintura de varanda", 160);
        concluirPedido(p5, c1, Prestador.Categoria.PINTOR, Prestador.RegiaoAtendimento.ASA_NORTE, "Pintura de apartamento pequeno", 450);

        // Disponibilidade padrão (2ª a sábado, das 08:00 às 18:00)
        for (Prestador p : new Prestador[]{p1, p2, p3, p4, p5}) {
            salvarDisponibilidadePadrao(p);
        }

        // Conversas com mensagens para calcular o tempo médio de resposta
        Conversation conv1 = conversationRepository.save(Conversation.builder().cliente(c1).prestador(p1).build());
        mensagem(conv1, c1, 300, "Olá Carlos, preciso trocar o disjuntor geral do apartamento. Você pode me ajudar?");
        mensagem(conv1, u1, 290, "Oi Lucas! Claro que sim. Consigo passar amanhã de manhã para avaliar.");
        mensagem(conv1, c1, 280, "Perfeito! Pode adiantar o valor?");
        mensagem(conv1, u1, 270, "Trabalho com R$ 180, incluindo material básico. Tudo certo?");

        Conversation conv2 = conversationRepository.save(Conversation.builder().cliente(c2).prestador(p1).build());
        mensagem(conv2, c2, 1500, "Bom dia! Preciso instalar luminárias na sala.");
        mensagem(conv2, u1, 1410, "Bom dia, Fernanda! Tenho disponibilidade nesta semana.");

        Conversation conv3 = conversationRepository.save(Conversation.builder().cliente(c2).prestador(p2).build());
        mensagem(conv3, c2, 600, "Ana, você faz faxina em Taguatinga?");
        mensagem(conv3, u2, 595, "Faço sim! Atendo lá toda terça e sexta.");
        mensagem(conv3, c2, 580, "Ótimo! Pode vir sexta?");
        mensagem(conv3, u2, 565, "Com certeza! Já anoto aqui.");

        Conversation conv4 = conversationRepository.save(Conversation.builder().cliente(c3).prestador(p3).build());
        mensagem(conv4, c3, 90, "João, tenho um vazamento embaixo da pia. Pode vir hoje?");
        mensagem(conv4, u3, 88, "Pode sim, estou a caminho!");

        Conversation conv5 = conversationRepository.save(Conversation.builder().cliente(c4).prestador(p4).build());
        mensagem(conv5, c4, 2000, "Maria, quanto você cobra para pintar uma sala de 15m²?");
        mensagem(conv5, u4, 1760, "Olá! Para esse tamanho ficaria R$ 220.");

        Conversation conv6 = conversationRepository.save(Conversation.builder().cliente(c5).prestador(p5).build());
        mensagem(conv6, c5, 50, "Pedro, você pinta varanda?");
        mensagem(conv6, u5, 45, "Pinto sim! Posso passar amanhã para ver o tamanho.");
        mensagem(conv6, c5, 40, "Beleza. Quanto fica?");
        mensagem(conv6, u5, 33, "Para uma varanda pequena, R$ 160 com material por minha conta.");

        // Notificações de exemplo
        notificationRepository.save(Notification.builder().usuario(u1).tipo("MENSAGEM")
            .mensagem("Lucas Mendes enviou uma nova mensagem")
            .link("/pages/chat.html?conversa=" + conv1.getId()).lida(false).build());
        notificationRepository.save(Notification.builder().usuario(u2).tipo("AGENDAMENTO")
            .mensagem("Você tem um novo agendamento pendente de confirmação")
            .link("/pages/agendamentos.html").lida(false).build());
        notificationRepository.save(Notification.builder().usuario(c1).tipo("PROPOSTA")
            .mensagem("Carlos Silva enviou uma proposta para o seu pedido")
            .link("/pages/propostas.html").lida(false).build());
        notificationRepository.save(Notification.builder().usuario(u3).tipo("MENSAGEM")
            .mensagem("Rafael Lima enviou uma nova mensagem")
            .link("/pages/chat.html?conversa=" + conv4.getId()).lida(true).build());

        criarDavi();

        // Por último: antes disso, o SQL dos dados de teste empurrava o quadro para fora do terminal
        log.warn("\n==============================================================\n"
            + " CONTA DE ADMIN DE TESTE (só desenvolvimento)\n"
            + "   e-mail: admin@offerdeman.com\n"
            + "   senha:  {}\n"
            + "==============================================================", senhaAdmin);
    }

    /**
     * Davi: profissional com muito histórico, para ver o painel cheio. São 60 serviços concluídos no último ano
     * (um a cada 6 dias, sem domingos), somando R$ 52.876,00. Os clientes são só dele, para não encher a agenda
     * das outras contas de teste.
     */
    private void criarDavi() {
        String senha = passwordEncoder.encode(SENHA_DEMO);
        User usuario = userRepository.save(User.builder()
            .name("Davi").email("davi@email.com").password(senha)
            .role(User.Role.PRESTADOR).active(true).build());
        Prestador davi = prestadorRepository.save(Prestador.builder()
            .usuario(usuario).categoria(Prestador.Categoria.PEDREIRO)
            .atendeTodoDf(true)
            .cep("70000-010").logradouro("CLS 101, Bloco B")
            .descricao("Pedreiro para reformas, pisos, muros, reboco e pequenos reparos. Trabalho organizado, com prazo combinado e obra limpa no final.")
            .precoBase(new BigDecimal("350.00")).unidadePreco(Prestador.UnidadePreco.DIARIA)
            .observacaoPreco("Material por conta do cliente.")
            .ativo(true).build());
        salvarDisponibilidadePadrao(davi);

        String[] nomes = {"Beatriz Nunes", "Marcos Vieira", "Camila Duarte", "Roberto Farias", "Patrícia Gomes", "Gustavo Reis",
            "Larissa Pinto", "Eduardo Moraes", "Renata Lopes", "Felipe Cardoso", "Sônia Batista", "André Tavares"};
        User[] clientes = new User[nomes.length];
        for (int i = 0; i < nomes.length; i++) {
            clientes[i] = userRepository.save(User.builder()
                .name(nomes[i]).email("cliente" + (i + 1) + "@email.com").regiao(Prestador.RegiaoAtendimento.ASA_SUL)
                .password(senha).role(User.Role.CONSUMIDOR).active(true).build());
        }

        String[] comentarios = {
            "Refez o piso da cozinha em dois dias e deixou tudo limpo.",
            "Muito caprichoso, o muro ficou reto e bem acabado.",
            "Cumpriu o prazo e o valor combinado.",
            "Bom trabalho no reboco, só atrasou um pouco no primeiro dia.",
            "Reformou nosso banheiro inteiro. Ficou excelente!",
            "Explicou cada etapa da obra e ajudou a escolher o material.",
            "Educado, pontual e organizado.",
            "Já é a segunda reforma que faço com ele.",
            "Resolveu uma infiltração que outros não conseguiram.",
            "Assentou o porcelanato da sala com perfeição.",
            "Serviço bem feito, recomendo.",
            "Fez a calçada e a rampa da garagem. Muito bom!"};

        // somam 13.219; repetidos 4 vezes dão os 60 serviços e os R$ 52.876
        int[] valores = {350, 480, 1200, 620, 890, 1500, 750, 430, 980, 1350, 560, 1100, 820, 690, 1499};
        LocalDate hoje = com.offerdeman.service.AntiFuroRegras.agora().toLocalDate();
        for (int i = 0; i < valores.length * 4; i++) {
            LocalDate dia = hoje.minusDays(2 + i * 6L);
            if (dia.getDayOfWeek() == DayOfWeek.SUNDAY) dia = dia.minusDays(1);
            LocalTime inicio = LocalTime.of(8 + i % 8, 0);
            Agendamento servico = agendamentoRepository.save(Agendamento.builder()
                .prestador(davi).cliente(clientes[i % clientes.length])
                .data(dia).horaInicio(inicio).horaFim(inicio.plusHours(1))
                .status(Agendamento.Status.CONCLUIDO)
                .prestadorCompareceu(true).clienteCompareceu(true)
                .valorCombinado(BigDecimal.valueOf(valores[i % valores.length])).build());
            if (i < comentarios.length) {
                reviewRepository.save(Review.builder().prestador(davi).cliente(servico.getCliente()).agendamento(servico)
                    .rating(i == 3 ? 4 : 5).comment(comentarios[i]).build());
            }
        }
    }

    // 2ª a sábado, das 08:00 às 18:00
    private void salvarDisponibilidadePadrao(Prestador p) {
        for (int dia = 1; dia <= 6; dia++) {
            disponibilidadeRepository.save(DisponibilidadePrestador.builder()
                .prestador(p)
                .diaSemana(dia)
                .horaInicio(LocalTime.of(8, 0))
                .horaFim(LocalTime.of(18, 0))
                .build());
        }
    }

    // 16 caracteres sem símbolos nem letras confundíveis (0/O, 1/l/I), fáceis de copiar do log
    private static String gerarSenhaAleatoria() {
        String alfabeto = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        SecureRandom sorteio = new SecureRandom();
        StringBuilder senha = new StringBuilder();
        for (int i = 0; i < 16; i++) senha.append(alfabeto.charAt(sorteio.nextInt(alfabeto.length())));
        return senha.toString();
    }

    private static Set<String> setDeChaves(String... chaves) {
        return new LinkedHashSet<>(Arrays.asList(chaves));
    }

    private static Set<Prestador.RegiaoAtendimento> setDeLocais(Prestador.RegiaoAtendimento... locais) {
        return new LinkedHashSet<>(Arrays.asList(locais));
    }

    private void mensagem(Conversation conversa, User sender, int minutosAtras, String conteudo) {
        messageRepository.save(Message.builder()
            .conversation(conversa)
            .sender(sender)
            .content(conteudo)
            .timestamp(com.offerdeman.service.AntiFuroRegras.agora().minusMinutes(minutosAtras))
            .build());
    }

    private void concluirPedido(Prestador prestador, User cliente, Prestador.Categoria categoria,
                                Prestador.RegiaoAtendimento regiao, String descricao, int valor) {
        pedidoRepository.save(Pedido.builder()
            .cliente(cliente)
            .prestador(prestador)
            .categoria(categoria)
            .regiao(regiao)
            .descricao(descricao)
            .status(Pedido.Status.CONCLUIDO)
            .valor(java.math.BigDecimal.valueOf(valor))
            .build());
    }
}
