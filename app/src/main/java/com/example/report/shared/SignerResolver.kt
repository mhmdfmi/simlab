package com.example.report.shared

import com.example.data.model.shared.Lab
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStageState
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.model.reporting.ReportSignature
import com.example.data.model.access.UserRole
import com.example.data.repository.governance.ReportSignatoryPerson
import com.example.data.repository.governance.SystemReportSignatory
import com.example.domain.procurement.ProcurementWorkflow

data class LoadedSignatureAsset(
    val signature: ReportSignature? = null,
    val pngBytes: ByteArray? = null,
    val loadFailed: Boolean = false
)

object SignerResolver {

    fun defaultOptionsForReport(
        reportType: ReportType,
        signatory: SystemReportSignatory
    ): SignerOptions {
        val cfg = signatory.configForReport(reportType.code)
        if (cfg.useDefault) return defaultSignerOptions()
        return mapOf(
            SignerKey.PENGELOLA to SignerOption(enabled = cfg.enablePengelola, mode = SignerMode.MANUAL),
            SignerKey.KEPALA_LAB to SignerOption(enabled = cfg.enableKepalaLab, mode = SignerMode.MANUAL),
            SignerKey.KAPROG to SignerOption(enabled = cfg.enableKaprog, mode = SignerMode.MANUAL)
        )
    }

    fun applyPerReportOverrides(
        reportType: ReportType,
        signatory: SystemReportSignatory,
        majorId: String = "",
        majorCode: String = ""
    ): SystemReportSignatory {
        val cfg = signatory.configForReport(reportType.code)
        if (cfg.useDefault) return signatory

        val nextHeadUid = cfg.headOfLabUid.ifBlank { signatory.headOfLabUid }
        val nextHeadName = cfg.headOfLabName.ifBlank { signatory.headOfLabName }
        val nextHeadNip = cfg.headOfLabNip.ifBlank { signatory.headOfLabNip }
        val nextHeadTitle = cfg.headOfLabTitle.ifBlank { signatory.headOfLabTitle }

        val nextKaprogMap = signatory.kaprogSignatories.toMutableMap()
        if (cfg.kaprogUid.isNotBlank() || cfg.kaprogName.isNotBlank()) {
            val baseKaprog = resolveKaprogPerson(signatory, majorId, majorCode)
            val overridePerson = ReportSignatoryPerson(
                uid = cfg.kaprogUid.ifBlank { baseKaprog?.uid.orEmpty() },
                name = cfg.kaprogName.ifBlank { baseKaprog?.name.orEmpty() },
                nip = cfg.kaprogNip.ifBlank { baseKaprog?.nip.orEmpty() },
                position = cfg.kaprogPosition.ifBlank {
                    baseKaprog?.position.orEmpty().ifBlank {
                        "Kepala Program Jurusan ${majorCode.trim().uppercase().ifBlank { "Lab" }}"
                    }
                }
            )
            val idKey = majorId.trim()
            val codeKey = majorCode.trim().uppercase()
            if (idKey.isNotBlank()) nextKaprogMap[idKey] = overridePerson
            if (codeKey.isNotBlank()) nextKaprogMap[codeKey] = overridePerson
            nextKaprogMap["DEFAULT"] = overridePerson
        }

        return signatory.copy(
            headOfLabUid = nextHeadUid,
            headOfLabName = nextHeadName,
            headOfLabNip = nextHeadNip,
            headOfLabTitle = nextHeadTitle,
            kaprogSignatories = nextKaprogMap
        )
    }

