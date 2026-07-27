package com.offerdeman.config;

import com.offerdeman.model.Prestador;
import com.offerdeman.model.Review;
import com.offerdeman.model.User;
import com.offerdeman.repository.PrestadorRepository;
import com.offerdeman.repository.ReviewRepository;
import com.offerdeman.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PrestadorRepository prestadorRepository;
    private final ReviewRepository reviewRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        if (userRepository.count() > 0) return;

        User u1 = userRepository.save(User.builder()
            .name("Carlos Silva")
            .email("carlos@email.com")
            .password(passwordEncoder.encode("123456"))
            .role(User.Role.PRESTADOR)
            .active(true).build());

        User u2 = userRepository.save(User.builder()
            .name("Ana Oliveira")
            .email("ana@email.com")
            .password(passwordEncoder.encode("123456"))
            .role(User.Role.PRESTADOR)
            .active(true).build());

        User u3 = userRepository.save(User.builder()
            .name("João Santos")
            .email("joao@email.com")
            .password(passwordEncoder.encode("123456"))
            .role(User.Role.PRESTADOR)
            .active(true).build());

        User u4 = userRepository.save(User.builder()
            .name("Maria Costa")
            .email("maria@email.com")
            .password(passwordEncoder.encode("123456"))
            .role(User.Role.PRESTADOR)
            .active(true).build());

        User u5 = userRepository.save(User.builder()
            .name("Pedro Almeida")
            .email("pedro@email.com")
            .password(passwordEncoder.encode("123456"))
            .role(User.Role.PRESTADOR)
            .active(true).build());

        Prestador p1 = prestadorRepository.save(Prestador.builder()
            .usuario(u1).categoria(Prestador.Categoria.ELETRICISTA)
            .regiaoAtendimento(Prestador.RegiaoAtendimento.ASA_SUL)
            .cep("70000-010").logradouro("CLS 101, Bloco A")
            .descricao("Eletricista com 10 anos de experiência. Faço instalações, reparos e manutenção elétrica residencial e comercial.")
            .ativo(true).build());

        Prestador p2 = prestadorRepository.save(Prestador.builder()
            .usuario(u2).categoria(Prestador.Categoria.DIARISTA)
            .regiaoAtendimento(Prestador.RegiaoAtendimento.TAGUATINGA)
            .cep("72000-100").logradouro("QNB 12, Casa 5")
            .descricao("Diarista dedicada e eficiente. Realizo limpeza pesada, organização e faxina geral. Atendo com material incluso.")
            .ativo(true).build());

        Prestador p3 = prestadorRepository.save(Prestador.builder()
            .usuario(u3).categoria(Prestador.Categoria.ENCANADOR)
            .regiaoAtendimento(Prestador.RegiaoAtendimento.CEILANDIA)
            .cep("72200-200").logradouro("QNM 5, Conjunto B")
            .descricao("Encanador profissional. Resolvo vazamentos, entupimentos, instalo torneiras e faço reformas hidráulicas.")
            .ativo(true).build());

        Prestador p4 = prestadorRepository.save(Prestador.builder()
            .usuario(u4).categoria(Prestador.Categoria.PINTOR)
            .regiaoAtendimento(Prestador.RegiaoAtendimento.AGUAS_CLARAS)
            .cep("71900-300").logradouro("Rua 12, Lote 8, Apt 201")
            .descricao("Pintora com experiência em paredes, texturas e acabamentos finos. Trabalho com tintas de qualidade e segurança.")
            .ativo(true).build());

        Prestador p5 = prestadorRepository.save(Prestador.builder()
            .usuario(u5).categoria(Prestador.Categoria.OUTROS)
            .regiaoAtendimento(Prestador.RegiaoAtendimento.GUARA)
            .cep("71000-400").logradouro("QE 25, Bloco D, Loja 2")
            .descricao("Serviços gerais: montagem de móveis, pequenos reparos, instalação de prateleiras e quadros. Orçamento sem compromisso.")
            .ativo(true).build());

        // Ghost client users
        User c1 = userRepository.save(User.builder()
            .name("Lucas Mendes").email("lucas@email.com")
            .password(passwordEncoder.encode("123456")).role(User.Role.CONSUMIDOR).active(true).build());
        User c2 = userRepository.save(User.builder()
            .name("Fernanda Rocha").email("fernanda@email.com")
            .password(passwordEncoder.encode("123456")).role(User.Role.CONSUMIDOR).active(true).build());
        User c3 = userRepository.save(User.builder()
            .name("Rafael Lima").email("rafael@email.com")
            .password(passwordEncoder.encode("123456")).role(User.Role.CONSUMIDOR).active(true).build());
        User c4 = userRepository.save(User.builder()
            .name("Juliana Castro").email("juliana@email.com")
            .password(passwordEncoder.encode("123456")).role(User.Role.CONSUMIDOR).active(true).build());
        User c5 = userRepository.save(User.builder()
            .name("Thiago Barbosa").email("thiago@email.com")
            .password(passwordEncoder.encode("123456")).role(User.Role.CONSUMIDOR).active(true).build());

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

        // Reviews for Pedro Almeida (OUTROS)
        reviewRepository.save(Review.builder().prestador(p5).cliente(c5).rating(5)
            .comment("Pedro montou meus móveis de escritório com muita paciência e cuidado. Tudo no lugar certo!").build());
        reviewRepository.save(Review.builder().prestador(p5).cliente(c3).rating(4)
            .comment("Bom profissional, fez reparos gerais aqui em casa. Preço acessível e trabalho bem feito.").build());
    }
}
