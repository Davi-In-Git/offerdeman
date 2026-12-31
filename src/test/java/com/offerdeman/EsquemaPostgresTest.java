package com.offerdeman;

import com.offerdeman.model.AdminAuditLog;
import com.offerdeman.model.Agendamento;
import com.offerdeman.model.ChamadoSuporte;
import com.offerdeman.model.Conversation;
import com.offerdeman.model.ConversoresDeEnum;
import com.offerdeman.model.DenunciaConversa;
import com.offerdeman.model.DisponibilidadePrestador;
import com.offerdeman.model.Favorito;
import com.offerdeman.model.MensagemSuporte;
import com.offerdeman.model.Message;
import com.offerdeman.model.Notification;
import com.offerdeman.model.Pedido;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.Proposta;
import com.offerdeman.model.Review;
import com.offerdeman.model.SessaoDispositivo;
import com.offerdeman.model.User;
import com.offerdeman.model.VideoCall;
import jakarta.persistence.Converter;
import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.tool.schema.spi.DelayedDropRegistryNotAvailableImpl;
import org.hibernate.tool.schema.spi.SchemaManagementToolCoordinator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.orm.jpa.hibernate.SpringImplicitNamingStrategy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Gera o esquema que o Hibernate criaria num Postgres (perfil prod, ddl-auto update), sem precisar de banco,
 * e confere o que já deu problema. O script fica em target/esquema-postgres.sql para quem quiser ler.
 */
class EsquemaPostgresTest {

    static final List<Class<?>> ENTIDADES = List.of(AdminAuditLog.class, Agendamento.class, ChamadoSuporte.class,
        Conversation.class, DenunciaConversa.class, DisponibilidadePrestador.class, Favorito.class,
        MensagemSuporte.class, Message.class, Notification.class, Pedido.class, Prestador.class, Proposta.class,
        Review.class, SessaoDispositivo.class, User.class, VideoCall.class);

    static StandardServiceRegistry registro;
    static String ddl;

    @BeforeAll
    static void gerar() throws Exception {
        registro = new StandardServiceRegistryBuilder()
            .applySetting("hibernate.dialect", PostgreSQLDialect.class.getName())
            .applySetting("hibernate.boot.allow_jdbc_metadata_access", "false")
            // mesmos nomes de tabela/coluna que o Spring Boot usa
            .applySetting("hibernate.physical_naming_strategy", CamelCaseToUnderscoresNamingStrategy.class.getName())
            .applySetting("hibernate.implicit_naming_strategy", SpringImplicitNamingStrategy.class.getName())
            .build();
        MetadataSources fontes = new MetadataSources(registro);
        ENTIDADES.forEach(fontes::addAnnotatedClass);
        for (Class<?> c : ConversoresDeEnum.class.getDeclaredClasses()) {
            if (c.isAnnotationPresent(Converter.class)) fontes.addAnnotatedClass(c);
        }
        Metadata metadata = fontes.buildMetadata();

        Path arquivo = Path.of("target", "esquema-postgres.sql");
        Files.createDirectories(arquivo.getParent());
        Files.deleteIfExists(arquivo);
        // Geração de esquema padrão do JPA, só para arquivo (nada é executado em banco)
        Map<String, Object> config = new HashMap<>(registro.getService(org.hibernate.engine.config.spi.ConfigurationService.class).getSettings());
        config.put("jakarta.persistence.schema-generation.database.action", "none");
        config.put("jakarta.persistence.schema-generation.scripts.action", "create");
        config.put("jakarta.persistence.schema-generation.scripts.create-target", arquivo.toString());
        config.put("hibernate.format_sql", "true");
        config.put("hibernate.hbm2ddl.delimiter", ";");
        SchemaManagementToolCoordinator.process(metadata, registro, config, DelayedDropRegistryNotAvailableImpl.INSTANCE);
        ddl = Files.readString(arquivo).toLowerCase();
    }

    @AfterAll
    static void fechar() {
        StandardServiceRegistryBuilder.destroy(registro);
    }

    @Test
    void chavesSaoUuidDoPostgres() {
        // "BINARY(16)" (usado no Spring Boot 2) nem existe no Postgres: o perfil prod não criava as tabelas
        assertFalse(ddl.contains("binary"), ddl);
        assertTrue(Pattern.compile("create table users \\(\\s*id uuid not null").matcher(ddl).find(), ddl);
        assertTrue(Pattern.compile("create table favoritos \\(\\s*id uuid not null").matcher(ddl).find(), ddl);
        assertTrue(Pattern.compile("create table admin_audit_logs \\(\\s*id uuid not null").matcher(ddl).find(), ddl);
        assertTrue(Pattern.compile("create table denuncias_conversa \\(\\s*id uuid not null").matcher(ddl).find(), ddl);
        assertTrue(Pattern.compile("create table chamados_suporte \\(\\s*id uuid not null").matcher(ddl).find(), ddl);
        assertTrue(Pattern.compile("create table mensagens_suporte \\(\\s*id uuid not null").matcher(ddl).find(), ddl);
        assertTrue(Pattern.compile("prestador_id uuid not null").matcher(ddl).find(), ddl);
    }

    @Test
    void colunasDeEnumNaoTemListaFixaDeValores() {
        // Com @Enumerated o Hibernate 6 criaria "check (categoria in ('DIARISTA',...))", que o ddl-auto update
        // nunca atualiza: um serviço ou local novo no enum dava erro ao gravar. Ver ConversoresDeEnum.
        Matcher m = Pattern.compile("check \\([a-z_]+ in \\(").matcher(ddl);
        assertFalse(m.find(), "restrição com lista de valores de enum no esquema:\n" + ddl);
        assertTrue(Pattern.compile("categoria varchar\\(").matcher(ddl).find(), ddl);
        assertTrue(Pattern.compile("local_atendimento varchar\\(50\\)").matcher(ddl).find(), ddl);
        assertTrue(Pattern.compile("role varchar\\(").matcher(ddl).find(), ddl);
    }
}
