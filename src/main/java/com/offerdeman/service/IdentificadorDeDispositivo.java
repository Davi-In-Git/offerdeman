package com.offerdeman.service;

import com.offerdeman.model.SessaoDispositivo.Tipo;

/**
 * Descobre sistema e navegador pelo User-Agent (regras puras). O que não é reconhecido fica "desconhecido".
 * Limites do próprio navegador: iPad recente se apresenta como Mac, e Brave como Chrome.
 */
public final class IdentificadorDeDispositivo {

    private IdentificadorDeDispositivo() {}

    public record Dispositivo(Tipo tipo, String sistema, String navegador) {}

    public static Dispositivo identificar(String userAgent) {
        String ua = userAgent == null ? "" : userAgent;
        String navegador = navegador(ua);
        if (ua.contains("iPhone")) return new Dispositivo(Tipo.CELULAR, "iPhone", navegador);
        if (ua.contains("iPad")) return new Dispositivo(Tipo.TABLET, "iPad", navegador);
        if (ua.contains("Android")) {
            return new Dispositivo(ua.contains("Mobile") ? Tipo.CELULAR : Tipo.TABLET, "Android", navegador);
        }
        if (ua.contains("Windows NT")) return new Dispositivo(Tipo.COMPUTADOR, "Windows", navegador);
        if (ua.contains("Macintosh")) return new Dispositivo(Tipo.COMPUTADOR, "Mac", navegador);
        if (ua.contains("CrOS")) return new Dispositivo(Tipo.COMPUTADOR, "ChromeOS", navegador);
        if (ua.contains("Linux")) return new Dispositivo(Tipo.COMPUTADOR, "Linux", navegador);
        return new Dispositivo(Tipo.DESCONHECIDO, "Dispositivo desconhecido", navegador);
    }

    // A ordem importa: Edge, Opera e Samsung também dizem "Chrome", e quase todos dizem "Safari"
    private static String navegador(String ua) {
        if (ua.contains("Instagram")) return "Instagram";
        if (ua.contains("FBAN") || ua.contains("FBAV")) return "Facebook";
        if (ua.contains("Edg/") || ua.contains("EdgA/") || ua.contains("EdgiOS/")) return "Edge";
        if (ua.contains("OPR/") || ua.contains("OPT/")) return "Opera";
        if (ua.contains("SamsungBrowser/")) return "Samsung Internet";
        if (ua.contains("Firefox/") || ua.contains("FxiOS/")) return "Firefox";
        if (ua.contains("Chrome/") || ua.contains("CriOS/")) return "Chrome";
        if (ua.contains("Version/") && ua.contains("Safari/")) return "Safari";
        return "Navegador desconhecido";
    }
}
