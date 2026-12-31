package com.offerdeman.model;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * Grava cada enum das entidades como texto simples (o nome da constante, igual ao antigo
 * {@code @Enumerated(EnumType.STRING)}).
 *
 * <p>Por que não usar {@code @Enumerated}: no Hibernate 6 ele cria no Postgres uma restrição
 * {@code CHECK (coluna in ('A','B',...))} com os valores de hoje, e o {@code ddl-auto: update} nunca atualiza
 * essa restrição. Aí, ao acrescentar um serviço ou um local no enum (o jeito previsto de fazer isso), gravar o
 * valor novo dava erro no banco. Com estes conversores a coluna é um varchar comum, sem lista fixa.
 * Todos têm {@code autoApply = true}: valem sozinhos para qualquer campo do tipo, inclusive coleções.
 * Ao criar um enum novo numa entidade, acrescente o conversor dele aqui (e não use {@code @Enumerated}).
 */
public final class ConversoresDeEnum {

    private ConversoresDeEnum() {
    }

    public abstract static class EnumComoTexto<E extends Enum<E>> implements AttributeConverter<E, String> {

        private final Class<E> tipo;

        protected EnumComoTexto(Class<E> tipo) {
            this.tipo = tipo;
        }

        @Override
        public String convertToDatabaseColumn(E valor) {
            return valor == null ? null : valor.name();
        }

        @Override
        public E convertToEntityAttribute(String texto) {
            return texto == null ? null : Enum.valueOf(tipo, texto);
        }
    }

    @Converter(autoApply = true)
    public static class CategoriaConverter extends EnumComoTexto<Prestador.Categoria> {
        public CategoriaConverter() { super(Prestador.Categoria.class); }
    }

    @Converter(autoApply = true)
    public static class RegiaoAtendimentoConverter extends EnumComoTexto<Prestador.RegiaoAtendimento> {
        public RegiaoAtendimentoConverter() { super(Prestador.RegiaoAtendimento.class); }
    }

    @Converter(autoApply = true)
    public static class UnidadePrecoConverter extends EnumComoTexto<Prestador.UnidadePreco> {
        public UnidadePrecoConverter() { super(Prestador.UnidadePreco.class); }
    }

    @Converter(autoApply = true)
    public static class RoleConverter extends EnumComoTexto<User.Role> {
        public RoleConverter() { super(User.Role.class); }
    }

    @Converter(autoApply = true)
    public static class AgendamentoStatusConverter extends EnumComoTexto<Agendamento.Status> {
        public AgendamentoStatusConverter() { super(Agendamento.Status.class); }
    }

    @Converter(autoApply = true)
    public static class PedidoStatusConverter extends EnumComoTexto<Pedido.Status> {
        public PedidoStatusConverter() { super(Pedido.Status.class); }
    }

    @Converter(autoApply = true)
    public static class PropostaStatusConverter extends EnumComoTexto<Proposta.Status> {
        public PropostaStatusConverter() { super(Proposta.Status.class); }
    }

    @Converter(autoApply = true)
    public static class VideoCallStatusConverter extends EnumComoTexto<VideoCall.Status> {
        public VideoCallStatusConverter() { super(VideoCall.Status.class); }
    }

    @Converter(autoApply = true)
    public static class AlertaConverter extends EnumComoTexto<Message.Alerta> {
        public AlertaConverter() { super(Message.Alerta.class); }
    }

    @Converter(autoApply = true)
    public static class MotivoDenunciaConverter extends EnumComoTexto<DenunciaConversa.Motivo> {
        public MotivoDenunciaConverter() { super(DenunciaConversa.Motivo.class); }
    }

    @Converter(autoApply = true)
    public static class StatusDenunciaConverter extends EnumComoTexto<DenunciaConversa.Status> {
        public StatusDenunciaConverter() { super(DenunciaConversa.Status.class); }
    }

    @Converter(autoApply = true)
    public static class TipoChamadoSuporteConverter extends EnumComoTexto<ChamadoSuporte.Tipo> {
        public TipoChamadoSuporteConverter() { super(ChamadoSuporte.Tipo.class); }
    }

    @Converter(autoApply = true)
    public static class StatusChamadoSuporteConverter extends EnumComoTexto<ChamadoSuporte.Status> {
        public StatusChamadoSuporteConverter() { super(ChamadoSuporte.Status.class); }
    }

    @Converter(autoApply = true)
    public static class TipoDispositivoConverter extends EnumComoTexto<SessaoDispositivo.Tipo> {
        public TipoDispositivoConverter() { super(SessaoDispositivo.Tipo.class); }
    }
}
