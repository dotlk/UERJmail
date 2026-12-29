
package com.uerjmail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uerjmail.data.parser.EmailBodySelector
import com.uerjmail.data.remote.HttpClientFactory
import com.uerjmail.data.remote.SOGoAuthService
import com.uerjmail.data.remote.SOGoMailService
import com.uerjmail.data.remote.mailLoadMessage
import com.uerjmail.data.offline.OfflineMailCache
import com.uerjmail.data.session.InMemoryLoginSessionStore
import com.uerjmail.data.session.LoginSessionStore
import com.uerjmail.data.remote.SOGoComposeDraft
import com.uerjmail.data.remote.SOGoDraftAttachment
import com.uerjmail.data.remote.SOGoOutgoingMessage
import com.uerjmail.domain.model.EmailPart
import com.uerjmail.domain.model.EmailMessage
import com.uerjmail.domain.model.FavoriteMessage
import com.uerjmail.domain.model.Inbox
import com.uerjmail.domain.model.MailFolder
import com.uerjmail.domain.model.NotificationMessageTarget
import com.uerjmail.ui.EmailMessageScreen
import com.uerjmail.ui.ComposeEmailScreen
import com.uerjmail.ui.ComposeAttachmentFile
import com.uerjmail.ui.ComposeAttachmentItem
import com.uerjmail.ui.rememberComposeAttachmentPicker
import com.uerjmail.ui.rememberAttachmentOpener
import com.uerjmail.ui.DeveloperSignature
import com.uerjmail.ui.ExternalImageLoader
import com.uerjmail.ui.FavoriteButton
import com.uerjmail.ui.SenderAvatar
import com.uerjmail.ui.savedStarCheckIcon
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import com.uerjmail.data.offline.syncOfflineInbox
import uerjmail.composeapp.generated.resources.Res
import uerjmail.composeapp.generated.resources.uerj_logo

@Composable
fun App(
    sessionStore: LoginSessionStore? = null,
    offlineMailCache: OfflineMailCache? = null,
    onRequestNotifications: () -> Unit = {},
    notificationMessageTarget: NotificationMessageTarget? = null,
    onNotificationMessageHandled: () -> Unit = {}
) {
    val systemDarkTheme = isSystemInDarkTheme()
    var darkThemeOverride by remember { mutableStateOf<Boolean?>(null) }
    val darkTheme = darkThemeOverride ?: systemDarkTheme

    UerjMailTheme(darkTheme = darkTheme) {
        val activeSessionStore = remember(sessionStore) {
            sessionStore ?: InMemoryLoginSessionStore()
        }
        val httpClient = remember(activeSessionStore) {
            HttpClientFactory.create(activeSessionStore.cookiesStorage)
        }

        val authService = remember {
            SOGoAuthService(httpClient)
        }

        val mailService = remember {
            SOGoMailService(httpClient)
        }

        var authenticatedEmail by remember {
            mutableStateOf<String?>(null)
        }

        var displayName by remember {
            mutableStateOf("")
        }
        var isRestoringSession by remember { mutableStateOf(true) }

        LaunchedEffect(activeSessionStore) {
            val savedSession = runCatching { activeSessionStore.loadSession() }.getOrNull()
            if (savedSession != null && mailService.hasInvalidSession(savedSession.email)) {
                offlineMailCache?.clearAccount(savedSession.email)
                activeSessionStore.clear()
            } else {
                authenticatedEmail = savedSession?.email
                displayName = savedSession?.displayName.orEmpty()
                if (savedSession != null) onRequestNotifications()
            }
            isRestoringSession = false
        }

        DisposableEffect(httpClient) {
            onDispose {
                httpClient.close()
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize()
        ) {
            if (isRestoringSession) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (authenticatedEmail == null) {
                LoginScreen(
                    authService = authService,
                    sessionStore = activeSessionStore,
                    onLoginSuccess = { email, name ->
                        activeSessionStore.saveSession(email, name)
                        authenticatedEmail = email
                        displayName = name
                        onRequestNotifications()
                    }
                )
            } else {
                InboxScreen(
                    email = authenticatedEmail!!,
                    displayName = displayName,
                    mailService = mailService,
                    offlineMailCache = offlineMailCache,
                    darkTheme = darkTheme,
                    themeIsSystem = darkThemeOverride == null,
                    onSetDarkTheme = { darkThemeOverride = it },
                    notificationMessageTarget = notificationMessageTarget,
                    onNotificationMessageHandled = onNotificationMessageHandled,
                    onInboxMessageUidsObserved = { uids ->
                        activeSessionStore.saveKnownInboxMessageUids(uids)
                    },
                    onSignOut = {
                        offlineMailCache?.clearAccount(authenticatedEmail.orEmpty())
                        activeSessionStore.clear()
                        authenticatedEmail = null
                        displayName = ""
                    }
                )
            }
        }
    }
}

@Composable
fun LoginScreen(
    authService: SOGoAuthService,
    sessionStore: LoginSessionStore,
    onLoginSuccess: suspend (String, String) -> Unit
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val keyboardVisible = rememberKeyboardVisible()
    val emailBringIntoViewRequester = remember { BringIntoViewRequester() }
    val passwordBringIntoViewRequester = remember { BringIntoViewRequester() }
    var emailIsFocused by remember { mutableStateOf(false) }
    var passwordIsFocused by remember { mutableStateOf(false) }
    val compactForInput = keyboardVisible && (emailIsFocused || passwordIsFocused)

    LaunchedEffect(keyboardVisible, emailIsFocused) {
        if (keyboardVisible && emailIsFocused) emailBringIntoViewRequester.bringIntoView()
    }
    LaunchedEffect(keyboardVisible, passwordIsFocused) {
        if (keyboardVisible && passwordIsFocused) passwordBringIntoViewRequester.bringIntoView()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val viewportHeight = maxHeight
        val viewportWidth = maxWidth
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(
                            min = (viewportHeight - (if (compactForInput) 16.dp else 56.dp))
                                .coerceAtLeast(0.dp)
                        )
                        .padding(
                            horizontal = if (viewportWidth < 360.dp) 16.dp else 24.dp,
                            vertical = if (compactForInput) 8.dp else 32.dp
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (compactForInput) {
                        Spacer(modifier = Modifier.height(8.dp))
                    } else {
                        LoginBrand()
                        Spacer(modifier = Modifier.height(32.dp))
                    }

                    Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) {
            Column(
                modifier = Modifier.padding(
                    if (viewportWidth < 360.dp) 16.dp else 22.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    "Acesse sua conta",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "Entre com sua conta institucional.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        if (errorMessage != null) errorMessage = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(emailBringIntoViewRequester)
                        .onFocusChanged { emailIsFocused = it.isFocused },
                    label = { Text("E-mail institucional") },
                    placeholder = { Text("seuemail@graduacao.uerj.br") },
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    maxLines = 1,
                    enabled = !isLoading,
                    textStyle = if (viewportWidth < 360.dp) {
                        MaterialTheme.typography.bodyMedium
                    } else {
                        MaterialTheme.typography.bodyLarge
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                    )
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        if (errorMessage != null) errorMessage = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(passwordBringIntoViewRequester)
                        .onFocusChanged { passwordIsFocused = it.isFocused },
                    label = { Text("Senha") },
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    enabled = !isLoading,
                    visualTransformation = PasswordVisualTransformation(),
                    textStyle = MaterialTheme.typography.bodyLarge,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { keyboardController?.hide() }
                    )
                )
                Button(
                    onClick = {
                coroutineScope.launch {
                    isLoading = true
                    errorMessage = null

                    sessionStore.prepareForLogin()

                    val result = authService.login(
                        email = email.trim(),
                        password = password
                    )

                    result.onSuccess { response ->
                        onLoginSuccess(
                            email.trim(),
                            response.cn ?: "Usuário"
                        )
                    }

                    result.onFailure { exception ->
                        errorMessage = exception.message
                            ?: "Não foi possível realizar o login."
                    }

                    isLoading = false
                }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(),
                    enabled = email.isNotBlank() && password.isNotBlank() && !isLoading
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Entrar", style = MaterialTheme.typography.labelLarge)
                    }
                }
                errorMessage?.let { message ->
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
                }
            }
            if (!compactForInput) {
                DeveloperSignature(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                )
            }
        }
    }
}
}

