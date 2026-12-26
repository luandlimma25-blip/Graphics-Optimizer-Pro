package com.example.engine

import com.example.core.EvidenceLevel
import com.example.core.HashUtils
import org.json.JSONArray
import org.json.JSONObject
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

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

enum class ConfigEngineHint(val labelPt: String) {
    UNREAL_ENGINE("Unreal Engine"),
    UNITY("Unity"),
    PROPRIETARY_OR_GENERIC("Engine proprietária / genérica")
}

enum class ConfigConfidence(val labelPt: String) {
    CONFIRMED_ENGINE_SCHEMA("Confirmado (schema de engine)"),
    IDENTIFIED_HEURISTIC("Identificado (heurística)"),
    UNCONFIRMED_UNKNOWN("Desconhecido (preservado)")
}

data class SyntaxValidationResult(
    val isValid: Boolean,
    val summary: String,
    val errors: List<String> = emptyList()
)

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
    val evidenceLevel: EvidenceLevel,
    val confidence: ConfigConfidence = if (isKnownGraphicsParam) ConfigConfidence.CONFIRMED_ENGINE_SCHEMA else ConfigConfidence.UNCONFIRMED_UNKNOWN
)

data class ParsedConfigDocument(
    val fileName: String,
    val format: String, // INI, JSON, XML
    val rawContent: String,
    val sha256: String,
    val parameters: List<ConfigParameter>,
    val detectedFpsKeys: List<ConfigParameter>,
    val missingStandardCategories: List<GraphicsCategory>,
    val engineHint: ConfigEngineHint = ConfigEngineHint.PROPRIETARY_OR_GENERIC,
    val engineEvidence: String = "Nenhum marcador conclusivo de engine pública encontrado.",
    val syntaxValidation: SyntaxValidationResult = SyntaxValidationResult(true, "Sintaxe válida."),
    val parseWarnings: List<String> = emptyList()
)

data class ConfigDiffLine(
    val lineNumber: Int,
    val key: String,
    val before: String,
    val after: String,
    val reason: String
)

object ConfigParserAndOptimizer {

    const val MAX_CONFIG_CHARS = 2_000_000 // ~2 MB text safety limit

    private val UNREAL_SCHEMA_KEYS = setOf(
        "sg.resolutionquality", "sg.viewdistancequality", "sg.antialiasingquality",
        "sg.shadowquality", "sg.globalilluminationquality", "sg.reflectionquality",
        "sg.postprocessquality", "sg.texturequality", "sg.effectsquality",
        "sg.foliagequality", "sg.shadingquality", "r.screenpercentage",
        "r.raytracing", "r.raytracing.reflections", "r.raytracing.shadows",
        "r.lumen.diffuseindirect.allow", "r.motionblurquality", "r.bloomquality",
        "r.ambientocclusionlevels", "r.ssr.quality", "r.viewdistancescale",
        "frameratelimit", "busevsync", "t.maxfps"
    )

    private val UNITY_SCHEMA_KEYS = setOf(
        "targetframerate", "vsynccount", "mastertexturelimit",
        "globaltexturemipmaplimit", "shadowresolution", "shadowdistance",
        "shadowcascades", "antialiasing", "anisotropicfiltering",
        "lodbias", "pixellightcount", "softparticles", "realtimereflectionprobes"
    )

