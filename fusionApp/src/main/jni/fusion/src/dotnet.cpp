// Copyright (c) 2026 XtraCube. All rights reserved.
#include <dotnet.h>
#include <hooking/il2cpp.h>
#include <external/coreclrhost.h>
#include <filesystem>
#include <logger.h>
#include <thread>
#include <dlfcn.h>

#define TAG "Fusion.NET"

namespace fs = std::filesystem;


void build_tpa(const char *directory, std::string &tpaList);

// CriCri Mods (21/12, "abrir o jogo mais rápido"): o BepInEx e os mods não têm código pronto, e quem os compila é a linha principal do jogo,
// sozinha, com os outros núcleos parados. O .NET tem um jeito próprio de adiantar isso (ProfileOptimization): anota os MÉTODOS que esta
// abertura compilou e, na seguinte, vai compilando esses mesmos numa linha de fundo, um pouco à frente. O arquivo é só a lista de nomes
// (nenhum código), mora no code_cache e o .NET ignora sozinho o que mudou de versão. Quem liga é a CriCriPartida.dll (embutidos/), porque a
// biblioteca básica do .NET recusa texto vindo do nativo. Sem ela, ou se algo falhar, a abertura só leva o tempo de antes.
static void adiantar_o_jit(void *hostHandle, unsigned int domainId)
{
    void (*comecar)() = nullptr;
    int hr = coreclr_create_delegate(hostHandle, domainId, "CriCriPartida", "CriCri.Partida", "Comecar", (void **) &comecar);
    if (hr < 0 || comecar == nullptr)
    {
        log_format(LogLevel::WARN, TAG, "JIT adiantado: sem a CriCriPartida ({:#010x})", static_cast<uint32_t>(hr));
        return;
    }
    comecar();
}

