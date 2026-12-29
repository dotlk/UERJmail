package com.uerjmail.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.uerjmail.data.offline.OfflineMailCache
import com.uerjmail.data.parser.EmailBodySelector
import com.uerjmail.data.remote.SOGoMailService
import com.uerjmail.data.remote.mailLoadMessage
import com.uerjmail.domain.model.EmailMessage
import com.uerjmail.domain.model.MailFolder

@Composable
fun EmailDetailsScreen(
    email: String,
    message: EmailMessage,
    folder: MailFolder,
    mailService: SOGoMailService,
    offlineMailCache: OfflineMailCache?,
    darkTheme: Boolean,
    isFavoriteLoading: Boolean,
    favoriteErrorMessage: String?,
    onToggleFavorite: () -> Unit,
    isDeleteLoading: Boolean,
    deleteErrorMessage: String?,
    onDeleteMessage: () -> Unit,
    isMarkingRead: Boolean,
    markReadErrorMessage: String?,
    onMarkRead: () -> Unit,
    isDraft: Boolean,
    draftEditErrorMessage: String?,
    onEditDraft: () -> Unit,
    onReply: () -> Unit,
    onBack: () -> Unit
) {
    var isLoading by remember {
        mutableStateOf(true)
    }

    var emailDetails by remember {
        mutableStateOf<com.uerjmail.domain.model.EmailDetails?>(null)
    }

    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }
    var isShowingOfflineDetails by remember { mutableStateOf(false) }

    var renderedHtml by remember {
        mutableStateOf<String?>(null)
    }

    LaunchedEffect(email, message.uid, folder) {
        isLoading = true
        errorMessage = null
        isShowingOfflineDetails = false
        emailDetails = null
        renderedHtml = null

        val result = mailService.getEmailDetails(
            email = email,
            uid = message.uid,
            folder = folder
        )

        result.onSuccess { details ->
            emailDetails = details
            val receivedAt = offlineMailCache?.parseReceivedAtMillis(message.receivedAt)
                ?: offlineMailCache?.parseReceivedAtMillis(details.date)
            offlineMailCache?.saveOpenedDetails(email, folder, message, details, receivedAt)
        }

        result.onFailure { exception ->
            offlineMailCache?.pruneExpired()
            val cached = offlineMailCache?.details(email, folder, message.uid)
            if (cached != null) {
                emailDetails = cached
                isShowingOfflineDetails = true
            } else {
                errorMessage = exception.mailLoadMessage("Não foi possível carregar a mensagem.")
            }
        }

        isLoading = false
    }

    val details = emailDetails
    val effectiveIsDraft = isDraft || details?.isDraft == true

    val body = remember(details?.parts) {
        EmailBodySelector.select(details?.parts)
    }
    val displayBody = remember(body) {
        val selectedBody = body
        val isSogoWrappedPlainText = selectedBody != null &&
            selectedBody.contentType.startsWith("text/plain", ignoreCase = true) &&
            sogoPlainContentWrapperPattern.containsMatchIn(selectedBody.content)
        if (isSogoWrappedPlainText) {
            selectedBody?.copy(content = composerBodyAsPlainText(selectedBody.content, isHtml = true))
        } else {
            selectedBody
        }
    }

    val attachments = remember(details?.parts) {
        details?.parts?.findAttachments().orEmpty()
    }

    LaunchedEffect(displayBody?.content, displayBody?.contentType, details?.parts, isShowingOfflineDetails) {
        renderedHtml = null

        if (displayBody == null) {
            return@LaunchedEffect
        }

        renderedHtml = if (
            displayBody.contentType.startsWith("text/html", ignoreCase = true)
        ) {
            if (isShowingOfflineDetails) {
                displayBody.content
            } else {
                ExternalImageLoader.enableExternalImages(
                    mailService.embedInlineImages(html = displayBody.content, parts = details?.parts)
                )
            }
        } else {
            displayBody.content
        }
    }

    val sender = details?.from?.firstOrNull() ?: message.senders.firstOrNull()
    val recipientAddresses = details?.to?.takeIf { it.isNotEmpty() } ?: message.recipients
    val hasUndisclosedRecipients = recipientAddresses.any { recipient ->
        listOfNotNull(recipient.name, recipient.email).any {
            it.contains("undisclosed-recipients", ignoreCase = true)
        }
    }
    val recipients = recipientAddresses
        .filterNot { recipient ->
            listOfNotNull(recipient.name, recipient.email).any {
                it.contains("undisclosed-recipients", ignoreCase = true)
            }
        }
        .map { recipient ->
            recipient.name?.takeIf { it.isNotBlank() }
                ?.let { "$it <${recipient.email}>" }
                ?: recipient.email
        }
        .ifEmpty {
            if (hasUndisclosedRecipients) listOf("Destinatários não divulgados") else emptyList()
        }

    EmailMessageScreen(
        subject = details?.subject?.ifBlank { message.subject } ?: message.subject,
        senderName = sender?.name.orEmpty(),
        senderAddress = sender?.email.orEmpty(),
        recipients = recipients,
        date = details?.date.orEmpty().ifBlank { message.relativeDate },
        darkTheme = darkTheme,
        bodyContent = displayBody?.content,
        bodyContentType = displayBody?.contentType,
        renderedHtml = renderedHtml,
        emailResourceBaseUrl = details?.messageUrl,
        isLoading = isLoading,
        errorMessage = errorMessage,
        statusMessage = if (isShowingOfflineDetails) {
            "Sem conexão. Esta mensagem está salva neste dispositivo; anexos exigem conexão para baixar."
        } else null,
        isRead = message.isRead,
        isMarkingRead = isMarkingRead,
        markReadErrorMessage = markReadErrorMessage,
        onMarkRead = onMarkRead,
        isFavorite = message.isFlagged,
        isFavoriteLoading = isFavoriteLoading,
        favoriteErrorMessage = favoriteErrorMessage,
        onToggleFavorite = onToggleFavorite,
        isInTrash = folder == MailFolder.Trash,
        isDeleteLoading = isDeleteLoading,
        deleteErrorMessage = deleteErrorMessage,
        onDeleteMessage = onDeleteMessage,
        isDraft = effectiveIsDraft,
        draftEditErrorMessage = draftEditErrorMessage,
        onEditDraft = onEditDraft,
        onReply = onReply,
        attachments = attachments,
        email = email,
        mailService = mailService,
        onBack = onBack
    )
}
