# (21/12/2026) Põe a CriCriPartida.dll (embutidos/CriCriPartida) em fusionApp/src/main/assets/partida.zip, sempre com os mesmos bytes.
#   dotnet build embutidos/CriCriPartida -c Release   e   python ferramentas/poe-partida.py
import os, zipfile
raiz = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
z = zipfile.ZipFile(os.path.join(raiz, 'fusionApp/src/main/assets/partida.zip'), 'w')
i = zipfile.ZipInfo('CriCriPartida.dll', (2026, 12, 21, 0, 0, 0)); i.compress_type = zipfile.ZIP_DEFLATED
z.writestr(i, open(os.path.join(raiz, 'embutidos/CriCriPartida/bin/Release/net8.0/CriCriPartida.dll'), 'rb').read()); z.close()
