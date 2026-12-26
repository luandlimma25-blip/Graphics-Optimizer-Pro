package com.example.core

enum class EvidenceLevel(val labelPt: String) {
    CONFIRMED_BY_EVIDENCE("Confirmado por evidência"),
    PROBABLE("Provável"),
    HYPOTHESIS("Hipótese"),
    UNCONFIRMED("Não confirmado"),
    INCONCLUSIVE("Inconclusivo"),
    INCOMPATIBLE("Incompatível")
}

enum class DataOrigin(val labelPt: String) {
    REAL("Dado real"),
    ESTIMATED("Estimado"),
    AI_HYPOTHESIS("Hipótese da IA"),
    UNAVAILABLE("Indisponível"),
    INTERNAL_TEST("Teste interno")
}

data class ProvenanceInfo(
    val fileName: String,
    val filePath: String,
    val sha256: String,
    val toolName: String,
    val toolVersion: String,
    val method: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val evidenceSummary: String,
    val outcome: String,
    val error: String? = null
)

object HonestMessages {
    const val CANNOT_CONFIRM = "Não foi possível confirmar essa informação com os dados disponíveis."
    const val FILE_INACCESSIBLE = "Arquivo inacessível com as permissões atuais."
    const val PARAM_NOT_FOUND = "Parâmetro não identificado nos arquivos analisados."
}