@Composable
fun InboxScreen(
    email: String,
    displayName: String,
    mailService: SOGoMailService,
    offlineMailCache: OfflineMailCache?,
    darkTheme: Boolean,
    themeIsSystem: Boolean,
    onSetDarkTheme: (Boolean?) -> Unit,
    notificationMessageTarget: NotificationMessageTarget?,
    onNotificationMessageHandled: () -> Unit,
    onInboxMessageUidsObserved: suspend (List<Long>) -> Unit,
    onSignOut: suspend () -> Unit
) {
    val attachmentOpener = rememberAttachmentOpener()
    var inbox by remember {
        mutableStateOf<Inbox?>(null)
    }

    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }

    var isLoading by remember {
        mutableStateOf(false)
    }
    var isShowingOfflineData by remember { mutableStateOf(false) }
    var offlineSyncStatus by remember { mutableStateOf<String?>(null) }
    var offlineSyncJob by remember { mutableStateOf<Job?>(null) }

    var reloadKey by remember {
        mutableIntStateOf(0)
    }
    var manualRefreshRequestId by remember { mutableIntStateOf(0) }
    var handledManualRefreshRequestId by remember(email) { mutableIntStateOf(0) }
    var manualRefreshFolder by remember(email) { mutableStateOf<MailFolder?>(null) }

    var unreadCounts by remember(email) {
        mutableStateOf<Map<MailFolder, Int>?>(null)
    }
    var unreadCountsRefreshKey by remember {
        mutableIntStateOf(0)
    }
    val totalUnreadCount = unreadCounts?.values?.sumOf { it } ?: 0

    var selectedMessage by remember {
        mutableStateOf<EmailMessage?>(null)
    }
    var composeDraft by remember { mutableStateOf<SOGoComposeDraft?>(null) }
    var isEditingExistingDraft by remember { mutableStateOf(false) }
    var isCreatingComposeDraft by remember { mutableStateOf(false) }
    var isComposeActionLoading by remember { mutableStateOf(false) }
    var composeErrorMessage by remember { mutableStateOf<String?>(null) }
    var composeTo by remember { mutableStateOf("") }
    var composeCc by remember { mutableStateOf("") }
    var composeBcc by remember { mutableStateOf("") }
    var composeSubject by remember { mutableStateOf("") }
    var composeBody by remember { mutableStateOf("") }
    var composeInitialBody by remember { mutableStateOf("") }
    var composeQuotedHtml by remember { mutableStateOf<String?>(null) }
    var composeInitialQuotedHtml by remember { mutableStateOf<String?>(null) }
    var composeIsReplyDraft by remember { mutableStateOf(false) }
    var composeAttachments by remember { mutableStateOf<List<SOGoDraftAttachment>>(emptyList()) }
    var composeServerAttachments by remember { mutableStateOf<List<SOGoDraftAttachment>>(emptyList()) }
    var composeLocalAttachmentUris by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var isUploadingComposeAttachments by remember { mutableStateOf(false) }
    var openingComposeAttachment by remember { mutableStateOf<String?>(null) }

    var selectedFolder by remember {
        mutableStateOf(MailFolder.Inbox)
    }

    var showUnreadOnly by remember { mutableStateOf(false) }
    var visibleMessageLimit by remember { mutableIntStateOf(30) }
    var selectedMessageKeys by remember {
        mutableStateOf<Set<Pair<MailFolder, Long>>>(emptySet())
    }
    var showBulkDeleteConfirmation by remember { mutableStateOf(false) }
    var showEmptyTrashConfirmation by remember { mutableStateOf(false) }
    var showSignOutConfirmation by remember { mutableStateOf(false) }
    var isBulkActionLoading by remember { mutableStateOf(false) }
    var bulkActionError by remember { mutableStateOf<String?>(null) }
    var isMarkingOpenMessageRead by remember { mutableStateOf(false) }
    var markReadErrorMessage by remember { mutableStateOf<String?>(null) }
    var showSaved by remember { mutableStateOf(false) }
    var savedMessages by remember { mutableStateOf<List<FavoriteMessage>?>(null) }

    val favoriteRequests = remember {
        mutableStateMapOf<Triple<String, MailFolder, Long>, Boolean>()
    }
    val favoriteErrors = remember {
        mutableStateMapOf<Triple<String, MailFolder, Long>, String>()
    }
    var isDeletingMessage by remember { mutableStateOf(false) }
    var deleteErrorMessage by remember { mutableStateOf<String?>(null) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()
    val inboxListState = rememberLazyListState()
    var appearanceMenuExpanded by remember { mutableStateOf(false) }
    val folderIcons = remember { MailFolder.entries.associateWith(::mailFolderIcon) }
    val menuIcon = remember { mailboxActionIcon("menu") }
    val refreshIcon = remember { mailboxActionIcon("refresh") }
    val attachmentIcon = remember { mailboxActionIcon("attachment") }
    val appearanceIcons = remember {
        mapOf(
            "system" to mailboxActionIcon("theme_system"),
            "light" to mailboxActionIcon("theme_light"),
            "dark" to mailboxActionIcon("theme_dark")
        )
    }

    fun composeMessageValue(): SOGoOutgoingMessage {
        fun recipients(value: String): List<String> = value
            .split(',', ';', '\n')
            .map(String::trim)
            .filter(String::isNotBlank)
            .map { recipient ->
                if ('<' in recipient && recipient.endsWith(">")) recipient
                else "<$recipient>"
            }

        val quotedHtml = composeQuotedHtml.orEmpty()
        val outgoingText = if (quotedHtml.isBlank()) {
            composeBody
        } else {
            buildString {
                if (composeBody.isNotBlank()) {
                    append(plainTextAsHtml(composeBody))
                    append("<br><br>")
                }
                append(quotedHtml)
            }
        }

        return SOGoOutgoingMessage(
            from = composeDraft?.from?.ifBlank { email } ?: email,
            to = recipients(composeTo),
            cc = recipients(composeCc),
            bcc = recipients(composeBcc),
            subject = composeSubject,
            text = outgoingText,
            isHtml = quotedHtml.isNotBlank()
        )
    }

    fun loadDraftIntoComposer(
        draft: SOGoComposeDraft,
        isExisting: Boolean,
        isReply: Boolean = false
    ) {
        val replyContent = splitReplyContent(draft.text, draft.isHtml)
        composeDraft = draft
        isEditingExistingDraft = isExisting
        composeIsReplyDraft = isReply && !isExisting
        composeTo = draft.to.joinToString(", ")
        composeCc = draft.cc.joinToString(", ")
        composeBcc = draft.bcc.joinToString(", ")
        composeSubject = draft.subject
        composeBody = replyContent.editableText
        composeInitialBody = replyContent.editableText
        composeQuotedHtml = replyContent.quotedHtml
        composeInitialQuotedHtml = replyContent.quotedHtml
        composeAttachments = draft.attachments
        composeServerAttachments = draft.attachments
        composeLocalAttachmentUris = emptyMap()
    }

    fun hasUnsavedComposeChanges(draft: SOGoComposeDraft): Boolean =
        composeTo != draft.to.joinToString(", ") ||
            composeCc != draft.cc.joinToString(", ") ||
            composeBcc != draft.bcc.joinToString(", ") ||
            composeSubject != draft.subject ||
            composeBody != composeInitialBody ||
            composeQuotedHtml != composeInitialQuotedHtml ||
            composeAttachments != draft.attachments ||
            composeServerAttachments != composeAttachments

    fun hasNewComposeContent(): Boolean =
        composeTo.isNotBlank() || composeCc.isNotBlank() || composeBcc.isNotBlank() ||
            composeSubject.isNotBlank() || composeBody.isNotBlank() ||
            composeAttachments.isNotEmpty() || composeServerAttachments.isNotEmpty()

    fun resetComposerState() {
        composeDraft = null
        isEditingExistingDraft = false
        composeIsReplyDraft = false
        composeTo = ""
        composeCc = ""
        composeBcc = ""
        composeSubject = ""
        composeBody = ""
        composeInitialBody = ""
        composeQuotedHtml = null
        composeInitialQuotedHtml = null
        composeAttachments = emptyList()
        composeServerAttachments = emptyList()
        composeLocalAttachmentUris = emptyMap()
        composeErrorMessage = null
    }

    suspend fun reconcileComposeAttachments(
        draft: SOGoComposeDraft,
        keepFilenames: Set<String>
    ): Boolean {
        val pendingRemoval = composeServerAttachments.filterNot { it.filename in keepFilenames }
        for (attachment in pendingRemoval) {
            var removed = false
            mailService.removeComposeAttachment(draft, attachment.filename)
                .onSuccess {
                    composeServerAttachments = composeServerAttachments.filterNot {
                        it.filename == attachment.filename
                    }
                    removed = true
                }
                .onFailure { exception ->
                    composeErrorMessage = exception.message
                        ?: "Não foi possível remover ${attachment.filename}."
                }
            if (!removed) return false
        }
        return true
    }

    fun startComposing() {
        if (isCreatingComposeDraft || composeDraft != null) return
        isCreatingComposeDraft = true
        composeErrorMessage = null
        coroutineScope.launch {
            mailService.createComposeDraft(email)
                .onSuccess { draft ->
                    loadDraftIntoComposer(draft, isExisting = false)
                }
                .onFailure { exception ->
                    composeErrorMessage = exception.message
                        ?: "Não foi possível iniciar uma nova mensagem."
                }
            isCreatingComposeDraft = false
        }
    }

    fun editExistingDraft(folder: MailFolder, uid: Long) {
        if (isCreatingComposeDraft || composeDraft != null) return
        isCreatingComposeDraft = true
        composeErrorMessage = null
        coroutineScope.launch {
            mailService.openComposeDraft(email, folder, uid)
                .onSuccess { draft -> loadDraftIntoComposer(draft, isExisting = true) }
                .onFailure { exception ->
                    composeErrorMessage = exception.message
                        ?: "Não foi possível abrir o rascunho."
                }
            isCreatingComposeDraft = false
        }
    }

    fun startReplying(folder: MailFolder, uid: Long) {
        if (isCreatingComposeDraft || composeDraft != null) return
        isCreatingComposeDraft = true
        composeErrorMessage = null
        coroutineScope.launch {
            mailService.createReplyDraft(
                email = email,
                folder = folder,
                uid = uid
            ).onSuccess { draft ->
                loadDraftIntoComposer(draft, isExisting = false, isReply = true)
            }.onFailure { exception ->
                composeErrorMessage = exception.message
                    ?: "Não foi possível preparar a resposta."
            }
            isCreatingComposeDraft = false
        }
    }

    fun closeComposer(saveDraft: Boolean) {
        val draft = composeDraft ?: return
        val hasContent = hasNewComposeContent()
        if (!saveDraft) {
            isComposeActionLoading = true
            composeErrorMessage = null
            coroutineScope.launch {
                val isTemporaryReply = composeIsReplyDraft && !isEditingExistingDraft
                val keepFilenames = if (isEditingExistingDraft) {
                    draft.attachments.mapTo(mutableSetOf()) { it.filename }
                } else {
                    emptySet()
                }
                if (isTemporaryReply) {
                    mailService.discardComposeDraft(draft)
                        .onSuccess { resetComposerState() }
                        .onFailure { exception ->
                            composeErrorMessage = exception.message
                                ?: "Não foi possível descartar o rascunho de resposta."
                        }
                } else if (reconcileComposeAttachments(draft, keepFilenames)) {
                        resetComposerState()
                }
                isComposeActionLoading = false
            }
            return
        }
        if (composeIsReplyDraft && !isEditingExistingDraft && !hasUnsavedComposeChanges(draft)) {
            isComposeActionLoading = true
            composeErrorMessage = null
            coroutineScope.launch {
                mailService.discardComposeDraft(draft)
                    .onSuccess { resetComposerState() }
                    .onFailure { exception ->
                        composeErrorMessage = exception.message
                            ?: "Não foi possível descartar o rascunho de resposta."
                    }
                isComposeActionLoading = false
            }
            return
        }
        if (!isEditingExistingDraft && !hasContent) {
            resetComposerState()
            return
        }
        if (isEditingExistingDraft && !hasUnsavedComposeChanges(draft)) {
            resetComposerState()
            return
        }
        isComposeActionLoading = true
        composeErrorMessage = null
        coroutineScope.launch {
            val keeps = composeAttachments.mapTo(mutableSetOf()) { it.filename }
            val attachmentsReconciled = reconcileComposeAttachments(draft, keeps)
            if (attachmentsReconciled) {
                if (!isEditingExistingDraft && !hasNewComposeContent()) {
                    resetComposerState()
                } else {
                    mailService.saveComposeDraft(draft, composeMessageValue())
                        .onSuccess {
                            resetComposerState()
                            selectedMessage = null
                            if (selectedFolder == MailFolder.Drafts || showSaved) reloadKey++
                        }
                        .onFailure { exception ->
                            composeErrorMessage = exception.message
                                ?: "Não foi possível salvar o rascunho."
                        }
                }
            }
            isComposeActionLoading = false
        }
    }

    fun sendComposedMessage() {
        val draft = composeDraft ?: return
        val message = composeMessageValue()
        val invalidRecipients = (message.to + message.cc + message.bcc).any { rawRecipient ->
            val address = if ('<' in rawRecipient && rawRecipient.endsWith(">")) {
                rawRecipient.substringAfterLast('<').removeSuffix(">")
            } else rawRecipient
            !address.contains('@') || address.substringAfterLast('@').let { domain ->
                domain.isBlank() || !domain.contains('.')
            }
        }
        if (message.to.isEmpty() && message.cc.isEmpty() && message.bcc.isEmpty()) {
            composeErrorMessage = "Adicione pelo menos um destinatário."
            return
        }
        if (invalidRecipients) {
            composeErrorMessage = "Confira os endereços de e-mail informados."
            return
        }

        isComposeActionLoading = true
        composeErrorMessage = null
        coroutineScope.launch {
            val keeps = composeAttachments.mapTo(mutableSetOf()) { it.filename }
            val attachmentsReconciled = reconcileComposeAttachments(draft, keeps)
            if (attachmentsReconciled) mailService.sendComposeDraft(draft, message)
                .onSuccess {
                    resetComposerState()
                    selectedMessage = null
                    if (selectedFolder == MailFolder.Drafts || showSaved) reloadKey++
                }
                .onFailure { exception ->
                    composeErrorMessage = exception.message
                        ?: "Não foi possível enviar a mensagem."
                }
            isComposeActionLoading = false
        }
    }

    val launchComposeAttachmentPicker = rememberComposeAttachmentPicker { files: List<ComposeAttachmentFile> ->
        val draft = composeDraft
        if (draft != null && !isUploadingComposeAttachments) {
            coroutineScope.launch {
                isUploadingComposeAttachments = true
                composeErrorMessage = null
                for (file in files) {
                    mailService.uploadComposeAttachment(
                        draft = draft,
                        filename = file.filename,
                        mimeType = file.mimeType,
                        bytes = file.bytes
                    ).onSuccess { attachment ->
                        composeAttachments = composeAttachments + attachment
                        composeServerAttachments = composeServerAttachments + attachment
                        file.sourceUri?.let { sourceUri ->
                            composeLocalAttachmentUris = composeLocalAttachmentUris +
                                (attachment.filename to sourceUri)
                        }
                    }.onFailure { exception ->
                        composeErrorMessage = exception.message
                            ?: "Não foi possível anexar ${file.filename}."
                    }
                }
                isUploadingComposeAttachments = false
            }
        }
    }

    fun removeComposeAttachment(filename: String) {
        if (isUploadingComposeAttachments || isComposeActionLoading) return
        composeAttachments = composeAttachments.filterNot { it.filename == filename }
        composeLocalAttachmentUris = composeLocalAttachmentUris - filename
    }

    fun openComposeAttachment(filename: String) {
        if (isUploadingComposeAttachments || isComposeActionLoading || openingComposeAttachment != null) return
        val attachment = composeAttachments.firstOrNull { it.filename == filename } ?: return
        val downloadUrl = attachment.downloadUrl
        val localSourceUri = composeLocalAttachmentUris[filename]
        if (localSourceUri.isNullOrBlank() && downloadUrl.isNullOrBlank()) {
            composeErrorMessage = "Não foi possível abrir o arquivo ${attachment.filename}."
            return
        }

        coroutineScope.launch {
            openingComposeAttachment = filename
            composeErrorMessage = null
            attachmentOpener(
                EmailPart(
                    contentType = attachment.mimeType,
                    filename = attachment.filename,
                    size = attachment.sizeBytes.toString(),
                    downloadUrl = downloadUrl
                ),
                mailService,
                localSourceUri
            ).onFailure { exception ->
                composeErrorMessage = exception.message
                    ?: "Não foi possível abrir ${attachment.filename}."
            }
            openingComposeAttachment = null
        }
    }

    fun toggleMessageFavorite(message: EmailMessage, folder: MailFolder) {
        val requestKey = Triple(email, folder, message.uid)
        if (favoriteRequests[requestKey] == true) return

        favoriteRequests[requestKey] = true
        favoriteErrors.remove(requestKey)
        coroutineScope.launch {
            try {
                val newFavoriteState = !message.isFlagged
                val result = mailService.setMessageFlagged(
                    email = email,
                    uid = message.uid,
                    folder = folder,
                    isFlagged = newFavoriteState
                )

                result.onSuccess {
                    if (showSaved) {
                        savedMessages = savedMessages?.mapNotNull { favorite ->
                            if (favorite.sourceFolder == folder && favorite.message.uid == message.uid) {
                                if (newFavoriteState) {
                                    favorite.copy(message = favorite.message.copy(isFlagged = true))
                                } else null
                            } else favorite
                        }
                    } else if (selectedFolder == folder) {
                        inbox = inbox?.let { currentInbox ->
                            currentInbox.copy(
                                messages = currentInbox.messages.map { listedMessage ->
                                    if (listedMessage.uid == message.uid) {
                                        listedMessage.copy(isFlagged = newFavoriteState)
                                    } else {
                                        listedMessage
                                    }
                                }
                            )
                        }
                    }
                    selectedMessage = selectedMessage
                        ?.takeIf { selectedFolder == folder && it.uid == message.uid }
                        ?.copy(isFlagged = newFavoriteState)
                }

                result.onFailure { exception ->
                    favoriteErrors[requestKey] = exception.message
                        ?: "Não foi possível atualizar o favorito."
                }
            } catch (exception: Exception) {
                favoriteErrors[requestKey] = exception.message
                    ?: "Não foi possível atualizar o favorito."
            } finally {
                favoriteRequests.remove(requestKey)
            }
        }
    }

    fun deleteOpenMessage(message: EmailMessage, folder: MailFolder) {
        if (isDeletingMessage) return

        isDeletingMessage = true
        deleteErrorMessage = null
        coroutineScope.launch {
            try {
                val result = mailService.deleteMessage(
                    email = email,
                    uid = message.uid,
                    folder = folder
                )

                result.onSuccess {
                    savedMessages = savedMessages?.filterNot { favorite ->
                        favorite.sourceFolder == folder && favorite.message.uid == message.uid
                    }
                    if (selectedFolder == folder) {
                        inbox = inbox?.copy(
                            messages = inbox?.messages.orEmpty().filterNot { it.uid == message.uid }
                        )
                    }
                    if (selectedFolder == folder && selectedMessage?.uid == message.uid) {
                        selectedMessage = null
                    }
                    reloadKey++
                }
                result.onFailure { exception ->
                    if (selectedFolder == folder && selectedMessage?.uid == message.uid) {
                        deleteErrorMessage = exception.message
                            ?: "Não foi possível excluir a mensagem."
                    }
                }
            } catch (exception: Exception) {
                if (selectedFolder == folder && selectedMessage?.uid == message.uid) {
                    deleteErrorMessage = exception.message
                        ?: "Não foi possível excluir a mensagem."
                }
            } finally {
                isDeletingMessage = false
            }
        }
    }

    fun updateReadStates(keys: Set<Pair<MailFolder, Long>>) {
        if (keys.isEmpty()) return

        inbox = inbox?.let { currentInbox ->
            currentInbox.copy(
                messages = currentInbox.messages.map { listedMessage ->
                    if ((selectedFolder to listedMessage.uid) in keys) {
                        listedMessage.copy(isRead = true)
                    } else listedMessage
                }
            )
        }
        savedMessages = savedMessages?.map { favorite ->
            if ((favorite.sourceFolder to favorite.message.uid) in keys) {
                favorite.copy(message = favorite.message.copy(isRead = true))
            } else favorite
        }
        selectedMessage = selectedMessage?.let { openMessage ->
            if ((selectedFolder to openMessage.uid) in keys) openMessage.copy(isRead = true)
            else openMessage
        }
    }

    fun toggleMessageSelection(folder: MailFolder, uid: Long) {
        val key = folder to uid
        selectedMessageKeys = if (key in selectedMessageKeys) {
            selectedMessageKeys - key
        } else {
            selectedMessageKeys + key
        }
        bulkActionError = null
    }

    fun markOpenMessageRead(message: EmailMessage, folder: MailFolder) {
        if (message.isRead || isMarkingOpenMessageRead) return

        isMarkingOpenMessageRead = true
        markReadErrorMessage = null
        coroutineScope.launch {
            try {
                val result = mailService.markMessageRead(email, message.uid, folder)
                result.onSuccess {
                    updateReadStates(setOf(folder to message.uid))
                    unreadCountsRefreshKey++
                }
                result.onFailure { exception ->
                    markReadErrorMessage = exception.message
                        ?: "Não foi possível marcar a mensagem como lida."
                }
            } catch (exception: Exception) {
                markReadErrorMessage = exception.message
                    ?: "Não foi possível marcar a mensagem como lida."
            } finally {
                isMarkingOpenMessageRead = false
            }
        }
    }

    fun markSelectedMessagesRead(messages: List<Pair<EmailMessage, MailFolder>>) {
        if (messages.isEmpty() || isBulkActionLoading) return

        isBulkActionLoading = true
        bulkActionError = null
        coroutineScope.launch {
            val successfulKeys = messages
                .filter { it.first.isRead }
                .mapTo(mutableSetOf()) { (message, folder) -> folder to message.uid }
            val failedKeys = mutableSetOf<Pair<MailFolder, Long>>()
            var firstFailure: String? = null

            try {
                for ((message, folder) in messages) {
                    if (message.isRead) continue
                    val key = folder to message.uid
                    val result = mailService.markMessageRead(email, message.uid, folder)
                    result.onSuccess { successfulKeys += key }
                    result.onFailure { exception ->
                        failedKeys += key
                        if (firstFailure == null) {
                            firstFailure = exception.message
                                ?: "Não foi possível marcar algumas mensagens como lidas."
                        }
                    }
                }

                updateReadStates(successfulKeys)
                if (successfulKeys.isNotEmpty()) unreadCountsRefreshKey++
                selectedMessageKeys = failedKeys
                bulkActionError = firstFailure
            } catch (exception: Exception) {
                bulkActionError = exception.message
                    ?: "Não foi possível marcar as mensagens como lidas."
                selectedMessageKeys = failedKeys + messages
                    .filterNot { (message, folder) -> (folder to message.uid) in successfulKeys }
                    .map { (message, folder) -> folder to message.uid }
            } finally {
                isBulkActionLoading = false
            }
        }
    }

    fun deleteSelectedMessages(messages: List<Pair<EmailMessage, MailFolder>>) {
        if (messages.isEmpty() || isBulkActionLoading) return

        isBulkActionLoading = true
        bulkActionError = null
        showBulkDeleteConfirmation = false
        coroutineScope.launch {
            val successfulKeys = mutableSetOf<Pair<MailFolder, Long>>()
            val failedKeys = mutableSetOf<Pair<MailFolder, Long>>()
            var firstFailure: String? = null

            try {
                for ((folder, folderMessages) in messages.groupBy { it.second }) {
                    val uids = folderMessages.map { it.first.uid }.distinct()
                    val result = mailService.deleteMessages(email, uids, folder)
                    result.onSuccess {
                        successfulKeys += folderMessages.map { folder to it.first.uid }
                    }
                    result.onFailure { exception ->
                        failedKeys += folderMessages.map { folder to it.first.uid }
                        if (firstFailure == null) {
                            firstFailure = exception.message
                                ?: "Não foi possível excluir algumas mensagens."
                        }
                    }
                }

                if (successfulKeys.isNotEmpty()) {
                    savedMessages = savedMessages?.filterNot { favorite ->
                        (favorite.sourceFolder to favorite.message.uid) in successfulKeys
                    }
                    inbox = inbox?.copy(
                        messages = inbox?.messages.orEmpty().filterNot { message ->
                            (selectedFolder to message.uid) in successfulKeys
                        }
                    )
                    reloadKey++
                }
                selectedMessageKeys = failedKeys
                bulkActionError = firstFailure
            } catch (exception: Exception) {
                bulkActionError = exception.message
                    ?: "Não foi possível excluir as mensagens selecionadas."
                selectedMessageKeys = failedKeys + messages
                    .filterNot { (message, folder) -> (folder to message.uid) in successfulKeys }
                    .map { (message, folder) -> folder to message.uid }
            } finally {
                isBulkActionLoading = false
            }
        }
    }

    fun restoreSelectedMessagesToInbox(messages: List<Pair<EmailMessage, MailFolder>>) {
        if (messages.isEmpty() || isBulkActionLoading) return

        isBulkActionLoading = true
        bulkActionError = null
        coroutineScope.launch {
            try {
                val uids = messages.map { it.first.uid }.distinct()
                val result = mailService.moveMessagesToInbox(email, uids)
                result.onSuccess {
                    val uidSet = uids.toSet()
                    inbox = inbox?.copy(
                        messages = inbox?.messages.orEmpty().filterNot { it.uid in uidSet }
                    )
                    savedMessages = savedMessages?.filterNot { favorite ->
                        favorite.sourceFolder == MailFolder.Trash && favorite.message.uid in uidSet
                    }
                    selectedMessageKeys = emptySet()
                    bulkActionError = null
                    reloadKey++
                }
                result.onFailure { exception ->
                    bulkActionError = exception.message
                        ?: "Não foi possível recuperar as mensagens."
                }
            } catch (exception: Exception) {
                bulkActionError = exception.message
                    ?: "Não foi possível recuperar as mensagens."
            } finally {
                isBulkActionLoading = false
            }
        }
    }

    fun emptyTrash() {
        if (isBulkActionLoading) return

        isBulkActionLoading = true
        bulkActionError = null
        showEmptyTrashConfirmation = false
        coroutineScope.launch {
            try {
                val result = mailService.emptyTrash(email)
                result.onSuccess {
                    inbox = inbox?.copy(messages = emptyList())
                    savedMessages = savedMessages?.filterNot {
                        it.sourceFolder == MailFolder.Trash
                    }
                    selectedMessageKeys = emptySet()
                    bulkActionError = null
                    reloadKey++
                }
                result.onFailure { exception ->
                    bulkActionError = exception.message
                        ?: "Não foi possível esvaziar a Lixeira."
                }
            } catch (exception: Exception) {
                bulkActionError = exception.message
                    ?: "Não foi possível esvaziar a Lixeira."
            } finally {
                isBulkActionLoading = false
            }
        }
    }

    val folderLoadKey = if (showSaved) "saved" else selectedFolder.name
    LaunchedEffect(folderLoadKey, showUnreadOnly) {
        visibleMessageLimit = 30
        selectedMessageKeys = emptySet()
        bulkActionError = null
        inboxListState.scrollToItem(0)
    }

    LaunchedEffect(email, folderLoadKey, showSaved, reloadKey, manualRefreshRequestId) {
        val currentManualRefreshRequestId = manualRefreshRequestId
        val isManualRefresh = currentManualRefreshRequestId > handledManualRefreshRequestId &&
            manualRefreshFolder == selectedFolder && !showSaved
        if (currentManualRefreshRequestId > handledManualRefreshRequestId && !isManualRefresh) {
            handledManualRefreshRequestId = currentManualRefreshRequestId
        }
        offlineSyncJob?.cancelAndJoin()
        offlineSyncJob = null
        if (isManualRefresh) {
            handledManualRefreshRequestId = currentManualRefreshRequestId
            inboxListState.scrollToItem(0)
        }
        isLoading = true
        errorMessage = null
        isShowingOfflineData = false
        offlineSyncStatus = null
        inbox = null
        savedMessages = null

        if (showSaved) {
            val result = mailService.getFavorites(email)
            result.onSuccess { loadedMessages -> savedMessages = loadedMessages }
            result.onFailure { exception ->
                errorMessage = exception.mailLoadMessage("Não foi possível carregar as mensagens salvas.")
            }
        } else {
            val result = mailService.getFolder(email, selectedFolder)
            result.onSuccess { loadedInbox ->
                inbox = loadedInbox
                if (selectedFolder == MailFolder.Inbox) {
                    onInboxMessageUidsObserved(loadedInbox.messages.map { it.uid })
                }
                if (selectedFolder == MailFolder.Inbox) {
                    offlineMailCache?.let { cache ->
                        offlineSyncStatus = null
                        offlineSyncJob = coroutineScope.launch {
                            offlineSyncStatus = syncOfflineInbox(
                                email = email,
                                inbox = loadedInbox,
                                mailService = mailService,
                                cache = cache
                            ) { done, total ->
                                offlineSyncStatus = "Sincronizando mensagens offline: $done/$total"
                            }
                        }
                    }
                }
            }
            result.onFailure { exception ->
                offlineMailCache?.pruneExpired()
                val cached = offlineMailCache?.messages(email, selectedFolder).orEmpty()
                if (cached.isNotEmpty()) {
                    inbox = Inbox(
                        maxQuota = 0L,
                        usedSpace = 0L,
                        messages = cached,
                        threaded = false,
                        syncToken = "",
                        unseenCount = cached.count { !it.isRead },
                        uids = cached.map { it.uid }
                    )
                    isShowingOfflineData = true
                } else {
                    errorMessage = exception.mailLoadMessage("Não foi possível carregar esta pasta.")
                }
            }
        }

        isLoading = false
    }

    LaunchedEffect(email, reloadKey, unreadCountsRefreshKey) {
        mailService.getUnreadCounts(email).onSuccess { freshCounts ->
            unreadCounts = unreadCounts.orEmpty() + freshCounts
        }
    }

    LaunchedEffect(email, notificationMessageTarget?.uid, inbox) {
        val target = notificationMessageTarget ?: return@LaunchedEffect
        if (!target.accountEmail.equals(email, ignoreCase = true)) {
            onNotificationMessageHandled()
            return@LaunchedEffect
        }
        if (selectedFolder != MailFolder.Inbox || showSaved) {
            selectedFolder = MailFolder.Inbox
            showSaved = false
            selectedMessage = null
            inbox = null
            reloadKey++
            return@LaunchedEffect
        }

        val loadedInbox = inbox ?: return@LaunchedEffect
        val message = loadedInbox.messages.firstOrNull { it.uid == target.uid }
            ?: EmailMessage(
                uid = target.uid,
                recipients = emptyList(),
                hasAttachment = false,
                isFlagged = false,
                subject = target.subject,
                senders = listOfNotNull(
                    (target.senderName.ifBlank { target.senderEmail })
                        .takeIf(String::isNotBlank)
                        ?.let { nameOrEmail ->
                            com.uerjmail.domain.model.EmailAddress(
                                name = target.senderName.takeIf(String::isNotBlank),
                                email = target.senderEmail.ifBlank { nameOrEmail }
                            )
                        }
                ),
                isRead = false,
                priority = null,
                relativeDate = "",
                size = "",
                flags = emptyList(),
                isAnswered = false,
                isForwarded = false
            )
        selectedMessage = message
        onNotificationMessageHandled()
    }

    if (isCreatingComposeDraft) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    composeDraft?.let { draft ->
        ComposeEmailScreen(
            fromAddress = draft.from.ifBlank { email },
            to = composeTo,
            cc = composeCc,
            bcc = composeBcc,
            subject = composeSubject,
            body = composeBody,
            isSending = isComposeActionLoading || isUploadingComposeAttachments,
            errorMessage = composeErrorMessage,
            isEditingDraft = isEditingExistingDraft,
            hasUnsavedChanges = if (isEditingExistingDraft || composeIsReplyDraft) {
                hasUnsavedComposeChanges(draft)
            } else hasNewComposeContent(),
            attachments = composeAttachments.map { attachment ->
                ComposeAttachmentItem(
                    id = attachment.filename,
                    fileName = attachment.filename,
                    sizeBytes = attachment.sizeBytes,
                    mimeType = attachment.mimeType,
                    canOpen = !attachment.downloadUrl.isNullOrBlank() ||
                        !composeLocalAttachmentUris[attachment.filename].isNullOrBlank(),
                    isOpening = openingComposeAttachment == attachment.filename
                )
            },
            onAddAttachment = launchComposeAttachmentPicker,
            onRemoveAttachment = ::removeComposeAttachment,
            onOpenAttachment = ::openComposeAttachment,
            onToChange = { composeTo = it; composeErrorMessage = null },
            onCcChange = { composeCc = it; composeErrorMessage = null },
            onBccChange = { composeBcc = it; composeErrorMessage = null },
            onSubjectChange = { composeSubject = it },
            onBodyChange = { composeBody = it },
            onBack = { closeComposer(saveDraft = true) },
            onCancel = { closeComposer(saveDraft = false) },
            onSend = { sendComposedMessage() },
            quotedHtml = composeQuotedHtml,
            darkTheme = darkTheme
        )
        return
    }

    if (selectedMessage != null) {
        val openMessage = selectedMessage!!
        val favoriteKey = Triple(email, selectedFolder, openMessage.uid)
        EmailDetailsScreen(
            email = email,
            message = openMessage,
            folder = selectedFolder,
            mailService = mailService,
            offlineMailCache = offlineMailCache,
            darkTheme = darkTheme,
            isFavoriteLoading = favoriteRequests[favoriteKey] == true,
            favoriteErrorMessage = favoriteErrors[favoriteKey],
            onToggleFavorite = {
                toggleMessageFavorite(openMessage, selectedFolder)
            },
            isDeleteLoading = isDeletingMessage,
            deleteErrorMessage = deleteErrorMessage,
            onDeleteMessage = {
                deleteOpenMessage(openMessage, selectedFolder)
            },
            isMarkingRead = isMarkingOpenMessageRead,
            markReadErrorMessage = markReadErrorMessage,
            onMarkRead = {
                markOpenMessageRead(openMessage, selectedFolder)
            },
            isDraft = selectedFolder == MailFolder.Drafts,
            draftEditErrorMessage = composeErrorMessage,
            onEditDraft = {
                editExistingDraft(selectedFolder, openMessage.uid)
            },
            onReply = {
                startReplying(selectedFolder, openMessage.uid)
            },
            onBack = {
                selectedMessage = null
            }
        )
        return
    }

    val currentInbox = inbox
    val displayedMessages = if (showSaved) {
        savedMessages.orEmpty().map { it.message to it.sourceFolder }
    } else {
        currentInbox?.messages.orEmpty().map { it to selectedFolder }
    }
    val displayedUnreadCount = displayedMessages.count { !it.first.isRead }
    val isTrashFolder = !showSaved && selectedFolder == MailFolder.Trash
    val unreadMessages = displayedMessages.filter { !it.first.isRead }
    val filteredMessages = if (showUnreadOnly) unreadMessages else displayedMessages
    val visibleMessages = filteredMessages.take(visibleMessageLimit)
    val visibleMessageKeys = visibleMessages.map { (message, folder) ->
        folder to message.uid
    }.toSet()
    val allVisibleMessagesSelected = visibleMessageKeys.isNotEmpty() &&
        visibleMessageKeys.all { it in selectedMessageKeys }
    val selectedMessages = filteredMessages.filter { (message, folder) ->
        (folder to message.uid) in selectedMessageKeys
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 24.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                androidx.compose.foundation.Image(
                                    painter = org.jetbrains.compose.resources.painterResource(Res.drawable.uerj_logo),
                                    contentDescription = "Marca oficial da UERJ",
                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                    modifier = Modifier
                                        .width(58.dp)
                                        .height(64.dp)
                                        .padding(bottom = 10.dp)
                                )
                                androidx.compose.foundation.layout.Box {
                                    androidx.compose.material3.IconButton(
                                        onClick = { appearanceMenuExpanded = true }
                                    ) {
                                        androidx.compose.material3.Icon(
                                            imageVector = appearanceIcons.getValue(
                                                if (themeIsSystem) "system" else if (darkTheme) "dark" else "light"
                                            ),
                                            contentDescription = when {
                                                themeIsSystem -> "Aparência: tema do dispositivo"
                                                darkTheme -> "Aparência: tema escuro"
                                                else -> "Aparência: tema claro"
                                            }
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = appearanceMenuExpanded,
                                        onDismissRequest = { appearanceMenuExpanded = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Tema do dispositivo") },
                                            leadingIcon = {
                                                androidx.compose.material3.Icon(
                                                    appearanceIcons.getValue("system"),
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                onSetDarkTheme(null)
                                                appearanceMenuExpanded = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Modo claro") },
                                            leadingIcon = {
                                                androidx.compose.material3.Icon(
                                                    appearanceIcons.getValue("light"),
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                onSetDarkTheme(false)
                                                appearanceMenuExpanded = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Modo escuro") },
                                            leadingIcon = {
                                                androidx.compose.material3.Icon(
                                                    appearanceIcons.getValue("dark"),
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                onSetDarkTheme(true)
                                                appearanceMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "UERJ Mail",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Olá, $displayName", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        Spacer(modifier = Modifier.height(10.dp))

                        MailFolder.entries.forEach { folder ->
                            NavigationDrawerItem(
                                icon = {
                                    androidx.compose.material3.Icon(
                                        imageVector = folderIcons.getValue(folder),
                                        contentDescription = null
                                    )
                                },
                                label = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = folder.title,
                                            modifier = Modifier.weight(1f)
                                        )
                                        unreadCounts?.get(folder)
                                            ?.takeIf { it > 0 }
                                            ?.let { count ->
                                                Badge {
                                                    Text(if (count > 99) "99+" else count.toString())
                                                }
                                            }
                                    }
                                },
                                selected = !showSaved && selectedFolder == folder,
                                onClick = {
                                    showSaved = false
                                    selectedFolder = folder
                                    selectedMessage = null
                                    reloadKey++
                                    coroutineScope.launch { drawerState.close() }
                                },
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                            if (folder == MailFolder.Inbox) {
                                NavigationDrawerItem(
                                    icon = {
                                        androidx.compose.material3.Icon(
                                            imageVector = savedStarCheckIcon(),
                                            contentDescription = null
                                        )
                                    },
                                    label = { Text("Salvos") },
                                    selected = showSaved,
                                    onClick = {
                                        showSaved = true
                                        selectedMessage = null
                                        reloadKey++
                                        coroutineScope.launch { drawerState.close() }
                                    },
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = { showSignOutConfirmation = true },
                        modifier = Modifier
                            .align(Alignment.Start)
                            .padding(horizontal = 12.dp)
                    ) {
                        Text("Sair da conta")
                    }
                    DeveloperSignature(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 24.dp)
                    )
                }
            }
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.material3.IconButton(
                    onClick = { coroutineScope.launch { drawerState.open() } }
                ) {
                    BadgedBox(
                        badge = { if (totalUnreadCount > 0) Badge() }
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = menuIcon,
                            modifier = Modifier.size(24.dp),
                            contentDescription = if (totalUnreadCount > 0) {
                                "Abrir menu de pastas, $totalUnreadCount mensagens não lidas"
                            } else "Abrir menu de pastas"
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (showSaved) "Salvos" else selectedFolder.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "UERJ Mail",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                androidx.compose.material3.IconButton(
                    onClick = {
                        manualRefreshFolder = selectedFolder
                        manualRefreshRequestId++
                        reloadKey++
                    },
                    enabled = !isLoading
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(4.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        androidx.compose.material3.Icon(
                            imageVector = refreshIcon,
                            contentDescription = "Atualizar caixa"
                        )
                    }
                }
            }
            HorizontalDivider()

            if (currentInbox != null || savedMessages != null) {
                if (isShowingOfflineData) {
                    Text(
                        text = "Sem conexão. Exibindo mensagens salvas neste dispositivo.",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                offlineSyncStatus?.let { status ->
                    Text(
                        text = status,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = !showUnreadOnly,
                        onClick = { showUnreadOnly = false },
                        label = { Text("Todas (${displayedMessages.size})") }
                    )
                    FilterChip(
                        selected = showUnreadOnly,
                        onClick = { showUnreadOnly = true },
                        label = { Text("Não lidas ($displayedUnreadCount)") }
                    )
                }

                if (isTrashFolder && selectedMessageKeys.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { showEmptyTrashConfirmation = true },
                            enabled = !isBulkActionLoading
                        ) {
                            Text("Esvaziar Lixeira")
                        }
                    }
                    if (selectedMessages.isEmpty()) {
                        bulkActionError?.let { message ->
                            Text(
                                text = message,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                if (selectedMessageKeys.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 16.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = allVisibleMessagesSelected,
                            onCheckedChange = { checked ->
                                selectedMessageKeys = if (checked) {
                                    selectedMessageKeys + visibleMessageKeys
                                } else {
                                    selectedMessageKeys - visibleMessageKeys
                                }
                                bulkActionError = null
                            },
                            enabled = !isBulkActionLoading,
                            modifier = Modifier.semantics {
                                contentDescription = "Selecionar todas as mensagens exibidas"
                            }
                        )
                        Text(
                            text = "Selecionar todas (${visibleMessages.size})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (selectedMessageKeys.isNotEmpty() && selectedMessages.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        if (isTrashFolder) {
                            Text(
                                text = "${selectedMessages.size} selecionadas",
                                modifier = Modifier.padding(vertical = 4.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { restoreSelectedMessagesToInbox(selectedMessages) },
                                    enabled = !isBulkActionLoading
                                ) {
                                    Text("Recuperar")
                                }
                                TextButton(
                                    onClick = {
                                        bulkActionError = null
                                        showBulkDeleteConfirmation = true
                                    },
                                    enabled = !isBulkActionLoading
                                ) {
                                    Text("Excluir permanentemente")
                                }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${selectedMessages.size} selecionadas",
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(
                                    onClick = { markSelectedMessagesRead(selectedMessages) },
                                    enabled = !isBulkActionLoading && selectedMessages.any { !it.first.isRead }
                                ) {
                                    Text("Marcar como lidas")
                                }
                                TextButton(
                                    onClick = {
                                        bulkActionError = null
                                        showBulkDeleteConfirmation = true
                                    },
                                    enabled = !isBulkActionLoading
                                ) {
                                    Text("Excluir")
                                }
                            }
                        }
                    }
                    bulkActionError?.let { message ->
                        if (selectedMessages.isNotEmpty()) {
                            Text(
                                text = message,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                if (filteredMessages.isEmpty()) {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            androidx.compose.material3.Icon(
                                imageVector = if (showSaved) {
                                    savedStarCheckIcon()
                                } else folderIcons.getValue(selectedFolder),
                                contentDescription = null,
                                modifier = Modifier.padding(bottom = 16.dp),
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                            )
                            Text(
                                text = "Tudo tranquilo por aqui",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = when {
                                    showUnreadOnly -> "Nenhuma mensagem não lida."
                                    showSaved -> "Nenhuma mensagem salva."
                                    else -> "Nenhuma mensagem nesta caixa."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = inboxListState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        items(
                            items = visibleMessages,
                            key = { (message, messageFolder) ->
                                "${messageFolder.routeName}:${message.uid}"
                            }
                        ) { (message, messageFolder) ->
                            val selectionKey = messageFolder to message.uid
                            val isSelected = selectionKey in selectedMessageKeys
                            androidx.compose.material3.Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .semantics {
                                        stateDescription = if (message.isRead) "Lida" else "Não lida"
                                    }
                                    .combinedClickable(
                                        enabled = !isBulkActionLoading,
                                        onClick = {
                                            if (selectedMessageKeys.isNotEmpty()) {
                                                toggleMessageSelection(messageFolder, message.uid)
                                            } else {
                                                selectedFolder = messageFolder
                                                selectedMessage = message
                                                deleteErrorMessage = null
                                                markReadErrorMessage = null
                                            }
                                        },
                                        onLongClick = {
                                            toggleMessageSelection(messageFolder, message.uid)
                                        }
                                    ),
                                shape = MaterialTheme.shapes.large,
                                border = androidx.compose.foundation.BorderStroke(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(
                                        alpha = if (message.isRead) 0.78f else 0.62f
                                    )
                                ),
                                color = if (message.isRead) {
                                    MaterialTheme.colorScheme.surface
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    if (isSelected) {
                                        Checkbox(
                                            checked = true,
                                            onCheckedChange = { checked ->
                                                if (!checked) {
                                                    toggleMessageSelection(messageFolder, message.uid)
                                                }
                                            },
                                            enabled = !isBulkActionLoading,
                                            modifier = Modifier
                                                .padding(end = 4.dp)
                                                .semantics {
                                                    contentDescription = "Desmarcar mensagem: " +
                                                        message.subject.ifBlank { "Sem assunto" }
                                                }
                                        )
                                    }
                                    SenderAvatar(
                                        name = message.senders.firstOrNull()?.name,
                                        email = message.senders.firstOrNull()?.email,
                                        size = 42.dp,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    androidx.compose.foundation.layout.Box(
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Text(
                                                text = message.senders.firstOrNull()?.name
                                                    ?: message.senders.firstOrNull()?.email
                                                    ?: "Remetente desconhecido",
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(end = 48.dp),
                                                style = if (message.isRead) MaterialTheme.typography.bodyMedium
                                                    else MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(5.dp))
                                            Text(
                                                text = message.subject.ifBlank { "(Sem assunto)" },
                                                style = if (message.isRead) MaterialTheme.typography.bodyMedium
                                                    else MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (message.hasAttachment) {
                                                    androidx.compose.material3.Icon(
                                                        imageVector = attachmentIcon,
                                                        contentDescription = null,
                                                        modifier = Modifier.padding(end = 4.dp),
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Text(
                                                    text = if (message.hasAttachment) "Anexo" else "Toque para abrir mensagem",
                                                    modifier = Modifier.weight(1f),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (!message.isRead) {
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    androidx.compose.foundation.layout.Box(
                                                        modifier = Modifier
                                                            .padding(start = 2.dp)
                                                            .width(7.dp)
                                                            .height(7.dp)
                                                            .background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.CircleShape)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = message.relativeDate,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            favoriteErrors[
                                                Triple(email, messageFolder, message.uid)
                                            ]?.let { favoriteError ->
                                                Text(
                                                    text = favoriteError,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                        FavoriteButton(
                                            isFavorite = message.isFlagged,
                                            isLoading = favoriteRequests[
                                                Triple(email, messageFolder, message.uid)
                                            ] == true,
                                            onClick = {
                                                toggleMessageFavorite(message, messageFolder)
                                            },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .offset(y = (-14).dp)
                                        )
                                    }
                                }
                            }
                        }
                        if (visibleMessages.size < filteredMessages.size) {
                            item(key = "load_more_messages") {
                                Button(
                                    onClick = { visibleMessageLimit += 30 },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp)
                                ) {
                                    Text("Carregar mais")
                                }
                            }
                        }
                    }
                }
            } else if (isLoading) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(14.dp))
                        Text("Buscando mensagens…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (errorMessage != null) {
                androidx.compose.material3.Surface(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(
                        text = errorMessage!!,
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        if (selectedMessageKeys.isEmpty()) {
            FloatingActionButton(
                onClick = { startComposing() },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 20.dp),
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                androidx.compose.material3.Icon(
                    imageVector = mailboxActionIcon("compose"),
                    contentDescription = "Escrever e-mail"
                )
            }
        }

        }

        if (
            composeErrorMessage != null &&
            composeDraft == null &&
            selectedMessage == null &&
            !isCreatingComposeDraft
        ) {
            AlertDialog(
                onDismissRequest = { composeErrorMessage = null },
                title = { Text("Nova mensagem") },
                text = { Text(composeErrorMessage.orEmpty()) },
                confirmButton = {
                    TextButton(onClick = { composeErrorMessage = null }) {
                        Text("OK")
                    }
                }
            )
        }

        if (showBulkDeleteConfirmation) {
            val includesTrash = selectedMessages.any { (_, folder) -> folder == MailFolder.Trash }
            AlertDialog(
                onDismissRequest = { showBulkDeleteConfirmation = false },
                title = {
                    Text(
                        if (isTrashFolder) "Excluir permanentemente?"
                        else "Excluir mensagens selecionadas?"
                    )
                },
                text = {
                    Text(
                        when {
                            isTrashFolder -> "As mensagens selecionadas serão excluídas permanentemente."
                            includesTrash -> {
                            "As mensagens da Lixeira serão excluídas permanentemente. " +
                                "As demais serão movidas para a Lixeira."
                            }
                            else -> "As mensagens selecionadas serão movidas para a Lixeira."
                        }
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = { deleteSelectedMessages(selectedMessages) },
                        enabled = !isBulkActionLoading
                    ) {
                        Text(if (isTrashFolder) "Excluir permanentemente" else "Excluir")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBulkDeleteConfirmation = false }) {
                        Text("Cancelar")
                    }
                }
            )
        }

        if (showEmptyTrashConfirmation) {
            AlertDialog(
                onDismissRequest = { showEmptyTrashConfirmation = false },
                title = { Text("Esvaziar Lixeira?") },
                text = {
                    Text("Todas as mensagens da Lixeira serão excluídas permanentemente. Esta ação não pode ser desfeita.")
                },
                confirmButton = {
                    TextButton(
                        onClick = { emptyTrash() },
                        enabled = !isBulkActionLoading
                    ) {
                        Text("Esvaziar Lixeira")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showEmptyTrashConfirmation = false }) {
                        Text("Cancelar")
                    }
                }
            )
        }

        if (showSignOutConfirmation) {
            AlertDialog(
                onDismissRequest = { showSignOutConfirmation = false },
                title = { Text("Sair da conta?") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showSignOutConfirmation = false
                            coroutineScope.launch {
                                offlineSyncJob?.cancelAndJoin()
                                onSignOut()
                            }
                        }
                    ) { Text("Sair") }
                },
                dismissButton = {
                    TextButton(onClick = { showSignOutConfirmation = false }) {
                        Text("Cancelar")
                    }
                }
            )
        }
    }
}

private fun mailFolderIcon(folder: MailFolder): androidx.compose.ui.graphics.vector.ImageVector =
    mailboxIcon("MailFolder_${folder.name}")

private fun mailboxActionIcon(action: String): androidx.compose.ui.graphics.vector.ImageVector =
    mailboxIcon("Mailbox_$action")

private fun mailboxIcon(name: String): androidx.compose.ui.graphics.vector.ImageVector {
    return androidx.compose.ui.graphics.vector.ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        this.path(
            stroke = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
        ) {
            when (name) {
                "MailFolder_Inbox" -> {
                    moveTo(3f, 5f); lineTo(21f, 5f); lineTo(21f, 19f); lineTo(3f, 19f); close()
                    moveTo(3f, 12f); lineTo(8f, 12f); lineTo(10f, 15f); lineTo(14f, 15f); lineTo(16f, 12f); lineTo(21f, 12f)
                }
                "MailFolder_Drafts" -> {
                    moveTo(14f, 2f); lineTo(6f, 2f); curveTo(4.9f, 2f, 4f, 2.9f, 4f, 4f)
                    lineTo(4f, 20f); curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f); lineTo(18f, 22f)
                    curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f); lineTo(20f, 8f); close()
                    moveTo(14f, 2f); lineTo(14f, 8f); lineTo(20f, 8f)
                    moveTo(8f, 13f); lineTo(16f, 13f); moveTo(8f, 17f); lineTo(14f, 17f)
                }
                "MailFolder_Sent" -> {
                    moveTo(22f, 2f); lineTo(11f, 13f); moveTo(22f, 2f); lineTo(15f, 22f)
                    lineTo(11f, 13f); lineTo(2f, 9f); close()
                }
                "MailFolder_Trash" -> {
                    moveTo(3f, 6f); lineTo(21f, 6f); moveTo(8f, 6f); lineTo(8f, 4f); lineTo(16f, 4f); lineTo(16f, 6f)
                    moveTo(19f, 6f); lineTo(18f, 20f); lineTo(6f, 20f); lineTo(5f, 6f)
                    moveTo(10f, 11f); lineTo(10f, 16f); moveTo(14f, 11f); lineTo(14f, 16f)
                }
                "MailFolder_Junk" -> {
                    moveTo(12f, 22f); curveTo(12f, 22f, 20f, 18f, 20f, 11f); lineTo(20f, 5f); lineTo(12f, 2f)
                    lineTo(4f, 5f); lineTo(4f, 11f); curveTo(4f, 18f, 12f, 22f, 12f, 22f); close()
                    moveTo(12f, 8f); lineTo(12f, 12f); moveTo(12f, 16f); lineTo(12.01f, 16f)
                }
                "Mailbox_menu" -> {
                    moveTo(3f, 6f); lineTo(21f, 6f); moveTo(3f, 12f); lineTo(21f, 12f); moveTo(3f, 18f); lineTo(21f, 18f)
                }
                "Mailbox_refresh" -> {
                    moveTo(20f, 11f); curveTo(19.5f, 6.5f, 14.8f, 3f, 10.2f, 4.2f); curveTo(7.8f, 4.8f, 6f, 6.2f, 5f, 8f)
                    moveTo(4f, 4f); lineTo(4f, 8f); lineTo(8f, 8f)
                    moveTo(4f, 13f); curveTo(4.5f, 17.5f, 9.2f, 21f, 13.8f, 19.8f); curveTo(16.2f, 19.2f, 18f, 17.8f, 19f, 16f)
                    moveTo(20f, 20f); lineTo(20f, 16f); lineTo(16f, 16f)
                }
                "Mailbox_back" -> {
                    moveTo(15f, 18f); lineTo(9f, 12f); lineTo(15f, 6f)
                }
                "Mailbox_compose" -> {
                    moveTo(12f, 20f); lineTo(5f, 20f); curveTo(3.9f, 20f, 3f, 19.1f, 3f, 18f)
                    lineTo(3f, 6f); curveTo(3f, 4.9f, 3.9f, 4f, 5f, 4f); lineTo(15f, 4f)
                    moveTo(14f, 18f); lineTo(20.5f, 11.5f); curveTo(21.3f, 10.7f, 21.3f, 9.4f, 20.5f, 8.6f)
                    curveTo(19.7f, 7.8f, 18.4f, 7.8f, 17.6f, 8.6f); lineTo(11f, 15f); lineTo(10f, 19f); close()
                }
                "Mailbox_theme_system" -> {
                    moveTo(12f, 3f); lineTo(12f, 5f); moveTo(12f, 19f); lineTo(12f, 21f)
                    moveTo(3f, 12f); lineTo(5f, 12f); moveTo(19f, 12f); lineTo(21f, 12f)
                    moveTo(5.6f, 5.6f); lineTo(7f, 7f); moveTo(17f, 17f); lineTo(18.4f, 18.4f)
                    moveTo(18.4f, 5.6f); lineTo(17f, 7f); moveTo(7f, 17f); lineTo(5.6f, 18.4f)
                    moveTo(16f, 12f); curveTo(16f, 14.2f, 14.2f, 16f, 12f, 16f)
                    curveTo(9.8f, 16f, 8f, 14.2f, 8f, 12f); curveTo(8f, 9.8f, 9.8f, 8f, 12f, 8f)
                    curveTo(14.2f, 8f, 16f, 9.8f, 16f, 12f)
                }
                "Mailbox_theme_light" -> {
                    moveTo(16f, 12f); curveTo(16f, 14.2f, 14.2f, 16f, 12f, 16f)
                    curveTo(9.8f, 16f, 8f, 14.2f, 8f, 12f); curveTo(8f, 9.8f, 9.8f, 8f, 12f, 8f)
                    curveTo(14.2f, 8f, 16f, 9.8f, 16f, 12f)
                    moveTo(12f, 2f); lineTo(12f, 5f); moveTo(12f, 19f); lineTo(12f, 22f)
                    moveTo(2f, 12f); lineTo(5f, 12f); moveTo(19f, 12f); lineTo(22f, 12f)
                    moveTo(4.9f, 4.9f); lineTo(7f, 7f); moveTo(17f, 17f); lineTo(19.1f, 19.1f)
                    moveTo(19.1f, 4.9f); lineTo(17f, 7f); moveTo(7f, 17f); lineTo(4.9f, 19.1f)
                }
                "Mailbox_theme_dark" -> {
                    moveTo(20f, 15.2f); curveTo(18.4f, 16.3f, 16.5f, 17f, 14.4f, 17f)
                    curveTo(9.2f, 17f, 5f, 12.8f, 5f, 7.6f); curveTo(5f, 5.5f, 5.7f, 3.6f, 6.8f, 2f)
                    curveTo(2.8f, 4f, 1f, 8.3f, 2.2f, 12.5f); curveTo(3.6f, 17.6f, 8.9f, 20.8f, 14f, 19.4f)
                    curveTo(16.7f, 18.7f, 18.8f, 17.1f, 20f, 15.2f)
                }
                else -> {
                    moveTo(21f, 8f); lineTo(21f, 21f); lineTo(3f, 21f); lineTo(3f, 3f); lineTo(15f, 3f); close()
                    moveTo(13f, 3f); lineTo(13f, 9f); lineTo(21f, 9f)
                    moveTo(8f, 13f); lineTo(16f, 13f); moveTo(8f, 17f); lineTo(14f, 17f)
                }
            }
        }
    }.build()
}

private val sogoPlainContentWrapperPattern = Regex(
    "(?is)^\\s*<div\\b[^>]*\\bclass\\s*=\\s*['\"][^'\"]*\\bmailer_plaincontent\\b[^'\"]*['\"][^>]*>.*</div\\s*>\\s*$"
)

private fun composerBodyAsPlainText(body: String, isHtml: Boolean = false): String {
    if (!isHtml && !sogoPlainContentWrapperPattern.containsMatchIn(body)) return body

    val withoutTags = body
        .replace(Regex("(?is)<(script|style)\\b[^>]*>.*?</\\1\\s*>"), "")
        .replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("(?i)<li\\b[^>]*>"), "- ")
        .replace(Regex("(?i)</(div|p|li|tr|h[1-6])\\s*>"), "\n")
        .replace(Regex("<[^>]*>"), "")

    val entityPattern = Regex("&(#x[0-9a-f]+|#[0-9]+|amp|lt|gt|quot|apos|nbsp);", RegexOption.IGNORE_CASE)
    return entityPattern.replace(withoutTags) { match ->
        val entity = match.groupValues[1]
        when (entity.lowercase()) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            "nbsp" -> " "
            else -> decodeNumericHtmlEntity(entity) ?: match.value
        }
    }
        .replace("\r\n", "\n")
        .replace(Regex("[\\t ]+\n"), "\n")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
}

private data class ComposerReplyContent(
    val editableText: String,
    val quotedHtml: String?
)

private fun splitReplyContent(body: String, isHtml: Boolean): ComposerReplyContent {
    if (body.isBlank()) return ComposerReplyContent("", null)

    if (isHtml) {
        findQuotedHtmlElement(body)?.let { range ->
            val quoteStart = includeReplyHeaderBefore(body, range)
            val quote = body.substring(quoteStart, range.last + 1)
            val editable = composerBodyAsPlainText(
                body.removeRange(quoteStart, range.last + 1),
                isHtml = true
            )
            return ComposerReplyContent(editable, quote)
        }
    }

    val plainBody = composerBodyAsPlainText(body, isHtml)
    val headerStart = replyHeaderLineRegex.find(plainBody)?.range?.first
    val quoteStart = headerStart
        ?: Regex("(?m)^>[ \\t]?.*$").find(plainBody)?.range?.first
        ?: return ComposerReplyContent(plainBody, null)

    val editable = plainBody.substring(0, quoteStart).trimEnd()
    val quotedText = plainBody.substring(quoteStart).trim()
    if (quotedText.isBlank()) return ComposerReplyContent(plainBody, null)
    val quotedHtml = "<blockquote type=\"cite\">${plainTextAsHtml(quotedText)}</blockquote>"
    return ComposerReplyContent(editable, quotedHtml)
}

private fun includeReplyHeaderBefore(html: String, quoteRange: IntRange): Int {
    if (quoteRange.first <= 0) return quoteRange.first
    val prefix = html.substring(0, quoteRange.first)
    val prefixWithoutTrailingBreaks = prefix.replace(
        Regex("(?is)(?:\\s*<br\\b[^>]*>\\s*)+$"),
        ""
    )
    val trailingBlock = Regex("(?is)<(div|p|span)\\b[^>]*>.*?</\\1\\s*>\\s*$")
        .find(prefixWithoutTrailingBreaks)
    if (trailingBlock != null) {
        val headerText = composerBodyAsPlainText(trailingBlock.value, isHtml = true).trim()
        if (isReplyHeaderLine(headerText)) return trailingBlock.range.first
    }

    val plainPrefix = composerBodyAsPlainText(prefixWithoutTrailingBreaks, isHtml = true)
    val headerMatch = replyHeaderLineRegex.findAll(plainPrefix).lastOrNull()
        ?: return quoteRange.first
    if (plainPrefix.substring(headerMatch.range.last + 1).isNotBlank()) return quoteRange.first

    val lastBreak = Regex("(?is)<br\\b[^>]*>").findAll(prefixWithoutTrailingBreaks).lastOrNull()
    val rawStartAfterBreak = lastBreak?.range?.last?.plus(1) ?: 0
    val rawLineStart = maxOf(rawStartAfterBreak, prefixWithoutTrailingBreaks.lastIndexOf('\n') + 1)
    val rawHeaderCandidate = prefixWithoutTrailingBreaks.substring(rawLineStart)
    val rawHeaderText = composerBodyAsPlainText(rawHeaderCandidate, isHtml = true).trim()
    return if (isReplyHeaderLine(rawHeaderText)) rawLineStart else quoteRange.first
}

private val replyHeaderLineRegex = Regex(
    "(?im)^(?:.{1,400}\\b(?:wrote|escreveu):|[- ]{5,}Mensagem original[- ]{5,})[ \\t]*$"
)

private fun isReplyHeaderLine(text: String): Boolean =
    replyHeaderLineRegex.matches(text.trim())

private fun findQuotedHtmlElement(html: String): IntRange? {
    val openingTag = Regex("(?is)<(blockquote|div)\\b([^>]*)>")
    val quoteCandidates = mutableListOf<Pair<Int, IntRange>>()
    for (opening in openingTag.findAll(html)) {
        val tagName = opening.groupValues[1].lowercase()
        val attributes = opening.groupValues[2]
        val wrapperClass = htmlClassTokens(attributes).any { token ->
            token in setOf("gmail_quote", "yahoo_quoted", "protonmail_quote")
        }
        val citeBlockquote = tagName == "blockquote" && Regex(
            "(?i)\\btype\\s*=\\s*(?:\"cite\"|'cite'|cite(?:\\s|$))"
        ).containsMatchIn(attributes)
        val priority = when {
            wrapperClass -> 0
            citeBlockquote -> 1
            else -> continue
        }

        val tagPattern = Regex("(?is)</?$tagName\\b[^>]*>")
        var depth = 0
        for (tag in tagPattern.findAll(html, opening.range.first)) {
            val closing = tag.value.startsWith("</")
            val selfClosing = tag.value.endsWith("/>")
            if (closing) depth-- else if (!selfClosing) depth++
            if (depth == 0) {
                quoteCandidates += priority to (opening.range.first..tag.range.last)
                break
            }
        }
    }
    return quoteCandidates.minWithOrNull(
        compareBy<Pair<Int, IntRange>> { it.first }.thenBy { it.second.first }
    )?.second
}

private fun htmlClassTokens(attributes: String): List<String> {
    val classValue = Regex("(?is)\\bclass\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))")
        .find(attributes)
        ?.groupValues
        ?.drop(1)
        ?.firstOrNull(String::isNotBlank)
        .orEmpty()
    return classValue.split(Regex("\\s+")).filter(String::isNotBlank)
}

private fun plainTextAsHtml(text: String): String = text
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")
    .replace("'", "&#39;")
    .replace("\r\n", "\n")
    .replace("\r", "\n")
    .replace("\n", "<br>")

private fun decodeNumericHtmlEntity(entity: String): String? {
    val codePoint = (if (entity.startsWith("#x", ignoreCase = true)) {
        entity.drop(2).toIntOrNull(16)
    } else if (entity.startsWith('#')) {
        entity.drop(1).toIntOrNull()
    } else {
        null
    }) ?: return null

    if (codePoint !in 0..0x10FFFF || codePoint in 0xD800..0xDFFF) return null
    if (codePoint <= 0xFFFF) return codePoint.toChar().toString()

    val adjusted = codePoint - 0x10000
    return buildString {
        append((0xD800 + (adjusted shr 10)).toChar())
        append((0xDC00 + (adjusted and 0x3FF)).toChar())
    }
}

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
