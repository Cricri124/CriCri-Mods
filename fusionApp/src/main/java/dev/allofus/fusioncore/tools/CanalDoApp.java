package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.content.SharedPreferences;

import dev.allofus.fusioncore.BuildConfig;
import dev.allofus.fusioncore.R;

/**
 * (06/12/2026, Operação CRICRI BR 2.0, decisão do CriCri: "Play Store estável + APK beta") O canal de atualização do app.
 *
 *  - ESTAVEL: o catálogo assinado de sempre, https://cricribr.com.br/mods/catalogo.json (+ .sig). Nada muda para quem não mexe.
 *  - BETA: um SEGUNDO catálogo assinado com a mesma chave (só o PC do CriCri tem), em /mods/beta/. Traz mods rápidos e, no campo "app",
 *    o APK beta. A parte assinada diz "canal":"beta", e o app recusa um catálogo de outro canal: ninguém consegue servir o beta no
 *    endereço do estável (nem o contrário) para quem não escolheu.
 *
 * O canal padrão e se a pessoa pode trocar vêm de recursos (cricri_canal_padrao, cricri_canal_trocavel), que cada sabor do build
 * sobrescreve (a sessão play-store cuida dos sabores; aqui só se lê). Voltar do beta para o estável: os mods voltam na hora (o catálogo
 * estável é conferido de novo); o APK em si o Android não deixa voltar para uma versão menor, então ele fica até sair um estável maior.
 */
public final class CanalDoApp {
    public static final String ESTAVEL = "estavel";
    public static final String BETA = "beta";

    private static final String PREFS = "cricri_canal";
    private static final String CHAVE = "canal";

    private CanalDoApp() {}

    /** Só os dois nomes conhecidos; qualquer outra coisa vira o estável. */
    public static String normalizar(String canal) {
        return BETA.equals(canal) ? BETA : ESTAVEL;
    }

    /** O canal que vem no build (o sabor pode mudar o recurso). */
    public static String padrao(Context context) {
        return normalizar(context.getString(R.string.cricri_canal_padrao));
    }

    /** Este build deixa a pessoa trocar de canal (o sabor da Play Store pode desligar). */
    public static boolean podeTrocar(Context context) {
        return context.getResources().getBoolean(R.bool.cricri_canal_trocavel) && ModsRemotos.ligado();
    }

    /** O canal em uso: o escolhido (se este build deixa trocar) ou o padrão do build. */
    public static String atual(Context context) {
        String padrao = padrao(context);
        if (!context.getResources().getBoolean(R.bool.cricri_canal_trocavel)) return padrao;
        return normalizar(prefs(context).getString(CHAVE, padrao));
    }

    public static boolean beta(Context context) {
        return BETA.equals(atual(context));
    }

    /**
     * Troca o canal. Devolve false quando nada mudou (mesmo canal, ou o build não deixa). Quem chama confere o site de novo na hora
     * (ModsRemotos.verificar com forcar), para os mods do canal novo descerem.
     */
    public static boolean trocar(Context context, String canal) {
        String novo = normalizar(canal);
        if (!context.getResources().getBoolean(R.bool.cricri_canal_trocavel) || novo.equals(atual(context))) return false;
        prefs(context).edit().putString(CHAVE, novo).apply();
        return true;
    }

    /** Onde ficam os arquivos do canal no site: o estável na raiz dos mods, o beta em beta/. */
    public static String urlDosMods(String canal) {
        return BETA.equals(canal) ? BuildConfig.MODS_URL + "beta/" : BuildConfig.MODS_URL;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