    fun resolveForReportType(
        reportType: ReportType,
        lab: Lab?,
        signatory: SystemReportSignatory,
        options: SignerOptions,
        signaturesByUid: Map<String, LoadedSignatureAsset>,
        majorIdFallback: String = "",
        majorCodeFallback: String = ""
    ): List<ResolvedSigner> {
        val targetMajorId = lab?.effectiveMajorId().orEmpty().ifBlank { majorIdFallback.trim() }
        val effectiveMajorCode = lab?.effectiveMajorCode().orEmpty().ifBlank { majorCodeFallback.trim().uppercase() }
        val effectiveSignatory = applyPerReportOverrides(reportType, signatory, targetMajorId, effectiveMajorCode)
        val kaprogPerson = resolveKaprogPerson(effectiveSignatory, targetMajorId, effectiveMajorCode)
            ?: effectiveSignatory.kaprogSignatories["DEFAULT"]
            ?: effectiveSignatory.kaprogSignatories.values.firstOrNull()

        val pengelolaOpt = options[SignerKey.PENGELOLA] ?: SignerOption()
        val kepalaOpt = options[SignerKey.KEPALA_LAB] ?: SignerOption()
        val kaprogOpt = options[SignerKey.KAPROG] ?: SignerOption()

        val pengelolaTitle = lab?.picPosition?.ifBlank { "Pengelola Laboratorium" } ?: "Pengelola Laboratorium"
        val pengelolaName = lab?.picName.orEmpty()
        val pengelolaNip = lab?.picNip.orEmpty()
        val pengelolaUid = lab?.picUserId.orEmpty()

        return listOf(
            resolveSingleSigner(
                key = SignerKey.PENGELOLA,
                option = pengelolaOpt,
                preLabel = "Dibuat oleh,",
                roleTitle = formatRoleTitle(pengelolaTitle),
                name = pengelolaName,
                nip = pengelolaNip,
                uid = pengelolaUid,
                digitalPreconditionMet = true,
                digitalPreconditionFailReason = null,
                signedAtText = "",
                signaturesByUid = signaturesByUid
            ),
            resolveSingleSigner(
                key = SignerKey.KEPALA_LAB,
                option = kepalaOpt,
                preLabel = "Diperiksa oleh,",
                roleTitle = formatRoleTitle(effectiveSignatory.headOfLabTitle.ifBlank { "Kepala Laboratorium" }),
                name = effectiveSignatory.headOfLabName,
                nip = effectiveSignatory.headOfLabNip,
                uid = effectiveSignatory.headOfLabUid,
                digitalPreconditionMet = true,
                digitalPreconditionFailReason = null,
                signedAtText = "",
                signaturesByUid = signaturesByUid
            ),
            resolveSingleSigner(
                key = SignerKey.KAPROG,
                option = kaprogOpt,
                preLabel = "Mengetahui,",
                roleTitle = formatRoleTitle(
                    kaprogPerson?.position.orEmpty().ifBlank {
                        "Kepala Program Jurusan ${effectiveMajorCode.ifBlank { "Lab" }}"
                    }
                ),
                name = kaprogPerson?.name.orEmpty(),
                nip = kaprogPerson?.nip.orEmpty(),
                uid = kaprogPerson?.uid.orEmpty(),
                digitalPreconditionMet = true,
                digitalPreconditionFailReason = null,
                signedAtText = "",
                signaturesByUid = signaturesByUid
            )
        )
    }

    fun resolveForInventory(
        lab: Lab,
        signatory: SystemReportSignatory,
        options: SignerOptions,
        signaturesByUid: Map<String, LoadedSignatureAsset>,
        majorCodeFallback: String = ""
    ): List<ResolvedSigner> = resolveForReportType(
        reportType = ReportType.INVENTORY,
        lab = lab,
        signatory = signatory,
        options = options,
        signaturesByUid = signaturesByUid,
        majorCodeFallback = majorCodeFallback
    )

