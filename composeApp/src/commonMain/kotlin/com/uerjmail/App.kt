
package com.uerjmail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uerjmail.data.parser.EmailBodySelector
import com.uerjmail.data.remote.HttpClientFactory
import com.uerjmail.data.remote.SOGoAuthService
import com.uerjmail.data.remote.SOGoMailService
import com.uerjmail.domain.model.EmailMessage
import com.uerjmail.domain.model.Inbox
import com.uerjmail.domain.model.MailFolder
import com.uerjmail.ui.EmailAttachments
import com.uerjmail.ui.ExternalImageLoader
import com.uerjmail.ui.HtmlEmailViewer
import kotlinx.coroutines.launch

@Composable
fun App() {
    MaterialTheme {
        val httpClient = remember {
            HttpClientFactory.create()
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

        DisposableEffect(httpClient) {
            onDispose {
                httpClient.close()
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize()
        ) {
            if (authenticatedEmail == null) {
                LoginScreen(
                    authService = authService,
                    onLoginSuccess = { email, name ->
                        authenticatedEmail = email
                        displayName = name
                    }
                )
            } else {
                InboxScreen(
                    email = authenticatedEmail!!,
                    displayName = displayName,
                    mailService = mailService
                )
            }
        }
    }
}

@Composable
fun LoginScreen(
    authService: SOGoAuthService,
    onLoginSuccess: (String, String) -> Unit
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val coroutineScope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "UERJ Mail",
            fontSize = 32.sp,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text("Seu e-mail institucional, em um só lugar.")

        Spacer(modifier = Modifier.height(40.dp))

        OutlinedTextField(
            value = email,
            onValueChange = {
                email = it
                errorMessage = null
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("E-mail institucional") },
            placeholder = { Text("seuemail@graduacao.uerj.br") },
            singleLine = true,
            enabled = !isLoading,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email
            )
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = password,
            onValueChange = {
                password = it
                errorMessage = null
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Senha") },
            singleLine = true,
            enabled = !isLoading,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password
            )
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                coroutineScope.launch {
                    isLoading = true
                    errorMessage = null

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
            modifier = Modifier.fillMaxWidth(),
            enabled = email.isNotBlank() &&
                    password.isNotBlank() &&
                    !isLoading
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.height(20.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Text("Entrar")
            }
        }

        if (errorMessage != null) {
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = errorMessage!!,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
fun InboxScreen(
    email: String,
    displayName: String,
    mailService: SOGoMailService
) {
    var inbox by remember {
        mutableStateOf<Inbox?>(null)
    }

    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }

    var isLoading by remember {
        mutableStateOf(false)
    }

    var reloadKey by remember {
        mutableIntStateOf(0)
    }

    var selectedMessage by remember {
        mutableStateOf<EmailMessage?>(null)
    }

    var selectedFolder by remember {
        mutableStateOf(MailFolder.Inbox)
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(email, selectedFolder, reloadKey) {
        isLoading = true
        errorMessage = null
        inbox = null

        val result = mailService.getFolder(email, selectedFolder)

        result.onSuccess { loadedInbox ->
            inbox = loadedInbox
        }

        result.onFailure { exception ->
            errorMessage = exception.message
                ?: "Não foi possível carregar a caixa de entrada."
        }

        isLoading = false
    }

    if (selectedMessage != null) {
        EmailDetailsScreen(
            email = email,
            message = selectedMessage!!,
            folder = selectedFolder,
            mailService = mailService,
            onBack = {
                selectedMessage = null
            }
        )
        return
    }

    val currentInbox = inbox

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    Text(
                        text = "UERJ Mail",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Olá, $displayName")
                    Text(email, style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(20.dp))
                }

                MailFolder.entries.forEach { folder ->
                    NavigationDrawerItem(
                        label = { Text(folder.title) },
                        selected = selectedFolder == folder,
                        onClick = {
                            selectedFolder = folder
                            selectedMessage = null
                            reloadKey++
                            coroutineScope.launch {
                                drawerState.close()
                            }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            drawerState.open()
                        }
                    },
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp)
                ) {
                    Text("☰")
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = selectedFolder.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = { reloadKey++ },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Atualizar ${selectedFolder.title.lowercase()}")
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (currentInbox != null) {
                Text(
                    text = "${currentInbox.messages.size} mensagens · " +
                            "${currentInbox.unseenCount} não lidas",
                    style = MaterialTheme.typography.bodySmall
                )

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()

                if (currentInbox.messages.isEmpty()) {
                    Text(
                        text = "Nenhuma mensagem nesta caixa.",
                        modifier = Modifier.padding(top = 24.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        currentInbox.messages.reversed().forEach { message ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedMessage = message
                                    }
                                    .padding(vertical = 12.dp)
                            ) {
                                Text(
                                    text = message.subject.ifBlank {
                                        "(Sem assunto)"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (message.isRead) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )

                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = message.senders.firstOrNull()?.name
                                        ?: message.senders.firstOrNull()?.email
                                        ?: "Remetente desconhecido",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = buildString {
                                        append(message.relativeDate)
                                        if (message.hasAttachment) append(" · Anexo")
                                        if (!message.isRead) append(" · Não lida")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
            } else if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text("Buscando mensagens...")
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
fun EmailDetailsScreen(
    email: String,
    message: EmailMessage,
    folder: MailFolder,
    mailService: SOGoMailService,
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

    var renderedHtml by remember {
        mutableStateOf<String?>(null)
    }

    LaunchedEffect(email, message.uid, folder) {
        isLoading = true
        errorMessage = null
        emailDetails = null
        renderedHtml = null

        val result = mailService.getEmailDetails(
            email = email,
            uid = message.uid,
            folder = folder
        )

        result.onSuccess { details ->
            emailDetails = details
        }

        result.onFailure { exception ->
            errorMessage = exception.message
                ?: "Não foi possível carregar a mensagem."
        }

        isLoading = false
    }

    val details = emailDetails

    val body = remember(details?.parts) {
        EmailBodySelector.select(details?.parts)
    }

    val attachments = remember(details?.parts) {
        details?.parts?.findAttachments().orEmpty()
    }

    LaunchedEffect(body?.content, body?.contentType, details?.parts) {
        renderedHtml = null

        if (body == null) {
            return@LaunchedEffect
        }

        renderedHtml = if (
            body.contentType.startsWith("text/html", ignoreCase = true)
        ) {
            val htmlWithInlineImages = mailService.embedInlineImages(
                html = body.content,
                parts = details?.parts
            )

            ExternalImageLoader.enableExternalImages(
                htmlWithInlineImages
            )
        } else {
            body.content
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Button(onClick = onBack) {
            Text("Voltar")
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = details?.subject?.ifBlank { "(Sem assunto)" }
                ?: message.subject.ifBlank { "(Sem assunto)" },
            style = MaterialTheme.typography.headlineSmall
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (details != null) {
            Text(
                text = "De: ${
                    details.from.firstOrNull()?.name
                        ?: details.from.firstOrNull()?.email
                        ?: "Desconhecido"
                }"
            )

            Text(
                text = "Para: ${
                    details.to.joinToString { it.email }
                        .ifBlank { "Não informado" }
                }"
            )

            Text("Data: ${details.date}")
        } else {
            Text(
                text = "De: ${
                    message.senders.firstOrNull()?.email
                        ?: "Desconhecido"
                }"
            )

            Text("Data: ${message.relativeDate}")
        }

        Spacer(modifier = Modifier.height(20.dp))

        HorizontalDivider()

        Spacer(modifier = Modifier.height(16.dp))

        when {
            isLoading -> {
                CircularProgressIndicator()

                Spacer(modifier = Modifier.height(12.dp))

                Text("Carregando mensagem...")
            }

            errorMessage != null -> {
                Text(
                    text = errorMessage!!,
                    color = MaterialTheme.colorScheme.error
                )
            }

            details != null -> {
                if (body != null) {
                    Text(
                        text = "Corpo da mensagem (${body.contentType})",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    if (body.contentType.startsWith(
                            "text/html",
                            ignoreCase = true
                        )
                    ) {
                        val html = renderedHtml

                        if (html != null) {
                            HtmlEmailViewer(
                                html = html,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            CircularProgressIndicator()

                            Spacer(modifier = Modifier.height(8.dp))

                            Text("Preparando conteúdo do e-mail...")
                        }
                    } else {
                        Text(
                            text = body.content,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    Text(
                        text = "Não foi possível identificar o corpo da mensagem.",
                        color = MaterialTheme.colorScheme.error
                    )
                }

                EmailAttachments(
                    attachments = attachments,
                    email = email,
                    mailService = mailService,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
