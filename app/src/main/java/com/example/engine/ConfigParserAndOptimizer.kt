package com.example.engine

import com.example.core.EvidenceLevel
import com.example.core.HashUtils
import org.json.JSONObject

enum class GraphicsProfile(val labelPt: String, val descriptionPt: String) {
    ULTRA_PERFORMANCE("Ultra Performance", "Prioriza menor carga GPU/CPU nos parâmetros realmente existentes."),
    PERFORMANCE("Performance", "Equilíbrio voltado a fluidez em hardware intermediário."),
    BALANCED("Balanceado", "Mantém qualidade moderada com reduções conservadoras."),
    QUALITY("Qualidade", "Eleva apenas chaves suportadas já presentes no arquivo."),
    CUSTOM("Personalizado", "Edição manual item a item.")
}

enum class GraphicsCategory(val labelPt: String) {
    RAY_TRACING("Ray Tracing"),
    SHADOWS("Sombras"),
    REFLECTIONS("Reflexos"),
    AMBIENT_OCCLUSION("Ambient Occlusion"),
    GLOBAL_ILLUMINATION("Global Illumination"),
    TEXTURES("Texturas"),
    RESOLUTION("Resolução Interna"),
    FOLIAGE("Vegetação"),
    VIEW_DISTANCE("Distância de Renderização"),
    POST_PROCESS("Pós-processamento"),
    MOTION_BLUR("Motion Blur"),
    BLOOM("Bloom"),
    ANTI_ALIASING("Anti-aliasing"),
    EFFECTS("Efeitos / Partículas"),
    FPS_LIMIT("Limite de FPS"),
    VSYNC("VSync"),
    OTHER("Outro parâmetro")
}

data class ConfigParameter(
    val id: String,
    val section: String,
    val key: String,
    val originalValue: String,
    val proposedValue: String,
    val lineIndex: Int,
    val category: GraphicsCategory,
    val isKnownGraphicsParam: Boolean,
    val riskLevel: String,
    val reason: String,
    val evidenceLevel: EvidenceLevel
)

data class ParsedConfigDocument(
    val fileName: String,
    val format: String, // INI, JSON, XML
    val rawContent: String,
    val sha256: String,
    val parameters: List<ConfigParameter>,
    val detectedFpsKeys: List<ConfigParameter>,
    val missingStandardCategories: List<GraphicsCategory>
)

data class ConfigDiffLine(
    val lineNumber: Int,
    val key: String,
    val before: String,
    val after: String,
    val reason: String
)

object ConfigParserAndOptimizer {

    fun parse(fileName: String, rawContent: String): ParsedConfigDocument {
        val hash = HashUtils.sha256(rawContent.toByteArray(Charsets.UTF_8))
        val lower = fileName.lowercase()
        val trimmed = rawContent.trimStart()
        val format = when {
            lower.endsWith(".json") || trimmed.startsWith("{") -> "JSON"
            lower.endsWith(".xml") || trimmed.startsWith("<") -> "XML"
            else -> "INI"
        }
        val params = when (format) {
            "JSON" -> parseJson(rawContent)
            "XML" -> parseXml(rawContent)
            else -> parseIni(rawContent)
        }
        val foundCategories = params.map { it.category }.toSet()
        val missing = GraphicsCategory.entries
            .filter { it != GraphicsCategory.OTHER && it !in foundCategories }
        val fpsKeys = params.filter { it.category == GraphicsCategory.FPS_LIMIT || it.category == GraphicsCategory.VSYNC }

        return ParsedConfigDocument(
            fileName = fileName,
            format = format,
            rawContent = rawContent,
            sha256 = hash,
            parameters = params,
            detectedFpsKeys = fpsKeys,
            missingStandardCategories = missing
        )
    }