    fun resolveForProcurement(
        request: ProcurementRequest,
        signatory: SystemReportSignatory,
        options: SignerOptions,
        signaturesByUid: Map<String, LoadedSignatureAsset>,
        timeZoneId: String = "Asia/Jakarta"
    ): List<ResolvedSigner> {
        val majorCode = request.majorCode.trim().uppercase()
        val kaprogPerson = resolveKaprogPerson(signatory, request.majorId.trim(), majorCode)

        val pengelolaRawOpt = options[SignerKey.PENGELOLA] ?: SignerOption()
        val kepalaOpt = options[SignerKey.KEPALA_LAB] ?: SignerOption()
        val kaprogOpt = options[SignerKey.KAPROG] ?: SignerOption()

        val requesterIsKepala = request.createdByRole.equals(UserRole.KEPALA_LAB_TIK.code, ignoreCase = true)
        val requesterIsKaprog = request.createdByRole.equals(UserRole.KAPROG.code, ignoreCase = true)

        val duplicateReason = when {
            requesterIsKepala && kepalaOpt.enabled ->
                "Pemohon adalah Kepala Lab; tanda tangan tercetak di kolom Kepala Lab"
            requesterIsKaprog && kaprogOpt.enabled ->
                "Pemohon adalah Kaprog; tanda tangan tercetak di kolom Kaprog"
            else -> null
        }

        val effectivePengelolaOpt = if (duplicateReason != null) {
            pengelolaRawOpt.copy(enabled = false)
        } else {
            pengelolaRawOpt
        }

        val kepalaStage = request.approvals[ProcurementWorkflow.STAGE_KEPALA_LAB]
        val kepalaState = kepalaStage?.stageState ?: ProcurementStageState.PENDING
        val kepalaApproved = kepalaState == ProcurementStageState.APPROVED
        val kaprogStage = request.approvals[ProcurementWorkflow.STAGE_KAPROG]
        val kaprogState = kaprogStage?.stageState ?: ProcurementStageState.PENDING
        val kaprogApproved = kaprogState == ProcurementStageState.APPROVED

        val pengelolaSignedAt = request.submittedAt?.toDate()?.time?.takeIf { it > 0L }?.let {
            IndonesianNumber.formatTanggalPendek(it, timeZoneId)
        }.orEmpty()
        val kepalaSignedAt = if (kepalaApproved) {
            kepalaStage?.at?.toDate()?.time?.takeIf { it > 0L }?.let {
                IndonesianNumber.formatTanggalPendek(it, timeZoneId)
            }.orEmpty()
        } else ""
        val kaprogSignedAt = if (kaprogApproved) {
            kaprogStage?.at?.toDate()?.time?.takeIf { it > 0L }?.let {
                IndonesianNumber.formatTanggalPendek(it, timeZoneId)
            }.orEmpty()
        } else ""

        val kepalaFailReason = when (kepalaState) {
            ProcurementStageState.SKIPPED -> "Tahap Kepala Lab dilewati kebijakan/Creator; tanda tangan beralih ke Manual."
            ProcurementStageState.AUTO_PASSED_24H -> "Tahap Kepala Lab lolos otomatis 24 jam; tanda tangan beralih ke Manual."
            else -> "Tahap Kepala Lab belum disetujui; tanda tangan beralih ke Manual."
        }
        val kaprogFailReason = when (kaprogState) {
            ProcurementStageState.SKIPPED -> "Tahap Kaprog dilewati kebijakan/Creator; tanda tangan beralih ke Manual."
            ProcurementStageState.AUTO_PASSED_24H -> "Tahap Kaprog lolos otomatis 24 jam; tanda tangan beralih ke Manual."
            else -> "Tahap Kaprog belum disetujui; tanda tangan beralih ke Manual."
        }

        return listOf(
            resolveSingleSigner(
                key = SignerKey.PENGELOLA,
                option = effectivePengelolaOpt,
                preLabel = "Pemohon,",
                roleTitle = formatRoleTitle(request.createdByPosition.ifBlank { "Pengelola Laboratorium" }),
                name = request.createdByName,
                nip = request.createdByNip,
                uid = request.createdBy,
                digitalPreconditionMet = request.statusEnum != ProcurementStatus.DRAFT,
                digitalPreconditionFailReason = "Pengajuan masih Draft; tanda tangan beralih ke Manual.",
                signedAtText = pengelolaSignedAt,
                signaturesByUid = signaturesByUid,
                autoDisabledReason = duplicateReason
            ),
            resolveSingleSigner(
                key = SignerKey.KEPALA_LAB,
                option = kepalaOpt,
                preLabel = "Menyetujui,",
                roleTitle = formatRoleTitle(
                    if (kepalaApproved) {
                        kepalaStage?.byPosition.orEmpty().ifBlank { signatory.headOfLabTitle.ifBlank { "Kepala Laboratorium" } }
                    } else {
                        signatory.headOfLabTitle.ifBlank { "Kepala Laboratorium" }
                    }
                ),
                name = if (kepalaApproved) {
                    kepalaStage?.byName.orEmpty().ifBlank { signatory.headOfLabName }
                } else {
                    signatory.headOfLabName
                },
                nip = if (kepalaApproved) {
                    kepalaStage?.byNip.orEmpty().ifBlank { signatory.headOfLabNip }
                } else {
                    signatory.headOfLabNip
                },
                uid = if (kepalaApproved) kepalaStage?.byUid.orEmpty() else "",
                digitalPreconditionMet = kepalaApproved,
                digitalPreconditionFailReason = kepalaFailReason,
                signedAtText = kepalaSignedAt,
                signaturesByUid = signaturesByUid
            ),
            resolveSingleSigner(
                key = SignerKey.KAPROG,
                option = kaprogOpt,
                preLabel = "Menyetujui,",
                roleTitle = formatRoleTitle(
                    if (kaprogApproved) {
                        kaprogStage?.byPosition.orEmpty().ifBlank {
                            kaprogPerson?.position.orEmpty().ifBlank {
                                "Kepala Program Jurusan ${majorCode.ifBlank { "Lab" }}"
                            }
                        }
                    } else {
                        kaprogPerson?.position.orEmpty().ifBlank {
                            "Kepala Program Jurusan ${majorCode.ifBlank { "Lab" }}"
                        }
                    }
                ),
                name = if (kaprogApproved) {
                    kaprogStage?.byName.orEmpty().ifBlank { kaprogPerson?.name.orEmpty() }
                } else {
                    kaprogPerson?.name.orEmpty()
                },
                nip = if (kaprogApproved) {
                    kaprogStage?.byNip.orEmpty().ifBlank { kaprogPerson?.nip.orEmpty() }
                } else {
                    kaprogPerson?.nip.orEmpty()
                },
                uid = if (kaprogApproved) kaprogStage?.byUid.orEmpty() else "",
                digitalPreconditionMet = kaprogApproved,
                digitalPreconditionFailReason = kaprogFailReason,
                signedAtText = kaprogSignedAt,
                signaturesByUid = signaturesByUid
            )
        )
    }

