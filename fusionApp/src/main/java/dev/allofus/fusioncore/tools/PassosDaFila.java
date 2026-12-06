package dev.allofus.fusioncore.tools;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * O passo a passo do link da fila (06/12/2026): o que falta para entrar na fila da live e o botão que resolve cada coisa. Só a regra, sem
 * tela (os testes leem daqui). A tela é a folha do SelectorActivity.
 *
 * Ordem: jogo instalado → conta do CRICRI BR → login do jogo (só se venceu) → Twitch → mod Servidor ligado → fila aberta. Avisos que não
 * seguram a entrada: app com versão nova, mods não conferidos nesta versão do jogo e a janelinha da vez por cima dos outros apps.
 */
public final class PassosDaFila {
    private PassosDaFila() {
    }

    /** O que o app sabe agora. */
    public static final class Estado {
        public boolean temJogo;
        public boolean modsConferidos = true;
        public boolean appComVersaoNova;
        public boolean temChave;
        public boolean loginVencido;
        /** null: ainda não sabemos (sem a chave, ou o servidor não respondeu). */
        public Boolean twitchLigada;
        public boolean modServidorLigado = true;
        public boolean janelinhaPermitida = true;
        /** A fila do link; null enquanto pergunta. */
        public LinkDaFila.Info fila;
    }

    public enum Id { JOGO, CONTA, LOGIN, TWITCH, MOD, FILA, APP, MODS_VERSAO, JANELINHA }

    public enum Situacao {
        /** feito */
        OK,
        /** falta e segura a entrada; tem botão */
        FALTA,
        /** falta, mas depende de um passo de cima */
        DEPOIS,
        /** conferindo no servidor */
        CONFERINDO,
        /** não segura a entrada (aviso com botão) */
        AVISO,
        /** a fila não está aberta / o link não vale: espera */
        ESPERA,
    }

    public static final class Passo {
        public final Id id;
        public final Situacao situacao;

        Passo(Id id, Situacao situacao) {
            this.id = id;
            this.situacao = situacao;
        }

        public boolean seguraAEntrada() {
            return situacao == Situacao.FALTA || situacao == Situacao.DEPOIS || situacao == Situacao.CONFERINDO || situacao == Situacao.ESPERA;
        }
    }

    /** Os passos a mostrar, na ordem. Os avisos só aparecem quando há algo a fazer. */
    public static List<Passo> calcular(Estado e) {
        List<Passo> p = new ArrayList<>();
        p.add(new Passo(Id.JOGO, e.temJogo ? Situacao.OK : Situacao.FALTA));
        p.add(new Passo(Id.CONTA, e.temChave ? Situacao.OK : Situacao.FALTA));
        if (e.loginVencido) p.add(new Passo(Id.LOGIN, Situacao.FALTA));
        Situacao twitch = !e.temChave ? Situacao.DEPOIS
                : e.twitchLigada == null ? (e.fila == null || e.fila.status == 0 ? Situacao.CONFERINDO : Situacao.FALTA)
                : e.twitchLigada ? Situacao.OK : Situacao.FALTA;
        p.add(new Passo(Id.TWITCH, twitch));
        p.add(new Passo(Id.MOD, e.modServidorLigado ? Situacao.OK : Situacao.FALTA));
        Situacao fila = e.fila == null ? Situacao.CONFERINDO
                : e.fila.existe && e.fila.aberta ? Situacao.OK
                : e.fila.status == 0 ? Situacao.FALTA   // sem resposta: botão "Tentar de novo"
                : Situacao.ESPERA;
        p.add(new Passo(Id.FILA, fila));
        if (e.appComVersaoNova) p.add(new Passo(Id.APP, Situacao.AVISO));
        if (e.temJogo && !e.modsConferidos) p.add(new Passo(Id.MODS_VERSAO, Situacao.AVISO));
        if (!e.janelinhaPermitida) p.add(new Passo(Id.JANELINHA, Situacao.AVISO));
        return Collections.unmodifiableList(p);
    }

    /** Tudo o que segura a entrada está resolvido, e quem abriu não é o dono da fila. */
    public static boolean pronto(Estado e) {
        if (e.fila == null || e.fila.euDono) return false;
        for (Passo passo : calcular(e)) {
            if (passo.seguraAEntrada()) return false;
        }
        return true;
    }

    /** O primeiro passo que falta (para a tela rolar até ele e destacar), ou null. */
    public static Passo primeiroQueFalta(List<Passo> passos) {
        for (Passo passo : passos) {
            if (passo.situacao == Situacao.FALTA) return passo;
        }
        return null;
    }
}
