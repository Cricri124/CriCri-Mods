package dev.allofus.fusioncore;

import android.app.Activity;
import android.os.Build;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

/**
 * (21/12, login fácil; protótipo aprovado pelo CriCri em 14/12, folha 02) A folha que explica o login do Among Us antes de abrir o
 * navegador: 3 passos, com o desenho de onde fica o ✓, e "Jogar como convidado" num link pequeno que diz o que se perde.
 * Aparece para quem nunca entrou e para quem voltou do navegador sem o ✓. Login vencido de quem já entrou: o JOGAR abre o navegador
 * direto, sem folha (EntradaRapidaActivity.abrirLoginDireto, pedido dele de 06/12).
 */
final class FolhaDoLogin {
    private FolhaDoLogin() {}

    /** Para os testes: a folha na tela. */
    static BottomSheetDialog ultima;

    /**
     * @param deNovo    a pessoa já entrou neste celular (muda só o título)
     * @param vaiJogar  o jogo abre sozinho depois do ✓ (veio do JOGAR ou do atalho)
     * @param dica      mostra o outro jeito (⋮ → Compartilhar), para o navegador que não tem o ✓
     * @param entrar    ENTRAR COM O GOOGLE
     * @param convidado "Jogar como convidado"; null esconde o link
     * @param desistiu  fechou a folha sem escolher; pode ser null
     */
    static BottomSheetDialog mostrar(Activity tela, boolean deNovo, boolean vaiJogar, boolean dica, Runnable entrar, Runnable convidado,
                                     Runnable desistiu) {
        BottomSheetDialog folha = new BottomSheetDialog(tela, R.style.CriCri_Sheet_Login);
        View v = LayoutInflater.from(folha.getContext()).inflate(R.layout.sheet_login, null, false);
        ((TextView) v.findViewById(R.id.login_folha_titulo)).setText(deNovo ? R.string.login_folha_de_novo : R.string.login_folha_primeira);
        // (23/12) quem já tem a conta do CRICRI BR lê que ela não caiu junto com o login do jogo
        if (dev.allofus.fusioncore.tools.ChaveBr.temChave(tela)) ((TextView) v.findViewById(R.id.login_folha_dura)).setText(R.string.login_folha_dura_br);
        ((TextView) v.findViewById(R.id.login_folha_passo3)).setText(vaiJogar ? R.string.login_folha_passo3 : R.string.login_folha_passo3_app);
        v.findViewById(R.id.login_folha_dica).setVisibility(dica ? View.VISIBLE : View.GONE);
        // o botão do Material nasce em linha única e, com a letra do celular a 150%, cortava no meio de "GOOGLE": aqui ele quebra em duas
        android.widget.TextView botao = v.findViewById(R.id.login_folha_entrar);
        botao.setSingleLine(false);
        botao.setHorizontallyScrolling(false);
        botao.setMaxLines(2);
        botao.setOnClickListener(x -> {
            folha.dismiss();
            entrar.run();
        });
        v.findViewById(R.id.login_folha_video).setOnClickListener(x -> Tutorial.abrir(tela, Tutorial.LOGIN));
        View link = v.findViewById(R.id.login_folha_convidado);
        link.setVisibility(convidado != null ? View.VISIBLE : View.GONE);
        if (convidado != null) link.setOnClickListener(x -> {
            folha.dismiss();
            convidado.run();
        });
        folha.setContentView(v);
        acabar(tela, folha, desistiu);
        ultima = folha;
        return folha;
    }

    /** O contorno, a folha inteira de uma vez e o fundo embaçado: igual para as folhas do login. Mostra a folha. */
    static void acabar(Activity tela, BottomSheetDialog folha, Runnable desistiu) {
        // (22/12, 40208) o contorno preto das caixas da tela inicial nova, em cima e dos lados (embaixo a folha encosta na borda). Na caixa da
        // folha, e não no conteúdo: o conteúdo rola e o contorno não pode rolar junto.
        View caixa = folha.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (caixa != null) {
            float dp = tela.getResources().getDisplayMetrics().density;
            android.graphics.drawable.GradientDrawable contorno = new android.graphics.drawable.GradientDrawable();
            contorno.setColor(android.graphics.Color.TRANSPARENT);
            contorno.setStroke(Math.round(2.5f * dp), android.graphics.Color.BLACK);
            contorno.setCornerRadii(new float[] { 16 * dp, 16 * dp, 16 * dp, 16 * dp, 0, 0, 0, 0 });
            caixa.setForeground(new android.graphics.drawable.InsetDrawable(contorno, 0, 0, 0, -Math.round(4 * dp)));
        }
        // só quando a pessoa fecha sem escolher (voltar, tocar fora, arrastar): os botões usam dismiss, que não passa por aqui
        folha.setOnCancelListener(d -> { if (desistiu != null) desistiu.run(); });
        // a folha inteira de uma vez: no celular pequeno, o botão não pode ficar escondido na metade de baixo
        folha.getBehavior().setSkipCollapsed(true);
        folha.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        if (folha.getWindow() != null) {
            folha.getWindow().setDimAmount(0.6f);
            if (Build.VERSION.SDK_INT >= 31) {
                folha.getWindow().addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                folha.getWindow().getAttributes().setBlurBehindRadius(Math.round(6 * tela.getResources().getDisplayMetrics().density));
            }
        }
        folha.show();
    }
}