    fun resolveKaprogPerson(
        signatory: SystemReportSignatory,
        majorId: String,
        majorCode: String
    ): ReportSignatoryPerson? {
        val cleanId = majorId.trim()
        val cleanCode = majorCode.trim().uppercase()
        if (cleanId.isNotBlank()) {
            signatory.kaprogSignatories[cleanId]?.let { return it }
            signatory.kaprogSignatories.entries.firstOrNull { it.key.equals(cleanId, ignoreCase = true) }
                ?.value?.let { return it }
        }
        if (cleanCode.isNotBlank()) {
            signatory.kaprogSignatories.entries.firstOrNull { it.key.equals(cleanCode, ignoreCase = true) }
                ?.value?.let { return it }
        }
        return null
    }

    private fun resolveSingleSigner(
        key: SignerKey,
        option: SignerOption,
        preLabel: String,
        roleTitle: String,
        name: String,
        nip: String,
        uid: String,
        digitalPreconditionMet: Boolean,
        digitalPreconditionFailReason: String?,
        signedAtText: String,
        signaturesByUid: Map<String, LoadedSignatureAsset>,
        autoDisabledReason: String? = null
    ): ResolvedSigner {
        val cleanUid = uid.trim()
        var effectiveMode = option.mode
        var resolvedPng: ByteArray? = null
        var warning: String? = null

        if (option.enabled && option.mode == SignerMode.DIGITAL) {
            val loaded = if (cleanUid.isNotBlank()) signaturesByUid[cleanUid] else null
            when {
                !digitalPreconditionMet -> {
                    effectiveMode = SignerMode.MANUAL
                    warning = digitalPreconditionFailReason ?: "Syarat tanda tangan digital belum terpenuhi; beralih ke Manual."
                }
                cleanUid.isBlank() -> {
                    effectiveMode = SignerMode.MANUAL
                    warning = "Akun penandatangan belum ditautkan; beralih ke Manual."
                }
                loaded == null || loaded.loadFailed -> {
                    effectiveMode = SignerMode.MANUAL
                    warning = if (loaded?.loadFailed == true) {
                        "Gagal membaca gambar tanda tangan digital; beralih ke Manual."
                    } else {
                        "Pemilik akun belum menyimpan tanda tangan digital; beralih ke Manual."
                    }
                }
                loaded.signature == null -> {
                    effectiveMode = SignerMode.MANUAL
                    warning = "Pemilik akun belum menyimpan tanda tangan digital; beralih ke Manual."
                }
                !loaded.signature.allowReportUse -> {
                    effectiveMode = SignerMode.MANUAL
                    warning = "Izin cetak tanda tangan digital pemilik akun sedang dimatikan; beralih ke Manual."
                }
                loaded.pngBytes == null || loaded.pngBytes.isEmpty() -> {
                    effectiveMode = SignerMode.MANUAL
                    warning = "Gambar tanda tangan tidak valid; beralih ke Manual."
                }
                else -> {
                    resolvedPng = loaded.pngBytes
                }
            }
        } else if (!option.enabled) {
            effectiveMode = SignerMode.MANUAL
        }

        return ResolvedSigner(
            key = key,
            enabled = option.enabled,
            requestedMode = option.mode,
            effectiveMode = effectiveMode,
            preLabel = preLabel,
            roleTitle = roleTitle,
            name = name.trim(),
            nip = nip.trim(),
            signatureImageKey = if (resolvedPng != null) "sig_${key.name.lowercase()}" else null,
            signaturePng = resolvedPng,
            signedAtText = signedAtText,
            warning = warning,
            autoDisabledReason = autoDisabledReason
        )
    }

