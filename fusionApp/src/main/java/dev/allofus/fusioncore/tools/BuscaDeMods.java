package dev.allofus.fusioncore.tools;

import java.text.Normalizer;
import java.util.Locale;

/** Busca local; não cria rota nem depende da grafia dos acentos. */
public final class BuscaDeMods {
    private BuscaDeMods() { }
    public static String normalizar(String texto) {
        return Normalizer.normalize(texto == null ? "" : texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).trim();
    }
}