    fun parse(fileName: String, rawContent: String): ParsedConfigDocument {
        val safeContent = if (rawContent.length > MAX_CONFIG_CHARS) rawContent.take(MAX_CONFIG_CHARS) else rawContent
        val warnings = mutableListOf<String>()
        if (rawContent.length > MAX_CONFIG_CHARS) {
            warnings.add("Arquivo truncado em $MAX_CONFIG_CHARS caracteres por proteção de memória.")
        }

        val hash = HashUtils.sha256(safeContent.toByteArray(Charsets.UTF_8))
        val lower = fileName.lowercase()
        val trimmed = safeContent.trimStart()
        val format = when {
            lower.endsWith(".json") || trimmed.startsWith("{") -> "JSON"
            lower.endsWith(".xml") || trimmed.startsWith("<") -> "XML"
            lower.endsWith(".ini") || lower.endsWith(".cfg") || lower.endsWith(".conf") -> "INI"
            trimmed.startsWith("[") && runCatching { JSONArray(trimmed) }.isSuccess -> "JSON"
            else -> "INI"
        }

        val (rawParams, extraWarnings) = when (format) {
            "JSON" -> parseJson(safeContent)
            "XML" -> parseXml(safeContent)
            else -> parseIni(safeContent)
        }
        warnings.addAll(extraWarnings)

        val (engineHint, engineEvidence) = detectEngineFromConfig(fileName, safeContent, rawParams)
        val params = rawParams.map { enrichWithEngineConfidence(it, engineHint) }

        val foundCategories = params.map { it.category }.toSet()
        val missing = GraphicsCategory.entries
            .filter { it != GraphicsCategory.OTHER && it !in foundCategories }
        val fpsKeys = params.filter { it.category == GraphicsCategory.FPS_LIMIT || it.category == GraphicsCategory.VSYNC }
        val syntax = validateSyntax(format, safeContent)

        return ParsedConfigDocument(
            fileName = fileName,
            format = format,
            rawContent = safeContent,
            sha256 = hash,
            parameters = params,
            detectedFpsKeys = fpsKeys,
            missingStandardCategories = missing,
            engineHint = engineHint,
            engineEvidence = engineEvidence,
            syntaxValidation = syntax,
            parseWarnings = warnings
        )
    }

    private fun detectEngineFromConfig(
        fileName: String,
        content: String,
        params: List<ConfigParameter>
    ): Pair<ConfigEngineHint, String> {
        val lowerName = fileName.lowercase()
        val sections = params.map { it.section.lowercase() }.toSet()
        val keys = params.map { it.key.lowercase() }.toSet()

        val hasUeSection = sections.any {
            it == "scalabilitygroups" || it.startsWith("/script/engine") || it.contains("systemsettings")
        }
        val ueKeysMatched = keys.filter { it in UNREAL_SCHEMA_KEYS || it.startsWith("sg.") || it.startsWith("r.") }
        if (hasUeSection || ueKeysMatched.isNotEmpty() || lowerName == "gameusersettings.ini" || lowerName == "scalability.ini") {
            val detail = buildList {
                if (hasUeSection) add("seção padrão UE")
                if (ueKeysMatched.isNotEmpty()) add("${ueKeysMatched.size} chave(s) UE (${ueKeysMatched.take(3).joinToString()})")
            }.joinToString(" · ").ifBlank { "nome de arquivo padrão Unreal ($fileName)" }
            return ConfigEngineHint.UNREAL_ENGINE to "Evidência: $detail"
        }

        val unityKeysMatched = keys.filter { it in UNITY_SCHEMA_KEYS }
        val hasUnityCue = content.contains("QualitySettings", ignoreCase = true) || sections.any { it.contains("unity") }
        if (hasUnityCue || unityKeysMatched.size >= 2 || (unityKeysMatched.isNotEmpty() && lowerName.contains("unity"))) {
            val detail = buildList {
                if (hasUnityCue) add("bloco QualitySettings/Unity")
                if (unityKeysMatched.isNotEmpty()) add("${unityKeysMatched.size} chave(s) Unity (${unityKeysMatched.take(3).joinToString()})")
            }.joinToString(" · ")
            return ConfigEngineHint.UNITY to "Evidência: $detail"
        }

        return ConfigEngineHint.PROPRIETARY_OR_GENERIC to
            "Sem schema público confirmado de Unreal/Unity; chaves reconhecidas por palavra são tratadas apenas como heurística."
    }

