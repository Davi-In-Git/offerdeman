package com.offerdeman.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Horários da agenda (o laço que travava o servidor) e limpeza dos dados escondidos das fotos. */
class HorariosEFotosTest {

    private static LocalTime h(String t) {
        return LocalTime.parse(t);
    }

    // ---------------- agenda ----------------

    @Test
    @Timeout(2)
    void faixaQueTerminaPertoDaMeiaNoiteNaoTravaMais() {
        // Antes: 23:00 + 1 h = 00:00, que "parece" antes de 23:30, e o laço nunca acabava
        assertEquals(List.of(h("18:00"), h("19:00"), h("20:00"), h("21:00"), h("22:00")),
            DisponibilidadeService.iniciosDeAtendimento(h("18:00"), h("23:30")));
        assertEquals(List.of(h("22:30")), DisponibilidadeService.iniciosDeAtendimento(h("22:30"), h("23:59")));
        assertEquals(List.of(), DisponibilidadeService.iniciosDeAtendimento(h("23:00"), h("23:59")));
    }

    @Test
    void faixaNormalGeraUmHorarioPorHora() {
        List<LocalTime> inicios = DisponibilidadeService.iniciosDeAtendimento(h("08:00"), h("18:00"));
        assertEquals(10, inicios.size());
        assertEquals(h("08:00"), inicios.get(0));
        assertEquals(h("17:00"), inicios.get(9));
        assertEquals(List.of(), DisponibilidadeService.iniciosDeAtendimento(h("08:00"), h("08:30")));
        assertEquals(List.of(), DisponibilidadeService.iniciosDeAtendimento(null, h("08:30")));
    }

    // ---------------- fotos ----------------

    private static byte[] segmento(int marcador, byte[] conteudo) {
        int tamanho = conteudo.length + 2;
        byte[] s = new byte[4 + conteudo.length];
        s[0] = (byte) 0xFF;
        s[1] = (byte) marcador;
        s[2] = (byte) (tamanho >> 8);
        s[3] = (byte) tamanho;
        System.arraycopy(conteudo, 0, s, 4, conteudo.length);
        return s;
    }

    /** EXIF (little-endian, como o de muitos celulares) com Orientation e um texto que simula o GPS. */
    private static byte[] exif(int orientacao) {
        byte[] tiff = {
            'I', 'I', 42, 0, 8, 0, 0, 0,
            1, 0,
            0x12, 0x01, 3, 0, 1, 0, 0, 0, (byte) orientacao, 0, 0, 0,
            0, 0, 0, 0
        };
        byte[] gps = "GPS -15.7942 -47.8822 Brasilia".getBytes(StandardCharsets.US_ASCII);
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.writeBytes(new byte[]{'E', 'x', 'i', 'f', 0, 0});
        b.writeBytes(tiff);
        b.writeBytes(gps);
        return b.toByteArray();
    }

    private static byte[] jpeg(byte[]... partes) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(0xFF);
        b.write(0xD8);
        for (byte[] p : partes) b.writeBytes(p);
        return b.toByteArray();
    }

    private static final byte[] TABELA = segmento(0xDB, new byte[]{1, 2, 3, 4});
    private static final byte[] INICIO_IMAGEM_E_DADOS = {
        (byte) 0xFF, (byte) 0xDA, 0, 4, 9, 9, 0x11, 0x22, (byte) 0xFF, 0x00, 0x33, (byte) 0xFF, (byte) 0xD9
    };

    private static boolean contem(byte[] tudo, byte[] trecho) {
        outer:
        for (int i = 0; i + trecho.length <= tudo.length; i++) {
            for (int j = 0; j < trecho.length; j++) if (tudo[i + j] != trecho[j]) continue outer;
            return true;
        }
        return false;
    }

    @Test
    void fotoPerdeOGpsEMantemAOrientacaoEAImagem() {
        byte[] original = jpeg(
            segmento(0xE0, "JFIF\0".getBytes(StandardCharsets.US_ASCII)),
            segmento(0xE1, exif(6)),
            segmento(0xFE, "comentario com nome".getBytes(StandardCharsets.US_ASCII)),
            TABELA,
            INICIO_IMAGEM_E_DADOS);

        byte[] limpo = FileUploadService.removerMetadadosJpeg(original);

        assertFalse(contem(limpo, "GPS".getBytes(StandardCharsets.US_ASCII)), "a localização sumiu");
        assertFalse(contem(limpo, "comentario".getBytes(StandardCharsets.US_ASCII)), "o comentário sumiu");
        assertTrue(contem(limpo, "JFIF".getBytes(StandardCharsets.US_ASCII)));
        assertTrue(contem(limpo, TABELA), "tabelas da imagem ficam");
        assertTrue(contem(limpo, INICIO_IMAGEM_E_DADOS), "os dados da imagem ficam intactos");
        // EXIF novo, mínimo, só com a orientação 6 (foto "em pé")
        assertTrue(contem(limpo, new byte[]{0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, 6}));
        assertEquals((byte) 0xFF, limpo[0]);
        assertEquals((byte) 0xD8, limpo[1]);
    }

    @Test
    void fotoSemOrientacaoEspecialFicaSemExifNenhum() {
        byte[] original = jpeg(segmento(0xE1, exif(1)), TABELA, INICIO_IMAGEM_E_DADOS);
        byte[] limpo = FileUploadService.removerMetadadosJpeg(original);
        assertFalse(contem(limpo, "Exif".getBytes(StandardCharsets.US_ASCII)));
        assertArrayEquals(jpeg(TABELA, INICIO_IMAGEM_E_DADOS), limpo);
    }

    @Test
    void arquivoForaDoPadraoVoltaComoVeio() {
        byte[] estranho = {(byte) 0xFF, (byte) 0xD8, 0x12, 0x34, 0x56};
        assertArrayEquals(estranho, FileUploadService.removerMetadadosJpeg(estranho));
        byte[] cortado = jpeg(new byte[]{(byte) 0xFF, (byte) 0xE1, 0x10});
        assertArrayEquals(cortado, FileUploadService.removerMetadadosJpeg(cortado));
    }
}
