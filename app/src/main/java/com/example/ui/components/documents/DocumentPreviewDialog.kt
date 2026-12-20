package com.example.ui.components.documents

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.example.data.model.documents.LabDocument
import com.example.data.repository.documents.DocumentRepository
import com.example.ui.components.documents.viewer.DocumentLaunchRequest
import com.example.ui.components.documents.viewer.DocumentSourceType
import com.example.ui.components.documents.viewer.UniversalDocumentViewerDialog

/**
 * Delegates cloud [LabDocument] previews directly to the unified [UniversalDocumentViewerDialog],
 * preserving strict `allowExport` / `SecureScreenEffect` folder policies while unlocking 2-finger zoom,
 * Excel formula recalculation, DOCX/text editing, and PDF annotations.
 */
@Composable
fun DocumentPreviewDialog(
    doc: LabDocument,
    allowExport: Boolean,
    documentRepository: DocumentRepository,
    isDownloading: Boolean = false,
    onDownload: (LabDocument) -> Unit,
    onDismiss: () -> Unit
) {
    val _unusedDownloadFlag = isDownloading
    val _unusedCallback = onDownload
    val request = remember(doc.id, doc.fileName, doc.mimeType, allowExport, _unusedDownloadFlag, _unusedCallback) {
        DocumentLaunchRequest(
            id = "cloud_${doc.id}_${doc.updatedAt?.seconds ?: 0L}",
            title = doc.title,
            fileName = doc.fileName,
            mimeType = doc.mimeType,
            fileExtension = doc.fileExtension,
            fileSizeLabel = doc.fileSize,
            sourceType = DocumentSourceType.CLOUD_LAB_DOC,
            allowExport = allowExport,
            allowOverwrite = false,
            allowUpload = allowExport,
            cloudDoc = doc,
            documentRepository = documentRepository
        )
    }

    UniversalDocumentViewerDialog(
        request = request,
        documentRepository = documentRepository,
        onDismiss = onDismiss
    )
}
