# GAMEFORGE AI 2027

Plataforma Android em **Kotlin + Jetpack Compose + Material 3** para inspeção técnica, detecção de engines baseada em evidências, otimização gráfica de arquivos reais, verificação/assinatura de APK com **Android `apksig`**, integração oficial **Shizuku**, telemetria real de hardware e coordenação **Multi-IA**.

## Princípio Central
**Nunca inventar resultados.** O aplicativo diferencia explicitamente dados reais, estimativas, hipóteses da IA e dados indisponíveis devido a permissões do Android (Scoped Storage / ausência de root).

## Módulos Implementados
- **Game Scanner (`PackageManager` + SAF):** Detecta pacotes instalados usando `<queries>` compatível com Google Play, verifica leitura real do APK base, split APKs e OBB, e permite importação manual de APK/ZIP/OBB/INI/JSON/XML.
- **Engine Explorer & Hex:** Leitor ZIP/APK seguro (proteção contra Zip-Slip e ZIP bombs), parser de `AndroidManifest.xml` (AXML), cabeçalhos **DEX** e **ELF** (`.so`), identificador de formatos via magic bytes, visualizador hexadecimal (512 B), comparador binário SHA-256 e **Engine Detector** (Unreal Engine 4/5, Unity IL2CPP/Mono, Godot, Cocos e motores proprietários).
- **Graphics Optimizer:** Parser real de `.ini`, `.json` e `.xml`. Aplica perfis conservadores exclusivamente em chaves realmente existentes no arquivo, gera diff antes/depois, cria backup automático com SHA-256 e exporta via SAF.
- **FPS Lab:** Compara taxas reais do display (`30/45/60/90/120 Hz`), chaves de FPS/VSync encontradas no arquivo e registra a ausência de telemetria interna de jogos em segundo plano.
- **APK Modification Studio:** Verifica assinaturas v1/v2/v3 via **`com.android.tools.build:apksig`**, aplica patch seguro em entradas compatíveis, reconstrói e reassina usando identidade **RSA-2048** gerada localmente no dispositivo.
- **Shizuku Engine:** Integração real com `dev.rikka.shizuku:api` (nunca trata Shizuku como root) e matriz real de capacidades.
- **Performance Lab:** Telemetria real de CPU/SoC/ABI/RAM/Display/Bateria/Térmico + amostragem local de frame time via `Choreographer`.
- **Backup & Restauração:** Histórico persistido no **Room** com verificação de integridade SHA-256 e restauração no otimizador.
- **GAMEFORGE AI CORE (Multi-IA):**
  - **Google Gemini** via **Firebase AI Logic + App Check** (zero API key no APK; `gemini-4-hydrogen` com failover para `gemini-3.5-flash-lite` e streaming).
  - **Provedores externos opcionais via OkHttp (OpenAI-compatible):** Groq, OpenRouter, DeepSeek, Qwen (DashScope), Meta Llama e servidor local (Ollama/LM). As chaves são inseridas pelo usuário e salvas apenas no **DataStore** local.
  - Sistema de **Consenso** com revisão independente real (nunca fabrica uma segunda IA quando nenhuma chave externa está configurada) e isolamento `<UNTRUSTED_FILE_DATA>` contra prompt injection.
- **Persistência:** Room (`gameforge_2027.db`) + DataStore Preferences.

## Limitações Honestas (Android sem root)
- O **Scoped Storage** bloqueia `Android/data` e `/data/data` de outros aplicativos; use importação manual via SAF.
- **Shizuku** via depuração sem fio executa como shell (`UID 2000`), não como root.
- **JADX / Apktool / Ghidra** completos exigem toolchains externas (JVM/desktop ou ambiente ARM dedicado) e não são simulados dentro do APK.
- Nenhum preset fictício é embutido para jogos específicos (*Monster Hunter Outlanders*, *Silver Palace*, *Wuthering Waves*, *Genshin Impact*, *Tower of Fantasy* ou outros).
- Sem bypass de DRM, anticheat ou verificações de integridade.

## Compilação & Testes
```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```
