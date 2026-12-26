package com.example.engine

import com.example.core.EvidenceLevel

data class EngineEvidenceItem(
    val indicator: String,
    val sourcePath: String,
    val detail: String
)

data class EngineDetectionResult(
    val engineName: String,
    val detectedVersion: String?,
    val renderPipelineOrBackend: String?,
    val confidence: EvidenceLevel,
    val evidence: List<EngineEvidenceItem>,
    val summary: String
)

object EngineDetector {

    /**
     * Detects game engine strictly from real file paths / entry names and optional probed header strings.
     * Never invents engine identity when evidence is weak.
     */
    fun detect(
        entryPaths: List<String>,
        sampleStrings: List<String> = emptyList()
    ): EngineDetectionResult {
        val lower = entryPaths.map { it.lowercase() }
        val ueEvidence = mutableListOf<EngineEvidenceItem>()
        val unityEvidence = mutableListOf<EngineEvidenceItem>()
        val godotEvidence = mutableListOf<EngineEvidenceItem>()
        val cocosEvidence = mutableListOf<EngineEvidenceItem>()
        val genericGraphicsEvidence = mutableListOf<EngineEvidenceItem>()

        // Unreal Engine checks
        entryPaths.forEachIndexed { idx, path ->
            val l = lower[idx]
            when {
                l.endsWith("libunreal.so") -> ueEvidence.add(
                    EngineEvidenceItem("libUnreal.so (UE5)", path, "Biblioteca nativa característica da Unreal Engine 5")
                )
                l.endsWith("libue4.so") -> ueEvidence.add(
                    EngineEvidenceItem("libUE4.so (UE4)", path, "Biblioteca nativa característica da Unreal Engine 4")
                )
                l.endsWith(".pak") -> ueEvidence.add(
                    EngineEvidenceItem("Arquivo PAK", path, "Container de assets típico de Unreal Engine")
                )
                l.endsWith(".utoc") || l.endsWith(".ucas") -> ueEvidence.add(
                    EngineEvidenceItem("Container IoStore", path, "Estrutura IoStore de Unreal Engine 4.26+/5")
                )
                l.endsWith(".uasset") || l.endsWith(".ubulk") -> ueEvidence.add(
                    EngineEvidenceItem("Asset Unreal", path, "Asset serializado (.uasset/.ubulk)")
                )
                l.endsWith("gameusersettings.ini") || l.endsWith("engine.ini") || l.endsWith("scalability.ini") -> ueEvidence.add(
                    EngineEvidenceItem("INI Unreal", path, "Arquivo de configuração padrão da Unreal Engine")
                )
            }

            // Unity checks
            when {
                l.endsWith("libunity.so") -> unityEvidence.add(
                    EngineEvidenceItem("libunity.so", path, "Runtime nativo principal da Unity Engine")
                )
                l.endsWith("libil2cpp.so") -> unityEvidence.add(
                    EngineEvidenceItem("libil2cpp.so", path, "Backend de scripting IL2CPP da Unity")
                )
                l.contains("libmono") && l.endsWith(".so") -> unityEvidence.add(
                    EngineEvidenceItem("libmono*.so", path, "Backend de scripting Mono")
                )
                l.endsWith("global-metadata.dat") -> unityEvidence.add(
                    EngineEvidenceItem("global-metadata.dat", path, "Metadados gerenciados IL2CPP da Unity")
                )
                l.contains("assets/bin/data/") -> unityEvidence.add(
                    EngineEvidenceItem("assets/bin/data/*", path, "Diretório estrutural de dados Unity")
                )
                l.endsWith("data.unity3d") || l.endsWith("unity_builtin_extra") -> unityEvidence.add(
                    EngineEvidenceItem("Bundle Unity", path, "Container/shader nativo Unity")
                )
                l.contains("addressables") || l.endsWith(".bundle") -> unityEvidence.add(
                    EngineEvidenceItem("Addressables/AssetBundle", path, "Indício de recursos Unity Addressables")
                )
            }

            // Godot checks
            when {
                l.endsWith("libgodot_android.so") -> godotEvidence.add(
                    EngineEvidenceItem("libgodot_android.so", path, "Runtime Android nativo da Godot Engine")
                )
                l.endsWith(".pck") -> godotEvidence.add(
                    EngineEvidenceItem("Pacote .pck", path, "Container de recursos Godot")
                )
                l.endsWith("project.godot") -> godotEvidence.add(
                    EngineEvidenceItem("project.godot", path, "Manifesto de projeto Godot")
                )
            }

            // Cocos checks
            when {
                l.contains("libcocos") && l.endsWith(".so") -> cocosEvidence.add(
                    EngineEvidenceItem("libcocos*.so", path, "Biblioteca nativa Cocos2d-x / Cocos Creator")
                )
            }

            // Generic graphics libs
            if (l.endsWith("libvulkan.so") || l.contains("libgles") || l.contains("libshader")) {
                genericGraphicsEvidence.add(
                    EngineEvidenceItem("Biblioteca gráfica", path, "Indício de API/pipeline gráfico nativo")
                )
            }
        }

        val combinedStrings = sampleStrings.joinToString("\n")
        val ueVersion = Regex("""\b(4\.\d{1,2}\.\d{1,2}|5\.\d{1,2}(?:\.\d{1,2})?)\b""")
            .takeIf { combinedStrings.contains("UE4", true) || combinedStrings.contains("UE5", true) || combinedStrings.contains("Unreal", true) }
            ?.find(combinedStrings)?.value

        val unityVersion = Regex("""\b(20\d{2}\.\d\.\d{1,2}[a-z]\d{1,2}|6000\.\d\.\d{1,2}[a-z]\d{1,2})\b""")
            .find(combinedStrings)?.value

        // Decide winner strictly by real evidence weight
        return when {
            ueEvidence.any { it.indicator.contains("libUnreal.so") || it.indicator.contains("libUE4.so") } -> {
                val isUe5 = ueEvidence.any { it.indicator.contains("UE5") || it.indicator.contains("IoStore") }
                val name = if (isUe5) "Unreal Engine 5" else "Unreal Engine 4"
                EngineDetectionResult(
                    engineName = name,
                    detectedVersion = ueVersion,
                    renderPipelineOrBackend = if (ueEvidence.any { it.indicator.contains("IoStore") }) "IoStore / PAK" else "PAK",
                    confidence = EvidenceLevel.CONFIRMED_BY_EVIDENCE,
                    evidence = ueEvidence.take(12),
                    summary = "Identificado por biblioteca nativa e estrutura de arquivos reais (${ueEvidence.size} evidência(s))."
                )
            }
            unityEvidence.any { it.indicator == "libunity.so" || it.indicator == "global-metadata.dat" } -> {
                val backend = when {
                    unityEvidence.any { it.indicator == "libil2cpp.so" || it.indicator == "global-metadata.dat" } -> "IL2CPP"
                    unityEvidence.any { it.indicator == "libmono*.so" } -> "Mono"
                    else -> "Backend não confirmado"
                }
                EngineDetectionResult(
                    engineName = "Unity",
                    detectedVersion = unityVersion,
                    renderPipelineOrBackend = backend,
                    confidence = EvidenceLevel.CONFIRMED_BY_EVIDENCE,
                    evidence = unityEvidence.take(12),
                    summary = "Runtime Unity confirmado via bibliotecas/metadados reais ($backend)."
                )
            }
            godotEvidence.any { it.indicator == "libgodot_android.so" || it.indicator == "project.godot" } -> {
                EngineDetectionResult(
                    engineName = "Godot Engine",
                    detectedVersion = null,
                    renderPipelineOrBackend = "Godot Android Runtime",
                    confidence = EvidenceLevel.CONFIRMED_BY_EVIDENCE,
                    evidence = godotEvidence.take(12),
                    summary = "Runtime Godot confirmado por artefatos reais."
                )
            }
            cocosEvidence.isNotEmpty() -> {
                EngineDetectionResult(
                    engineName = "Cocos2d-x / Creator",
                    detectedVersion = null,
                    renderPipelineOrBackend = "C++ / JS Runtime",
                    confidence = EvidenceLevel.PROBABLE,
                    evidence = cocosEvidence.take(12),
                    summary = "Biblioteca nativa Cocos encontrada."
                )
            }
            ueEvidence.isNotEmpty() -> EngineDetectionResult(
                engineName = "Possível Unreal Engine",
                detectedVersion = ueVersion,
                renderPipelineOrBackend = null,
                confidence = EvidenceLevel.PROBABLE,
                evidence = ueEvidence.take(10),
                summary = "Apenas indícios parciais (.pak/.ini/.uasset). Biblioteca nativa não acessível nesta amostra."
            )
            unityEvidence.isNotEmpty() -> EngineDetectionResult(
                engineName = "Possível Unity",
                detectedVersion = unityVersion,
                renderPipelineOrBackend = null,
                confidence = EvidenceLevel.PROBABLE,
                evidence = unityEvidence.take(10),
                summary = "Indícios parciais de estrutura Unity; libunity.so não confirmada nesta amostra."
            )
            godotEvidence.isNotEmpty() -> EngineDetectionResult(
                engineName = "Possível Godot",
                detectedVersion = null,
                renderPipelineOrBackend = null,
                confidence = EvidenceLevel.PROBABLE,
                evidence = godotEvidence.take(10),
                summary = "Pacote .pck detectado sem biblioteca nativa Godot nesta amostra."
            )
            genericGraphicsEvidence.isNotEmpty() -> EngineDetectionResult(
                engineName = "Motor proprietário / desconhecido",
                detectedVersion = null,
                renderPipelineOrBackend = "Vulkan/GLES nativo",
                confidence = EvidenceLevel.INCONCLUSIVE,
                evidence = genericGraphicsEvidence.take(8),
                summary = "Não foi possível confirmar uma engine pública com os arquivos disponíveis."
            )
            else -> EngineDetectionResult(
                engineName = "Não identificada",
                detectedVersion = null,
                renderPipelineOrBackend = null,
                confidence = EvidenceLevel.UNCONFIRMED,
                evidence = emptyList(),
                summary = "Não foi possível confirmar a engine com os dados disponíveis."
            )
        }
    }
}
