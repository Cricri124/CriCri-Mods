package dev.allofus.fusioncore;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import dev.allofus.fusioncore.inicio.EstadoDoInicio;

/**
 * (23/12, ele: "faz um botao NAO SEI OQ EU FAÇO que redireciona pro exato video de tutorial pro exato momento que eu explico isso") O vídeo que
 * ensina, aberto na parte do passo em que a pessoa está. A página é nossa e sabe qual é o vídeo e o tempo de cada parte: trocar o vídeo não
 * pede versão nova do app.
 */
final class Tutorial {
    private Tutorial() {}

    static final String INSTALAR = "instalar", LOGIN = "login", LINK = "link", CONTA = "conta", MODS = "mods", JOGAR = "jogar", FILA = "fila";

    static String endereco(String parte) { return BuildConfig.SITE_URL + "/tutorial?parte=" + parte; }

    /** "com.cricri.replay" → "mod-replay": sem tempo próprio, o site abre na parte dos mods. */
    static String doMod(String id) { return "mod-" + id.substring(id.lastIndexOf('.') + 1).toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", ""); }

    static String parte(EstadoDoInicio.Situacao situacao) {
        switch (situacao) {
            case SEM_JOGO: return INSTALAR;
            case PRIMEIRA_VEZ: case LOGIN_RECUSADO: case LOGIN_VENCIDO: case SEM_CONTA: return LOGIN;
            case FALTA_CONTA_BR: return CONTA;
            case SEM_MODS: case MOD_NAO_TESTADO: return MODS;
            case FILA_ABERTA: case FILA_PAUSADA: case NA_FILA: return FILA;
            default: return JOGAR;
        }
    }

    /** "O vídeo abre na parte de ...". */
    static int resumo(String parte) {
        switch (parte) {
            case INSTALAR: return R.string.tutorial_parte_instalar;
            case LOGIN: return R.string.tutorial_parte_login;
            case CONTA: return R.string.tutorial_parte_conta;
            case MODS: return R.string.tutorial_parte_mods;
            case FILA: return R.string.tutorial_parte_fila;
            default: return R.string.tutorial_parte_jogar;
        }
    }

    static boolean visto(Context context) { return context.getSharedPreferences("cricri_tutorial", Context.MODE_PRIVATE).getBoolean("visto", false); }

    static void abrir(Activity tela, String parte) {
        try {
            tela.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(endereco(parte))));
            tela.getSharedPreferences("cricri_tutorial", Context.MODE_PRIVATE).edit().putBoolean("visto", true).apply();
        } catch (ActivityNotFoundException e) {
            android.widget.Toast.makeText(tela, R.string.conta_sem_navegador, android.widget.Toast.LENGTH_LONG).show();
        }
    }
}
