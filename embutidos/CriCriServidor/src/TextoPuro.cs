using System.Text;

namespace CriCriMods.Servidor
{
    // (11/11, revisão dos mods: "procurar erros ... vulnerabilidades") Tudo o que vem do servidor é dado, não é texto de confiança:
    // nome de amigo, nome de quem convidou, nome de opção. O TextMeshPro do jogo interpreta "<tag>" e "\n", e a janela de aviso do
    // jogo (a de desconexão, que o mod copia) tem um leitor próprio de "[...]" que já deu tela preta. Aqui o texto vira texto puro,
    // de tamanho limitado, antes de chegar em qualquer tela.
    //
    // Antes cada tela trocava "<" por um sinal (‹) que a fonte do jogo no celular não tem (saía um quadradinho) e não havia limite
    // de tamanho: um nome de 5.000 letras travava a lista. Um lugar só agora.
    internal static class TextoPuro
    {
        internal const int TamanhoDeNome = 40;
        internal const int TamanhoDeOpcao = 60;

        internal static string De(string s, int max = TamanhoDeNome)
        {
            if (string.IsNullOrEmpty(s)) return "";
            var r = new StringBuilder(s.Length < max ? s.Length : max);
            foreach (char c in s)
            {
                if (r.Length >= max) break;
                switch (c)
                {
                    case '<': r.Append('('); break;      // sem tag do TextMeshPro
                    case '\\': r.Append('/'); break;     // sem "\n", "\t", "A"
                    case '[': r.Append('('); break;      // sem o leitor de links da janela de aviso
                    case ']': r.Append(')'); break;
                    default: r.Append(c < ' ' || c == (char)127 ? ' ' : c); break;   // quebra de linha e controle viram espaço
                }
            }
            // um par de UTF-16 cortado no meio pelo limite viraria um quadradinho
            if (r.Length > 0 && char.IsHighSurrogate(r[r.Length - 1])) r.Length--;
            return r.ToString();
        }

        // (13/11, fase 4) O mesmo, guardando as quebras de linha de verdade (o caractere, não o "\n" escrito, que vira "/n"): a conversa
        // do suporte tem parágrafos. No máximo uma linha em branco seguida.
        internal static string ComLinhas(string s, int max)
        {
            if (string.IsNullOrEmpty(s)) return "";
            var partes = s.Replace("\r\n", "\n").Replace('\r', '\n').Split('\n');
            var r = new StringBuilder();
            int brancas = 0;
            foreach (var parte in partes)
            {
                var linha = De(parte, max).Trim();
                if (linha.Length == 0) { if (++brancas > 1 || r.Length == 0) continue; }
                else brancas = 0;
                if (r.Length > 0) r.Append('\n');
                r.Append(linha);
                if (r.Length >= max) break;
            }
            var t = r.ToString().TrimEnd('\n');
            return t.Length > max ? t.Substring(0, max) : t;
        }
    }
}
