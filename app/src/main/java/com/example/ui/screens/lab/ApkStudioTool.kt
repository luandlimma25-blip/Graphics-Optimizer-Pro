package com.example.ui.screens.lab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.EvidenceLevel
import com.example.core.HashUtils
import com.example.engine.ApkSignatureReport
import com.example.engine.RepackSignResult
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.EvidenceBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.KeyValueRow
import com.example.ui.theme.LocalGameForgeColors

@Composable
fun ApkStudioTool(
    activeApkName: String?,
    signatureReport: ApkSignatureReport?,
    repackResult: RepackSignResult?,
    isBusy: Boolean,
    onImportApk: () -> Unit,
    onVerifySignature: () -> Unit,
    onPatchAndSign: (String, String) -> Unit,
    onExportSignedApk: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var patchEntry by remember { mutableStateOf("") }
    var patchContent by remember { mutableStateOf("") }
    var showSignApproval by remember { mutableStateOf(false) }
    val sem = LocalGameForgeColors.current

    if (showSignApproval && activeApkName != null) {
        val hasPatch = patchEntry.isNotBlank()
        AlertDialog(
            onDismissRequest = { showSignApproval = false },
            title = { Text("Confirmar reconstrução e assinatura") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Você está prestes a reconstruir e assinar \"$activeApkName\" com uma chave RSA-2048 local (esquemas v1/v2/v3 via Android apksig).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        if (hasPatch) "Patch interno solicitado: \"$patchEntry\" (${patchContent.toByteArray().size} byte(s))."
                        else "Nenhum patch interno informado — apenas reconstrução e nova assinatura.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Atenção: a nova assinatura substitui o certificado original. O APK gerado não poderá atualizar por cima do aplicativo original sem desinstalação prévia, e não é instalado silenciosamente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.estimated
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignApproval = false
                        onPatchAndSign(patchEntry, patchContent)
                    },
                    modifier = Modifier.testTag("apk_studio_confirm_sign_button")
                ) {
                    Text("Aprovar e assinar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignApproval = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar ao Laboratório")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("APK Modification Studio", style = MaterialTheme.typography.titleLarge)
                Text("Verificação e assinatura real Android apksig v1/v2/v3", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onImportApk, enabled = !isBusy, modifier = Modifier.weight(1f).testTag("apk_studio_import")) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Importar APK")
                    }
                    OutlinedButton(
                        onClick = onVerifySignature,
                        enabled = activeApkName != null && !isBusy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Verificar")
                    }
                }
            }

            if (activeApkName == null) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Filled.Build,
                        title = "Nenhum APK carregado",
                        description = "Importe um APK via SAF para verificar assinaturas v1/v2/v3 com Android apksig, aplicar patch seguro de assets/config e reassinar com chave RSA-2048 local."
                    )
                }
            } else {
                item {
                    GlassCard {
                        Text("APK ativo: $activeApkName", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Aviso: APKs reassinados com chave local não atualizam sobre o app original instalado sem desinstalação prévia. O app nunca instala o APK silenciosamente.",
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.estimated
                        )
                    }
                }

                signatureReport?.let { sig ->
                    item {
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Relatório apksig", style = MaterialTheme.typography.titleMedium)
                                EvidenceBadge(
                                    level = if (sig.isVerified) EvidenceLevel.CONFIRMED_BY_EVIDENCE else EvidenceLevel.INCOMPATIBLE
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            KeyValueRow("SHA-256 APK", HashUtils.shortHash(sig.sha256), monoValue = true)
                            KeyValueRow("Esquemas", "v1=${sig.v1Verified} · v2=${sig.v2Verified} · v3=${sig.v3Verified}", monoValue = true)
                            sig.signerSubjects.forEachIndexed { idx, subj ->
                                KeyValueRow("Assinante #${idx + 1}", subj)
                            }
                            sig.signerCertSha256.forEachIndexed { idx, h ->
                                KeyValueRow("Cert SHA-256 #${idx + 1}", HashUtils.shortHash(h), monoValue = true)
                            }
                            if (sig.errors.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Erros reais:", style = MaterialTheme.typography.labelSmall, color = sem.error)
                                sig.errors.take(5).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = sem.error) }
                            }
                        }
                    }
                }

                item {
                    GlassCard {
                        Text("Patch opcional + Reconstrução + Assinatura", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = patchEntry,
                            onValueChange = { patchEntry = it },
                            label = { Text("Caminho interno no APK (opcional)") },
                            placeholder = { Text("Ex.: assets/config/settings.ini") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = patchContent,
                            onValueChange = { patchContent = it },
                            label = { Text("Conteúdo de substituição (se informar caminho)") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { showSignApproval = true },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().testTag("apk_studio_sign")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text("Reconstruir e assinar (RSA-2048 local)")
                        }
                    }
                }

                repackResult?.let { res ->
                    item {
                        GlassCard(containerColor = if (res.verification.isVerified) sem.confirmedBg else sem.errorBg) {
                            Text("Resultado da assinatura", style = MaterialTheme.typography.titleMedium)
                            KeyValueRow("SHA-256 antes", HashUtils.shortHash(res.sha256Before), monoValue = true)
                            KeyValueRow("SHA-256 depois", HashUtils.shortHash(res.sha256After), monoValue = true)
                            KeyValueRow("Entradas patch", res.entriesModified.toString())
                            KeyValueRow("Verificado apksig", res.verification.isVerified.toString())
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = onExportSignedApk, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Exportar APK assinado (SAF)")
                            }
                        }
                    }
                }
            }
        }
    }
}