    internal fun formatRoleTitle(raw: String): String {
        val clean = raw.trim()
        if (clean.isBlank()) return ""
        return if (clean.endsWith(",")) clean else "$clean,"
    }

    fun buildSignatureBlock(
        resolvedSigners: List<ResolvedSigner>,
        cityLine: String,
        dateLong: String,
        isProcurement: Boolean
    ): ReportBlock.SignatureBlock? {
        val active = resolvedSigners.filter { it.enabled }.sortedBy { it.key.ordinal }
        if (active.isEmpty()) return null
        val headerDate = "${IndonesianNumber.cityPart(cityLine)}, $dateLong"
        val cols = active.mapIndexed { idx, signer ->
            val isRightmost = idx == active.lastIndex
            val caption = when {
                signer.effectiveMode != SignerMode.DIGITAL -> ""
                isProcurement && signer.signedAtText.isNotBlank() -> "TTD elektronik • ${signer.signedAtText}"
                else -> "TTD elektronik"
            }
            SignatureColumn(
                key = signer.key,
                dateLine = if (isRightmost) headerDate else "",
                preText = signer.preLabel,
                roleTitle = signer.roleTitle,
                mode = signer.effectiveMode,
                signatureImageKey = if (signer.effectiveMode == SignerMode.DIGITAL) signer.signatureImageKey else null,
                captionText = caption,
                nameText = signer.name.ifBlank { ReportPalette.EMPTY_NAME_PLACEHOLDER },
                nipText = "NIP/NBM. ${signer.nip.ifBlank { ReportPalette.EMPTY_NIP_PLACEHOLDER }}"
            )
        }
        return ReportBlock.SignatureBlock(columns = cols, singleColumnRightThird = true)
    }
}
