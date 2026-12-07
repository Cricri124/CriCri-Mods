package dev.allofus.fusioncore.tools;

/** Para testes de fora do pacote tools: uma chave AES no lugar do Android Keystore (que o Robolectric não tem). */
public final class ChaveDeTeste {
    private ChaveDeTeste() {}

    public static void ligar() throws Exception {
        ChaveBr.chaveParaTeste = javax.crypto.KeyGenerator.getInstance("AES").generateKey();
    }

    public static void desligar() {
        ChaveBr.chaveParaTeste = null;
    }
}
