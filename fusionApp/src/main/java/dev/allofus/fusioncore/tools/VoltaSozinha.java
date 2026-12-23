package dev.allofus.fusioncore.tools;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.verify.domain.DomainVerificationManager;
import android.content.pm.verify.domain.DomainVerificationUserState;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import androidx.annotation.RequiresApi;

/**
 * (23/12, login automático) A volta do login sem o ✓. A pessoa liga uma vez, nos ajustes do Android ("Adicionar link"), que o endereço da
 * conta do Among Us abra neste app. Daí em diante o navegador termina o login e volta sozinho, com o mesmo login de sempre.
 * É o caminho oficial do Android 12 em diante para um endereço que não é nosso: o app só pede, quem liga e desliga é a pessoa.
 * Nada de cookie, senha ou página lida pelo app.
 */
public final class VoltaSozinha {
    private static final String TAG = "CriCriConta";
    static final String ENDERECO = "accounts.innersloth.com";
    /** Só para testes: o estado da chavinha (null = o do Android). */
    public static Boolean paraTeste;

    private VoltaSozinha() {}

    /** O Android deste celular tem a tela da chavinha (12 em diante). */
    public static boolean existe(Context context) {
        if (paraTeste != null) return true;
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && ajuste(context).resolveActivity(context.getPackageManager()) != null;
    }

    /** A pessoa já ligou. */
    public static boolean ligada(Context context) {
        if (paraTeste != null) return paraTeste;
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && ligadaNoAndroid(context);
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private static boolean ligadaNoAndroid(Context context) {
        try {
            DomainVerificationManager dono = context.getSystemService(DomainVerificationManager.class);
            DomainVerificationUserState estado = dono == null ? null : dono.getDomainVerificationUserState(context.getPackageName());
            if (estado == null || !estado.isLinkHandlingAllowed()) return false;
            Integer valor = estado.getHostToStateMap().get(ENDERECO);
            return valor != null && valor != DomainVerificationUserState.DOMAIN_STATE_NONE;
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            Log.w(TAG, "nao li a volta sozinha: " + e.getClass().getSimpleName());
            return false;
        }
    }

    /** Neste Android o app só recebe a página que já traz o login (o filtro do AndroidManifest, 15 em diante). */
    public static boolean soComLogin(Context context) {
        return context.getResources().getBoolean(dev.allofus.fusioncore.R.bool.volta_so_com_login);
    }

    /** Abre a tela do Android onde fica "Adicionar link". */
    public static boolean abrirAjuste(Activity tela) {
        try {
            tela.startActivity(ajuste(tela));
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    private static Intent ajuste(Context context) {
        return new Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.fromParts("package", context.getPackageName(), null));
    }
}