    private fun enrichWithEngineConfidence(p: ConfigParameter, engine: ConfigEngineHint): ConfigParameter {
        val k = p.key.lowercase()
        val isEngineSchemaMatch = when (engine) {
            ConfigEngineHint.UNREAL_ENGINE -> k in UNREAL_SCHEMA_KEYS
            ConfigEngineHint.UNITY -> k in UNITY_SCHEMA_KEYS
            ConfigEngineHint.PROPRIETARY_OR_GENERIC -> false
        }
        return when {
            isEngineSchemaMatch -> p.copy(
                confidence = ConfigConfidence.CONFIRMED_ENGINE_SCHEMA,
                evidenceLevel = EvidenceLevel.CONFIRMED_BY_EVIDENCE,
                riskLevel = if (p.category == GraphicsCategory.FPS_LIMIT || p.category == GraphicsCategory.VSYNC) "Baixo (manual)" else "Baixo a Moderado",
                reason = "Chave confirmada no schema padrão ${engine.labelPt}."
            )
            p.isKnownGraphicsParam -> p.copy(
                confidence = ConfigConfidence.IDENTIFIED_HEURISTIC,
                evidenceLevel = EvidenceLevel.UNCONFIRMED,
                riskLevel = "Moderado (confirmar no jogo)",
                reason = "Correspondência por nome ('${p.key}'), mas não confirmada em schema oficial de engine para este jogo."
            )
            else -> p.copy(
                confidence = ConfigConfidence.UNCONFIRMED_UNKNOWN,
                evidenceLevel = EvidenceLevel.UNCONFIRMED,
                riskLevel = "Alto (desconhecido)",
                reason = "Parâmetro não catalogado; preservado intacto e nunca modificado automaticamente."
            )
        }
    }

