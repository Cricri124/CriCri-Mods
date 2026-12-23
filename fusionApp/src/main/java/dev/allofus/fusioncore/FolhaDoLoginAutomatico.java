package dev.allofus.fusioncore;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;

import com.google.android.material.bottomsheet.BottomSheetDialog;

/**
 * (23/12) "Ligar o login automático": os 3 toques nos ajustes do Android que fazem o login do jogo voltar sozinho (tools/VoltaSozinha),
 * na mesma folha do login. Aparece na aba Conta e, no máximo duas vezes, quando a pessoa toca em JOGAR com o login vencido.
 */
final class FolhaDoLoginAutomatico {
    private FolhaDoLoginAutomatico() {}

    /** Para os testes: a folha na tela. */
    static BottomSheetDialog ultima;

    /** @param depois "Agora não"; também quando a pessoa fecha a folha. Pode ser null. */
    static BottomSheetDialog mostrar(Activity tela, Runnable ligar, Runnable depois) {
        BottomSheetDialog folha = new BottomSheetDialog(tela, R.style.CriCri_Sheet_Login);
        View v = LayoutInflater.from(folha.getContext()).inflate(R.layout.sheet_login_auto, null, false);
        v.findViewById(R.id.login_auto_entrar).setOnClickListener(x -> {
            folha.dismiss();
            ligar.run();
        });
        v.findViewById(R.id.login_auto_depois).setOnClickListener(x -> {
            folha.dismiss();
            if (depois != null) depois.run();
        });
        folha.setContentView(v);
        FolhaDoLogin.acabar(tela, folha, null);
        ultima = folha;
        return folha;
    }
}
