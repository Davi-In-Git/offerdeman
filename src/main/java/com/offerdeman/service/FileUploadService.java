package com.offerdeman.service;

import com.offerdeman.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

@Service
public class FileUploadService {

    @Value("${upload.dir:uploads}")
    private String uploadDir;

    private Path uploadPath;

    @PostConstruct
    public void init() {
        uploadPath = Paths.get(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(uploadPath);
        } catch (IOException e) {
            throw new RuntimeException("Could not create upload directory: " + uploadPath, e);
        }
    }

    public String saveFile(MultipartFile file) {
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new RuntimeException("Failed to read uploaded file", e);
        }

        String extension = detectImageExtension(content);
        if (extension == null) {
            throw new BusinessException("Apenas imagens JPEG, PNG ou WEBP são permitidas");
        }

        if (".jpg".equals(extension)) {
            // Fotos de celular trazem a localização GPS de onde foram tiradas: a foto de perfil é pública,
            // então isso entregava o endereço da pessoa. Só a orientação (foto em pé/deitada) é mantida.
            content = removerMetadadosJpeg(content);
        }

        String fileName = UUID.randomUUID() + extension;
        Path targetPath = uploadPath.resolve(fileName);
        try {
            Files.write(targetPath, content);
        } catch (IOException e) {
            throw new RuntimeException("Failed to save file: " + fileName, e);
        }
        return "/uploads/" + fileName;
    }

    /**
     * Determines the real image type from its content (magic bytes), ignoring
     * whatever filename/extension/content-type the client claims, since those
     * are trivially spoofable and were previously used as-is to name the
     * stored file.
     */
    private String detectImageExtension(byte[] content) {
        if (matchesSignature(content, 0, 0xFF, 0xD8, 0xFF)) {
            return ".jpg";
        }
        if (matchesSignature(content, 0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return ".png";
        }
        if (matchesSignature(content, 0, 0x52, 0x49, 0x46, 0x46) && matchesSignature(content, 8, 0x57, 0x45, 0x42, 0x50)) {
            return ".webp";
        }
        return null;
    }

    /**
     * Tira do JPEG os blocos de metadados (EXIF com GPS/modelo do celular/data, XMP, IPTC e comentários),
     * sem mexer na imagem em si. Se a foto tinha orientação diferente do normal, devolve um EXIF mínimo só
     * com ela, para a foto não aparecer deitada. Se o arquivo estiver fora do padrão, devolve como veio.
     */
    static byte[] removerMetadadosJpeg(byte[] jpeg) {
        try {
            if (jpeg.length < 4 || (jpeg[0] & 0xFF) != 0xFF || (jpeg[1] & 0xFF) != 0xD8) return jpeg;
            java.io.ByteArrayOutputStream saida = new java.io.ByteArrayOutputStream(jpeg.length);
            java.io.ByteArrayOutputStream segmentos = new java.io.ByteArrayOutputStream(jpeg.length);
            int orientacao = 1;
            int i = 2;
            while (i < jpeg.length) {
                if ((jpeg[i] & 0xFF) != 0xFF) return jpeg; // fora do padrão: não arrisca
                int inicio = i;
                while (i < jpeg.length && (jpeg[i] & 0xFF) == 0xFF) i++; // bytes de preenchimento
                if (i >= jpeg.length) return jpeg;
                int marcador = jpeg[i] & 0xFF;
                i++;
                if (marcador == 0xD9 || (marcador >= 0xD0 && marcador <= 0xD7) || marcador == 0x01) {
                    segmentos.write(jpeg, inicio, i - inicio);
                    if (marcador == 0xD9) break;
                    continue;
                }
                if (i + 2 > jpeg.length) return jpeg;
                int tamanho = ((jpeg[i] & 0xFF) << 8) | (jpeg[i + 1] & 0xFF);
                int fim = i + tamanho;
                if (tamanho < 2 || fim > jpeg.length) return jpeg;
                if (marcador == 0xDA) {
                    // Início dos dados da imagem: daqui até o fim é a foto em si, copia tudo
                    segmentos.write(jpeg, inicio, jpeg.length - inicio);
                    break;
                }
                boolean metadado = marcador == 0xE1 || marcador == 0xED || marcador == 0xFE;
                if (marcador == 0xE1) {
                    int o = lerOrientacaoExif(jpeg, i + 2, fim);
                    if (o > 1) orientacao = o;
                }
                if (!metadado) segmentos.write(jpeg, inicio, fim - inicio);
                i = fim;
            }
            saida.write(0xFF);
            saida.write(0xD8);
            if (orientacao > 1 && orientacao <= 8) saida.write(exifSoComOrientacao(orientacao));
            segmentos.writeTo(saida);
            return saida.toByteArray();
        } catch (RuntimeException | java.io.IOException e) {
            return jpeg;
        }
    }

    /** Lê a tag Orientation (0x0112) do IFD0 de um bloco APP1 "Exif"; 0 se não achar. */
    private static int lerOrientacaoExif(byte[] b, int inicio, int fim) {
        if (fim - inicio < 14 || b[inicio] != 'E' || b[inicio + 1] != 'x' || b[inicio + 2] != 'i'
                || b[inicio + 3] != 'f' || b[inicio + 4] != 0 || b[inicio + 5] != 0) return 0;
        int tiff = inicio + 6;
        boolean littleEndian = b[tiff] == 'I' && b[tiff + 1] == 'I';
        boolean bigEndian = b[tiff] == 'M' && b[tiff + 1] == 'M';
        if (!littleEndian && !bigEndian) return 0;
        long ifd = lerInt(b, tiff + 4, littleEndian);
        int pos = tiff + (int) ifd;
        if (ifd < 8 || pos + 2 > fim) return 0;
        int entradas = lerShort(b, pos, littleEndian);
        for (int k = 0; k < entradas; k++) {
            int e = pos + 2 + k * 12;
            if (e + 12 > fim) return 0;
            if (lerShort(b, e, littleEndian) == 0x0112) return lerShort(b, e + 8, littleEndian);
        }
        return 0;
    }

    private static int lerShort(byte[] b, int p, boolean le) {
        return le ? (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8) : ((b[p] & 0xFF) << 8) | (b[p + 1] & 0xFF);
    }

    private static long lerInt(byte[] b, int p, boolean le) {
        long v = 0;
        for (int k = 0; k < 4; k++) {
            int byteAtual = b[le ? p + 3 - k : p + k] & 0xFF;
            v = (v << 8) | byteAtual;
        }
        return v;
    }

    /** Bloco APP1 "Exif" mínimo (big-endian) com uma única tag: Orientation. */
    private static byte[] exifSoComOrientacao(int orientacao) {
        byte[] tiff = {
            'M', 'M', 0, 42, 0, 0, 0, 8,        // cabeçalho TIFF, IFD0 no byte 8
            0, 1,                               // 1 entrada
            0x01, 0x12, 0, 3, 0, 0, 0, 1,       // tag 0x0112, tipo SHORT, 1 valor
            0, (byte) orientacao, 0, 0,         // valor
            0, 0, 0, 0                          // sem próximo IFD
        };
        int tamanho = 2 + 6 + tiff.length;
        byte[] app1 = new byte[2 + tamanho];
        app1[0] = (byte) 0xFF;
        app1[1] = (byte) 0xE1;
        app1[2] = (byte) (tamanho >> 8);
        app1[3] = (byte) tamanho;
        byte[] exif = {'E', 'x', 'i', 'f', 0, 0};
        System.arraycopy(exif, 0, app1, 4, 6);
        System.arraycopy(tiff, 0, app1, 10, tiff.length);
        return app1;
    }

    private boolean matchesSignature(byte[] content, int offset, int... signature) {
        if (content.length < offset + signature.length) return false;
        for (int i = 0; i < signature.length; i++) {
            if ((content[offset + i] & 0xFF) != signature[i]) return false;
        }
        return true;
    }
}