    private fun parseIni(content: String): Pair<List<ConfigParameter>, List<String>> {
        val lines = content.split("\n")
        val result = mutableListOf<ConfigParameter>()
        val warnings = mutableListOf<String>()
        var currentSection = "ROOT"
        lines.forEachIndexed { idx, rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith(";") || trimmed.startsWith("#")) return@forEachIndexed
            if (trimmed.startsWith("[")) {
                if (trimmed.endsWith("]")) {
                    currentSection = trimmed.substring(1, trimmed.length - 1).trim()
                } else {
                    warnings.add("Linha ${idx + 1}: seção INI sem fechamento ']'.")
                }
                return@forEachIndexed
            }
            val eqIdx = trimmed.indexOf('=')
            if (eqIdx > 0) {
                val key = trimmed.substring(0, eqIdx).trim()
                val rawValuePart = trimmed.substring(eqIdx + 1)
                val value = stripIniInlineComment(rawValuePart).trim()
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
        return result to warnings
    }

    private fun stripIniInlineComment(valueWithMaybeComment: String): String {
        var inQuotes = false
        for (i in valueWithMaybeComment.indices) {
            val c = valueWithMaybeComment[i]
            if (c == '"') inQuotes = !inQuotes
            if (!inQuotes && (c == ';' || c == '#') && (i == 0 || valueWithMaybeComment[i - 1].isWhitespace())) {
                return valueWithMaybeComment.substring(0, i)
            }
        }
        return valueWithMaybeComment
    }

    private fun parseJson(content: String): Pair<List<ConfigParameter>, List<String>> {
        val result = mutableListOf<ConfigParameter>()
        val warnings = mutableListOf<String>()
        val trimmed = content.trim()
        return try {
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                warnings.add("Raiz JSON é um array (${arr.length()} item(ns)); apenas objetos aninhados são listados como chaves.")
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i)
                    if (item != null) flattenJson(item, "ROOT[$i]", result)
                }
            } else {
                val root = JSONObject(trimmed)
                flattenJson(root, "ROOT", result)
            }
            result to warnings
        } catch (e: Exception) {
            warnings.add("JSON inválido: ${e.message ?: e.javaClass.simpleName}")
            emptyList<ConfigParameter>() to warnings
        }
    }

    private fun flattenJson(obj: JSONObject, prefix: String, out: MutableList<ConfigParameter>) {
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val v = obj.opt(key)
            if (v is JSONObject) {
                flattenJson(v, "$prefix/$key", out)
            } else if (v is JSONArray) {
                out.add(
                    ConfigParameter(
                        id = "$prefix::$key::${out.size}",
                        section = prefix,
                        key = key,
                        originalValue = v.toString(),
                        proposedValue = v.toString(),
                        lineIndex = out.size,
                        category = GraphicsCategory.OTHER,
                        isKnownGraphicsParam = false,
                        riskLevel = "Alto (array JSON)",
                        reason = "Array preservado intacto (edição automática desativada por segurança).",
                        evidenceLevel = EvidenceLevel.UNCONFIRMED,
                        confidence = ConfigConfidence.UNCONFIRMED_UNKNOWN
                    )
                )
            } else if (v != null && v != JSONObject.NULL) {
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

    private fun parseXml(content: String): Pair<List<ConfigParameter>, List<String>> {
        val result = mutableListOf<ConfigParameter>()
        val warnings = mutableListOf<String>()
        val attrTagRegex = Regex("""<([A-Za-z0-9_.:-]+)[^>]*name\s*=\s*"([^"]+)"[^>]*(?:value\s*=\s*"([^"]*)")?[^>]*>([^<]*)</?""")
        val elementTextRegex = Regex("""^\s*<([A-Za-z0-9_.:-]+)(?:\s+[^>]*)?>([^<]+)</\1>\s*$""")
        val lines = content.split("\n")
        lines.forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("<!--") || trimmed.startsWith("<?xml")) return@forEachIndexed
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
        return result to warnings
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
     * Never creates new keys and never modifies unknown parameters.
     */
    fun applyProfile(doc: ParsedConfigDocument, profile: GraphicsProfile): ParsedConfigDocument {
        if (profile == GraphicsProfile.CUSTOM) return doc
        val updated = doc.parameters.map { p ->
            if (!p.isKnownGraphicsParam) return@map p
            val isNumericInt = p.originalValue.toIntOrNull() != null
            val isNumericDouble = p.originalValue.toDoubleOrNull() != null && !isNumericInt
            val isBool = p.originalValue.equals("true", true) || p.originalValue.equals("false", true)
            val trustNote = if (p.confidence == ConfigConfidence.CONFIRMED_ENGINE_SCHEMA)
                "Schema ${doc.engineHint.labelPt} confirmado"
            else
                "Sugestão heurística — valide o efeito no jogo"

            val (nextVal, reason) = when (p.category) {
                GraphicsCategory.SHADOWS,
                GraphicsCategory.REFLECTIONS,
                GraphicsCategory.AMBIENT_OCCLUSION,
                GraphicsCategory.GLOBAL_ILLUMINATION,
                GraphicsCategory.TEXTURES,
                GraphicsCategory.FOLIAGE,
                GraphicsCategory.VIEW_DISTANCE,
                GraphicsCategory.POST_PROCESS,
                GraphicsCategory.ANTI_ALIASING,
                GraphicsCategory.EFFECTS -> {
                    if (isNumericInt) {
                        val orig = p.originalValue.toInt()
                        val target = when (profile) {
                            GraphicsProfile.ULTRA_PERFORMANCE -> 0
                            GraphicsProfile.PERFORMANCE -> 1.coerceAtMost(orig.coerceAtLeast(1))
                            GraphicsProfile.BALANCED -> 2.coerceAtMost(orig.coerceAtLeast(2))
                            GraphicsProfile.QUALITY -> 3.coerceAtLeast(orig)
                            GraphicsProfile.CUSTOM -> orig
                        }
                        target.toString() to "Perfil ${profile.labelPt} ($trustNote)."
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
                            formatted to "Escala de resolução ajustada para perfil ${profile.labelPt} ($trustNote; não garante ganho fixo de FPS)."
                        } else p.originalValue to "Valor fora da faixa de porcentagem (10–150); mantido intacto."
                    } else p.originalValue to "Valor não numérico mantido intacto."
                }
                GraphicsCategory.MOTION_BLUR, GraphicsCategory.BLOOM, GraphicsCategory.RAY_TRACING -> {
                    when {
                        isBool -> {
                            val next = profile == GraphicsProfile.QUALITY
                            next.toString() to "Toggle ajustado para perfil ${profile.labelPt} ($trustNote)."
                        }
                        isNumericInt -> {
                            val next = if (profile == GraphicsProfile.QUALITY) "1" else "0"
                            next to "Redução de custo de pós-processamento/RT (${profile.labelPt}, $trustNote)."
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
     * Generates patched file content preserving unrelated lines, unknown keys, and inline comments.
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
                            val afterEq = raw.substring(eqIdx + 1)
                            val valueOnly = stripIniInlineComment(afterEq)
                            val inlineComment = afterEq.substring(valueOnly.length)
                            val leadingSpace = valueOnly.takeWhile { it.isWhitespace() }
                            val trailingSpace = valueOnly.takeLastWhile { it.isWhitespace() }.takeIf { inlineComment.isNotEmpty() }.orEmpty()
                            lines[p.lineIndex] = "$prefix$leadingSpace${p.proposedValue}$trailingSpace$inlineComment"
                        }
                    }
                }
                lines.joinToString("\n")
            }
            "JSON" -> {
                runCatching {
                    val trimmed = doc.rawContent.trim()
                    if (trimmed.startsWith("[")) {
                        val rootArr = JSONArray(trimmed)
                        for (p in changed) {
                            val idxMatch = Regex("""ROOT\[(\d+)](.*)""").find(p.section) ?: continue
                            val arrIdx = idxMatch.groupValues[1].toIntOrNull() ?: continue
                            var cur = rootArr.optJSONObject(arrIdx) ?: continue
                            val subPath = idxMatch.groupValues[2].trimStart('/').split('/').filter { it.isNotBlank() }
                            for (part in subPath) cur = cur.optJSONObject(part) ?: break
                            cur.put(p.key, parseTypedJsonValue(p.proposedValue))
                        }
                        rootArr.toString(2)
                    } else {
                        val root = JSONObject(trimmed)
                        for (p in changed) {
                            val pathParts = p.section.removePrefix("ROOT").trimStart('/').split('/').filter { it.isNotBlank() }
                            var cur = root
                            for (part in pathParts) {
                                cur = cur.optJSONObject(part) ?: break
                            }
                            cur.put(p.key, parseTypedJsonValue(p.proposedValue))
                        }
                        root.toString(2)
                    }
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

    private fun parseTypedJsonValue(raw: String): Any = when {
        raw.equals("true", true) -> true
        raw.equals("false", true) -> false
        raw.toIntOrNull() != null -> raw.toInt()
        raw.toDoubleOrNull() != null -> raw.toDouble()
        else -> raw
    }

    fun validateSyntax(format: String, content: String): SyntaxValidationResult = when (format.uppercase()) {
        "JSON" -> runCatching {
            val trimmed = content.trim()
            if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)
            SyntaxValidationResult(true, "JSON bem formado.")
        }.getOrElse {
            SyntaxValidationResult(false, "Erro de sintaxe JSON.", listOf(it.message ?: it.javaClass.simpleName))
        }
        "XML" -> runCatching {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            }
            factory.newDocumentBuilder().parse(InputSource(StringReader(content)))
            SyntaxValidationResult(true, "XML bem formado.")
        }.getOrElse {
            SyntaxValidationResult(false, "Erro de sintaxe XML.", listOf(it.message ?: it.javaClass.simpleName))
        }
        else -> {
            val errs = mutableListOf<String>()
            content.split("\n").forEachIndexed { idx, line ->
                val t = line.trim()
                if (t.isNotEmpty() && !t.startsWith(";") && !t.startsWith("#")) {
                    if (t.startsWith("[") && !t.endsWith("]")) {
                        errs.add("Linha ${idx + 1}: seção '[' sem fechamento ']'.")
                    } else if (!t.startsWith("[") && !t.contains("=")) {
                        errs.add("Linha ${idx + 1}: entrada sem separador '='.")
                    }
                }
            }
            if (errs.isEmpty()) SyntaxValidationResult(true, "INI válido.")
            else SyntaxValidationResult(false, "${errs.size} alerta(s) de sintaxe INI.", errs.take(5))
        }
    }
}
