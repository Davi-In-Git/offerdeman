package com.offerdeman.config;

import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import com.offerdeman.repository.PrestadorRepository;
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

        prestadorRepository.save(Prestador.builder()
            .usuario(u1).categoria(Prestador.Categoria.ELETRICISTA)
            .regiaoAtendimento(Prestador.RegiaoAtendimento.ASA_SUL)
            .cep("70000-010").logradouro("CLS 101, Bloco A")
            .descricao("Eletricista com 10 anos de experiência. Faço instalações, reparos e manutenção elétrica residencial e comercial.")
            .telefone("(61) 99999-0001").ativo(true).build());

        prestadorRepository.save(Prestador.builder()
            .usuario(u2).categoria(Prestador.Categoria.DIARISTA)
            .regiaoAtendimento(Prestador.RegiaoAtendimento.TAGUATINGA)
            .cep("72000-100").logradouro("QNB 12, Casa 5")
            .descricao("Diarista dedicada e eficiente. Realizo limpeza pesada, organização e faxina geral. Atendo com material incluso.")
            .telefone("(61) 99999-0002").ativo(true).build());

        prestadorRepository.save(Prestador.builder()
            .usuario(u3).categoria(Prestador.Categoria.ENCANADOR)
            .regiaoAtendimento(Prestador.RegiaoAtendimento.CEILANDIA)
            .cep("72200-200").logradouro("QNM 5, Conjunto B")
            .descricao("Encanador profissional. Resolvo vazamentos, entupimentos, instalo torneiras e faço reformas hidráulicas.")
            .telefone("(61) 99999-0003").ativo(true).build());

        prestadorRepository.save(Prestador.builder()
            .usuario(u4).categoria(Prestador.Categoria.PINTOR)
            .regiaoAtendimento(Prestador.RegiaoAtendimento.AGUAS_CLARAS)
            .cep("71900-300").logradouro("Rua 12, Lote 8, Apt 201")
            .descricao("Pintora com experiência em paredes, texturas e acabamentos finos. Trabalho com tintas de qualidade e segurança.")
            .telefone("(61) 99999-0004").ativo(true).build());

        prestadorRepository.save(Prestador.builder()
            .usuario(u5).categoria(Prestador.Categoria.OUTROS)
            .regiaoAtendimento(Prestador.RegiaoAtendimento.GUARA)
            .cep("71000-400").logradouro("QE 25, Bloco D, Loja 2")
            .descricao("Serviços gerais: montagem de móveis, pequenos reparos, instalação de prateleiras e quadros. Orçamento sem compromisso.")
            .telefone("(61) 99999-0005").ativo(true).build());
    }
}
