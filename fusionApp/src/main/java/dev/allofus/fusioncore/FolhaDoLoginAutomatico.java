package dev.allofus.fusioncore;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;

import com.google.android.material.bottomsheet.BottomSheetDialog;

/**
 * (23/12, ele: "ao inves de logar e ativar separado faz os dois juntos") O login num passo só: os 3 toques nos ajustes do Android que fazem o
 * login voltar sozinho (tools/VoltaSozinha) e, na volta, a conta do Google já abre. Quem não quer segue pelo jeito com o ✓ (FolhaDoLogin).
 */
final class FolhaDoLoginAutomatico {
    private FolhaDoLoginAutomatico() {}

    /** O que vem depois dos 3 toques. */
    static final int SO_LIGAR = 1, ENTRAR = 2, ENTRAR_E_JOGAR = 3;

    /** Para os testes: a folha na tela. */
    static BottomSheetDialog ultima;

    /**
     * @param depois SO_LIGAR, ENTRAR ou ENTRAR_E_JOGAR
     * @param faltou voltou dos ajustes sem ligar: diz o que faltou
     * @param outro  o jeito com o ✓ ("Agora não" quando é só ligar); null só fecha
     */
    static BottomSheetDialog mostrar(Activity tela, int depois, boolean faltou, Runnable ligar, Runnable outro) {
        BottomSheetDialog folha = new BottomSheetDialog(tela, R.style.CriCri_Sheet_Login);
        View v = LayoutInflater.from(folha.getContext()).inflate(R.layout.sheet_login_auto, null, false);
        boolean entra = depois != SO_LIGAR;
        texto(v, R.id.login_auto_titulo, faltou ? R.string.login_auto_titulo_faltou : entra ? R.string.login_auto_titulo_entrar : R.string.login_auto_titulo);
        texto(v, R.id.login_auto_dura, faltou ? R.string.login_auto_texto_faltou : R.string.login_auto_texto);
        texto(v, R.id.login_auto_passo3, entra ? R.string.login_auto_passo3_entrar : R.string.login_auto_passo3);
        texto(v, R.id.login_auto_entrar, faltou ? R.string.login_auto_de_novo : entra ? R.string.login_auto_comecar : R.string.login_auto_ligar);
        texto(v, R.id.login_auto_outro, entra ? R.string.login_auto_outro : R.string.login_cancelar);
        v.findViewById(R.id.login_auto_entrar).setOnClickListener(x -> {
            folha.dismiss();
            ligar.run();
        });
        v.findViewById(R.id.login_auto_video).setOnClickListener(x -> Tutorial.abrir(tela, Tutorial.LINK));
        v.findViewById(R.id.login_auto_depois).setOnClickListener(x -> {
            folha.dismiss();
            if (outro != null) outro.run();
        });
        folha.setContentView(v);
        FolhaDoLogin.acabar(tela, folha, null);
        ultima = folha;
        return folha;
    }

    private static void texto(View v, int id, int texto) { ((android.widget.TextView) v.findViewById(id)).setText(texto); }
}