    private fun parseIni(content: String): List<ConfigParameter> {
        val lines = content.split("\n")
        val result = mutableListOf<ConfigParameter>()
        var currentSection = "ROOT"
        lines.forEachIndexed { idx, rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith(";") || line.startsWith("#")) return@forEachIndexed
            if (line.startsWith("[") && line.endsWith("]")) {
                currentSection = line.substring(1, line.length - 1).trim()
                return@forEachIndexed
            }
            val eqIdx = line.indexOf('=')
            if (eqIdx > 0) {
                val key = line.substring(0, eqIdx).trim()
                val value = line.substring(eqIdx + 1).trim()
                val (cat, known) = classifyKey(key)
                result.add(
                    ConfigParameter(
                        id = "$currentSection::$key::$idx",
                        section = currentSection,
                        key = key,
                        originalValue = value,
                        proposedValue = value,
                        lineIndex = idx,
                        category = cat,
                        isKnownGraphicsParam = known,
                        riskLevel = if (known) "Baixo a Moderado" else "Alto (desconhecido)",
                        reason = if (known) "Chave reconhecida no arquivo real." else "Parâmetro não catalogado; não será alterado automaticamente.",
                        evidenceLevel = if (known) EvidenceLevel.CONFIRMED_BY_EVIDENCE else EvidenceLevel.UNCONFIRMED
                    )
                )
            }
        }
        return result
    }

    private fun parseJson(content: String): List<ConfigParameter> {
        val result = mutableListOf<ConfigParameter>()
        try {
            val root = JSONObject(content)
            flattenJson(root, "ROOT", result)
        } catch (_: Exception) {
            return emptyList()
        }
        return result
    }

    private fun flattenJson(obj: JSONObject, prefix: String, out: MutableList<ConfigParameter>) {
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val v = obj.opt(key)
            if (v is JSONObject) {
                flattenJson(v, "$prefix.$key", out)
            } else if (v != null) {
                val (cat, known) = classifyKey(key)
                out.add(
                    ConfigParameter(
                        id = "$prefix::$key::${out.size}",
                        section = prefix,
                        key = key,
                        originalValue = v.toString(),
                        proposedValue = v.toString(),
                        lineIndex = out.size,
                        category = cat,
                        isKnownGraphicsParam = known,
                        riskLevel = if (known) "Baixo a Moderado" else "Alto (desconhecido)",
                        reason = if (known) "Propriedade JSON reconhecida." else "Propriedade desconhecida; mantida intacta.",
                        evidenceLevel = if (known) EvidenceLevel.CONFIRMED_BY_EVIDENCE else EvidenceLevel.UNCONFIRMED
                    )
                )
            }
        }
    }

    private fun parseXml(content: String): List<ConfigParameter> {
        val result = mutableListOf<ConfigParameter>()
        val attrTagRegex = Regex("""<([A-Za-z0-9_.:-]+)[^>]*name\s*=\s*"([^"]+)"[^>]*(?:value\s*=\s*"([^"]*)")?[^>]*>([^<]*)</?""")
        val elementTextRegex = Regex("""^\s*<([A-Za-z0-9_.:-]+)(?:\s+[^>]*)?>([^<]+)</\1>\s*$""")
        val lines = content.split("\n")
        lines.forEachIndexed { idx, line ->
            val attrMatch = attrTagRegex.find(line)
            if (attrMatch != null) {
                val tag = attrMatch.groupValues[1]
                val name = attrMatch.groupValues[2]
                val value = attrMatch.groupValues[3].ifBlank { attrMatch.groupValues[4].trim() }
                if (name.isNotBlank()) {
                    val (cat, known) = classifyKey(name)
                    result.add(
                        ConfigParameter(
                            id = "$tag::$name::$idx",
                            section = tag,
                            key = name,
                            originalValue = value,
                            proposedValue = value,
                            lineIndex = idx,
                            category = cat,
                            isKnownGraphicsParam = known,
                            riskLevel = if (known) "Baixo a Moderado" else "Alto (desconhecido)",
                            reason = if (known) "Atributo XML reconhecido." else "Atributo não catalogado.",
                            evidenceLevel = if (known) EvidenceLevel.CONFIRMED_BY_EVIDENCE else EvidenceLevel.UNCONFIRMED
                        )
                    )
                }
            } else {
                elementTextRegex.find(line)?.let { m ->
                    val tag = m.groupValues[1]
                    val value = m.groupValues[2].trim()
                    if (tag.isNotBlank() && value.isNotBlank()) {
                        val (cat, known) = classifyKey(tag)
                        result.add(
                            ConfigParameter(
                                id = "XML::$tag::$idx",
                                section = "XML",
                                key = tag,
                                originalValue = value,
                                proposedValue = value,
                                lineIndex = idx,
                                category = cat,
                                isKnownGraphicsParam = known,
                                riskLevel = if (known) "Baixo a Moderado" else "Alto (desconhecido)",
                                reason = if (known) "Tag XML reconhecida." else "Tag XML não catalogada.",
                                evidenceLevel = if (known) EvidenceLevel.CONFIRMED_BY_EVIDENCE else EvidenceLevel.UNCONFIRMED
                            )
                        )
                    }
                }
            }
        }
        return result
    }

    private fun classifyKey(rawKey: String): Pair<GraphicsCategory, Boolean> {
        val k = rawKey.lowercase()
        return when {
            "raytracing" in k || "r.raytracing" in k || "lumen" in k -> GraphicsCategory.RAY_TRACING to true
            "shadow" in k -> GraphicsCategory.SHADOWS to true
            "reflection" in k || "ssr" in k -> GraphicsCategory.REFLECTIONS to true
            "ambientocclusion" in k || "ssao" in k || "gtao" in k -> GraphicsCategory.AMBIENT_OCCLUSION to true
            "globalillumination" in k || "gi." in k -> GraphicsCategory.GLOBAL_ILLUMINATION to true
            "texture" in k -> GraphicsCategory.TEXTURES to true
            "resolutionquality" in k || "resolutionsize" in k || "screenpercentage" in k || "renderscale" in k -> GraphicsCategory.RESOLUTION to true
            "foliage" in k || "grass" in k || "vegetation" in k -> GraphicsCategory.FOLIAGE to true
            "viewdistance" in k || "drawdistance" in k || "lod" in k -> GraphicsCategory.VIEW_DISTANCE to true
            "postprocess" in k -> GraphicsCategory.POST_PROCESS to true
            "motionblur" in k -> GraphicsCategory.MOTION_BLUR to true
            "bloom" in k -> GraphicsCategory.BLOOM to true
            "antialiasing" in k || "aaquality" in k || "msaa" in k || "taa" in k -> GraphicsCategory.ANTI_ALIASING to true
            "effects" in k || "particle" in k -> GraphicsCategory.EFFECTS to true
            "frameratelimit" in k || "maxfps" in k || "targetframerate" in k || "fpslimit" in k || "fps" in k -> GraphicsCategory.FPS_LIMIT to true
            "vsync" in k -> GraphicsCategory.VSYNC to true
            else -> GraphicsCategory.OTHER to false
        }
    }

    /**
     * Proposes new values strictly on known keys that actually exist in the parsed file.
     * Unknown parameters are never modified automatically.
     */
    fun applyProfile(doc: ParsedConfigDocument, profile: GraphicsProfile): ParsedConfigDocument {
        if (profile == GraphicsProfile.CUSTOM) return doc
        val updated = doc.parameters.map { p ->
            if (!p.isKnownGraphicsParam) return@map p
            val isNumericInt = p.originalValue.toIntOrNull() != null
            val isNumericDouble = p.originalValue.contains('.') && p.originalValue.toDoubleOrNull() != null
            val isBool = p.originalValue.equals("true", true) || p.originalValue.equals("false", true)

            val (nextVal, reason) = when (p.category) {
                GraphicsCategory.SHADOWS,
                GraphicsCategory.REFLECTIONS,
                GraphicsCategory.AMBIENT_OCCLUSION,
                GraphicsCategory.GLOBAL_ILLUMINATION,
                GraphicsCategory.FOLIAGE,
                GraphicsCategory.VIEW_DISTANCE,
                GraphicsCategory.POST_PROCESS,
                GraphicsCategory.EFFECTS,
                GraphicsCategory.ANTI_ALIASING,
                GraphicsCategory.TEXTURES -> {
                    if (isNumericInt) {
                        val target = when (profile) {
                            GraphicsProfile.ULTRA_PERFORMANCE -> 0
                            GraphicsProfile.PERFORMANCE -> 1
                            GraphicsProfile.BALANCED -> 2
                            GraphicsProfile.QUALITY -> 3
                            GraphicsProfile.CUSTOM -> p.originalValue.toInt()
                        }
                        target.toString() to "Ajuste conservador de escalabilidade (perfil ${profile.labelPt})."
                    } else p.originalValue to "Tipo de valor não numérico mantido intacto por segurança."
                }
                GraphicsCategory.RESOLUTION -> {
                    if (isNumericDouble || isNumericInt) {
                        val current = p.originalValue.toDoubleOrNull() ?: 100.0
                        if (current in 10.0..150.0) {
                            val target = when (profile) {
                                GraphicsProfile.ULTRA_PERFORMANCE -> "65.0"
                                GraphicsProfile.PERFORMANCE -> "75.0"
                                GraphicsProfile.BALANCED -> "85.0"
                                GraphicsProfile.QUALITY -> "100.0"
                                GraphicsProfile.CUSTOM -> p.originalValue
                            }
                            val formatted = if (isNumericInt) target.substringBefore('.') else target
                            formatted to "Escala de resolução ajustada para perfil ${profile.labelPt} (não garante ganho fixo)."
                        } else p.originalValue to "Valor fora da faixa de porcentagem (10–150); mantido intacto."
                    } else p.originalValue to "Valor não numérico mantido intacto."
                }
                GraphicsCategory.MOTION_BLUR, GraphicsCategory.BLOOM, GraphicsCategory.RAY_TRACING -> {
                    when {
                        isBool -> {
                            val next = profile == GraphicsProfile.QUALITY
                            next.toString() to "Toggle alterado conforme perfil ${profile.labelPt}."
                        }
                        isNumericInt -> {
                            val next = if (profile == GraphicsProfile.QUALITY) "1" else "0"
                            next to "Redução de custo de pós-processamento/RT no perfil ${profile.labelPt}."
                        }
                        else -> p.originalValue to "Mantido intacto."
                    }
                }
                else -> p.originalValue to "Mantido intacto (ajuste apenas manual no FPS Lab)."
            }
            p.copy(proposedValue = nextVal, reason = reason)
        }
        return doc.copy(parameters = updated)
    }

    fun computeDiff(doc: ParsedConfigDocument): List<ConfigDiffLine> =
        doc.parameters
            .filter { it.proposedValue != it.originalValue }
            .map {
                ConfigDiffLine(
                    lineNumber = it.lineIndex + 1,
                    key = "${it.section}.${it.key}",
                    before = it.originalValue,
                    after = it.proposedValue,
                    reason = it.reason
                )
            }

    /**
     * Generates patched file content preserving unrelated lines and comments intact.
     */
    fun renderPatchedContent(doc: ParsedConfigDocument): String {
        val changed = doc.parameters.filter { it.proposedValue != it.originalValue }
        if (changed.isEmpty()) return doc.rawContent
        return when (doc.format) {
            "INI" -> {
                val lines = doc.rawContent.split("\n").toMutableList()
                for (p in changed) {
                    if (p.lineIndex in lines.indices) {
                        val raw = lines[p.lineIndex]
                        val eqIdx = raw.indexOf('=')
                        if (eqIdx > 0) {
                            val prefix = raw.substring(0, eqIdx + 1)
                            val spacing = if (raw.length > eqIdx + 1 && raw[eqIdx + 1] == ' ') " " else ""
                            lines[p.lineIndex] = "$prefix$spacing${p.proposedValue}"
                        }
                    }
                }
                lines.joinToString("\n")
            }
            "JSON" -> {
                runCatching {
                    val root = JSONObject(doc.rawContent)
                    for (p in changed) {
                        val pathParts = p.section.removePrefix("ROOT").trimStart('.').split('.').filter { it.isNotBlank() }
                        var cur = root
                        for (part in pathParts) {
                            cur = cur.optJSONObject(part) ?: break
                        }
                        val typed: Any = when {
                            p.proposedValue.equals("true", true) -> true
                            p.proposedValue.equals("false", true) -> false
                            p.proposedValue.toIntOrNull() != null -> p.proposedValue.toInt()
                            p.proposedValue.toDoubleOrNull() != null -> p.proposedValue.toDouble()
                            else -> p.proposedValue
                        }
                        cur.put(p.key, typed)
                    }
                    root.toString(2)
                }.getOrDefault(doc.rawContent)
            }
            else -> {
                val lines = doc.rawContent.split("\n").toMutableList()
                for (p in changed) {
                    if (p.lineIndex in lines.indices) {
                        val rawLine = lines[p.lineIndex]
                        lines[p.lineIndex] = if (rawLine.contains(Regex("""value\s*=\s*"[^"]*""""))) {
                            rawLine.replace(
                                Regex("""value\s*=\s*"[^"]*""""),
                                """value="${p.proposedValue}""""
                            )
                        } else {
                            rawLine.replace(
                                Regex("""(<${Regex.escape(p.key)}(?:\s+[^>]*)?>)[^<]*(</${Regex.escape(p.key)}>)"""),
                                "$1${p.proposedValue}$2"
                            )
                        }
                    }
                }
                lines.joinToString("\n")
            }
        }
    }
}