int dotnet_execute_assembly(const DotNetConfig& config, AuxPluginFolderList *auxFolders)
{
    entrypoint_fn managedDelegate;
    if(config.IsMono){
        log(LogLevel::INFO, TAG, "using il2cpp2mono!");
        auto get_delegate =
                reinterpret_cast<GetDelegate>(
                        dlsym(handle, "il2cpp2mono_get_delegate")
                );
        std::string FullPath = fs::path(config.managedLibsDir) / (config.entryPointAssembly + ".dll");
        managedDelegate = reinterpret_cast<entrypoint_fn>(get_delegate(FullPath.c_str(), config.entryPointType.c_str(), config.entryPointMethod.c_str(), 1));
        if(managedDelegate == nullptr){
            log_format(LogLevel::ERROR, TAG, "il2cpp2mono failed to get {}::{}.{}", config.entryPointAssembly, config.entryPointType, config.entryPointMethod);
            return -1;
        }
    }
    else {
        log(LogLevel::INFO, TAG, "Preparing CLR properties");

        #define NUM_KEYS 3

        const char *propertyKeys[NUM_KEYS] = {
                "TRUSTED_PLATFORM_ASSEMBLIES",
                "APP_PATHS",
                "APP_CONTEXT_BASE_DIRECTORY"
        };

        std::string appPaths = (config.runtimeDir + ":" + config.managedLibsDir);

        std::string tpaPath;
        build_tpa(config.managedLibsDir.c_str(), tpaPath);
        build_tpa(config.runtimeDir.c_str(), tpaPath);
        const char *partida = getenv("CRICRI_PARTIDA");   // a pasta da CriCriPartida.dll (ver adiantar_o_jit)
        if (partida != nullptr && partida[0] != '\0') build_tpa(partida, tpaPath);

        log_format(LogLevel::DEBUG, TAG, "TPA Path: {}", tpaPath);

        const char *propertyValues[NUM_KEYS] = {
                tpaPath.c_str(),
                appPaths.c_str(),
                config.managedLibsDir.c_str()
        };

        // CriCri Mods (21/12, "abrir o jogo mais rápido"): o .NET do app já vem com código compilado (ReadyToRun) dentro das DLLs dele, e o
        // "0" fixo daqui mandava ignorar e compilar tudo de novo em toda abertura. Quem decide agora é o tools/CodigoPronto.java, que
        // também volta ao "0" sozinho quando uma abertura não chega ao menu. Sem a variável, continua como sempre foi: "0".
        const char *codigoPronto = getenv("CRICRI_CODIGO_PRONTO");
        const bool pronto = codigoPronto != nullptr && codigoPronto[0] == '1';
        setenv("DOTNET_ReadyToRun", pronto ? "1" : "0", 1);
        const char *lista = getenv("CRICRI_LISTA_DO_JIT");
        const bool adianta = pronto && lista != nullptr && lista[0] != '\0';
        if (adianta)
        {
            std::error_code ec;
            fs::create_directories(lista, ec);
            auto tamanho = fs::file_size(fs::path(lista) / "abertura.lista", ec);
            log_format(LogLevel::INFO, TAG, "JIT adiantado: lista de {} bytes", ec ? 0 : static_cast<long long>(tamanho));
        }
        log_format(LogLevel::INFO, TAG, "ReadyToRun: {}", pronto ? "on" : "off");

        uint32_t hr = -1;
        void *hostHandle = nullptr;
        unsigned int domainId = 0;

        for (int attempt = 1; attempt <= 2; ++attempt)
        {
            hostHandle = nullptr;
            domainId = 0;
            hr = coreclr_initialize(
                    config.runtimeDir.c_str(),            // AppDomain base path
                    "FusionHost",                      // AppDomain friendly name
                    sizeof(propertyKeys) / sizeof(char *),// Property count
                    propertyKeys,                         // Property names
                    propertyValues,                       // Property values
                    &hostHandle,                          // Host handle
                    &domainId);                           // AppDomain ID

            log_format(LogLevel::INFO, TAG,
                       "coreclr_initialize attempt {} -> hr={} ({:#010x}), hostHandle={}, domainId={}",
                       attempt,
                       hr,
                       static_cast<uint32_t>(hr),
                       hostHandle,
                       domainId);

            if (hr >= 0)
            {
                break;
            }

            if (attempt == 1 && hr == HR_INTERNAL_ERROR)
            {
                // Retry with W^X enabled
                setenv("DOTNET_EnableWriteXorExecute", "1", 1);
                log(LogLevel::WARN, TAG, "Retrying CoreCLR init with W^X enabled");
                std::this_thread::sleep_for(std::chrono::milliseconds(75));
                continue;
            }

            break;
        }

        if (hr >= 0) {
            log_format(LogLevel::INFO, TAG, "CoreCLR started; AppDomain {} created", domainId);
            if (adianta) adiantar_o_jit(hostHandle, domainId);
        } else {
            log_format(LogLevel::ERROR, TAG, "coreclr_initialize failed - status: {} ({:#010x})",
                       hr, static_cast<uint32_t>(hr));
            return hr;
        }

        log_format(LogLevel::INFO, TAG, "Creating delegate for {}.{} in {}",
                   config.entryPointType, config.entryPointMethod, config.entryPointAssembly);

        hr = coreclr_create_delegate(
                hostHandle,
                domainId,
                config.entryPointAssembly.c_str(),
                config.entryPointType.c_str(),
                config.entryPointMethod.c_str(),
                (void**)&managedDelegate);

        if (hr >= 0)
        {
            log(LogLevel::INFO, TAG, "Managed delegate created");
        }
        else
        {
            log_format(LogLevel::ERROR, TAG, "coreclr_create_delegate failed - status: {}", hr);
            return hr;
        }
    }

    managedDelegate(auxFolders);

    log(LogLevel::INFO, TAG, "Executed delegate!");
    return 0;
}

void build_tpa(const char *directory, std::string &tpaList)
{
    std::error_code ec;
    fs::path dir(directory);

    if (!fs::exists(dir, ec))
    {
        if (ec)
        {
            log_format(LogLevel::ERROR, TAG, "Error checking existence of {}: {}", directory, ec
                    .message());
        }
        else
        {
            log_format(LogLevel::WARN, TAG, "TPA directory does not exist: {}", directory);
        }
        return;
    }

    if (!fs::is_directory(dir, ec))
    {
        if (ec)
        {
            log_format(LogLevel::ERROR, TAG, "Error checking if {} is a directory: {}", directory, ec.message());
        }
        else
        {
            log_format(LogLevel::WARN, TAG, "TPA path is not a directory: {}", directory);
        }
        return;
    }

    std::vector<std::string> dllPaths;
    for (const auto& entry : fs::directory_iterator(dir, ec)) {
        if (ec)
        {
            log_format(LogLevel::ERROR, TAG, "Error iterating directory {}: {}", directory, ec.message());
            break;
        }

        if (!entry.is_regular_file())
        {
            continue;
        }

        const fs::path& p = entry.path();

        if (p.extension() == ".dll") {
            dllPaths.emplace_back(p.string());
        }
    }

    std::sort(dllPaths.begin(), dllPaths.end());

    for (const auto &dllPath : dllPaths)
    {
        if (!tpaList.empty())
        {
            tpaList.append(":");
        }
        tpaList.append(dllPath);
    }
}