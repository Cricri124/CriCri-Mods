using System;
using System.Runtime;
using System.Threading;

namespace CriCri
{
    // (21/12, o CriCri: "faça abrir o jogo mais rápido") A primeira coisa que roda quando o .NET sobe no celular, antes do BepInEx; quem chama é
    // o fusion/src/dotnet.cpp. O BepInEx e os mods não têm código pronto: a linha principal do jogo compilava tudo sozinha, com os outros
    // núcleos parados. Isto liga o recurso do próprio .NET para isso (ProfileOptimization): ele anota os métodos que esta abertura compilou e,
    // na seguinte, compila esses mesmos numa linha de fundo, um pouco à frente. O arquivo é só a lista de nomes, sem código.
    // Existe porque o nativo não consegue passar texto para a biblioteca básica do .NET (ela recusa e derruba o jogo): a pasta vem por variável.
    public static class Partida
    {
        public static void Comecar()
        {
            try
            {
                string pasta = Environment.GetEnvironmentVariable("CRICRI_LISTA_DO_JIT");
                if (string.IsNullOrEmpty(pasta)) return;
                ProfileOptimization.SetProfileRoot(pasta);
                ProfileOptimization.StartProfile("abertura.lista");
                // no Android o .NET não grava a lista sozinho: ele grava quando a anotação para (StartProfile sem nome). 20 s = já no menu.
                new Thread(() =>
                {
                    try { Thread.Sleep(20000); ProfileOptimization.StartProfile(null); } catch { }
                }) { IsBackground = true, Priority = ThreadPriority.Lowest, Name = "cricri-lista-do-jit" }.Start();
            }
            catch { }   // sem isto o jogo só abre no tempo de antes
        }
    }
}
