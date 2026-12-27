
package com.uerjmail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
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
import uerjmail.composeapp.generated.resources.Res
import uerjmail.composeapp.generated.resources.uerj_logo

@Composable
fun App() {
    val systemDarkTheme = isSystemInDarkTheme()
    var darkThemeOverride by remember { mutableStateOf<Boolean?>(null) }
    val darkTheme = darkThemeOverride ?: systemDarkTheme

    UerjMailTheme(darkTheme = darkTheme) {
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
                    mailService = mailService,
                    darkTheme = darkTheme,
                    themeIsSystem = darkThemeOverride == null,
                    onSetDarkTheme = { darkThemeOverride = it }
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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
        LoginBrand()
        Spacer(modifier = Modifier.height(32.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    "Acesse sua conta",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "Entre com suas credenciais institucionais.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        errorMessage = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("E-mail institucional") },
                    placeholder = { Text("seuemail@graduacao.uerj.br") },
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    enabled = !isLoading,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMessage = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Senha") },
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    enabled = !isLoading,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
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
    }
}

@Composable
fun InboxScreen(
    email: String,
    displayName: String,
    mailService: SOGoMailService,
    darkTheme: Boolean,
    themeIsSystem: Boolean,
    onSetDarkTheme: (Boolean?) -> Unit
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
                                        themeIsSystem -> "Aparência: seguir tema do dispositivo"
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
                                    text = { Text("Seguir tema do dispositivo") },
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
                        label = { Text(folder.title) },
                        selected = selectedFolder == folder,
                        onClick = {
                            selectedFolder = folder
                            selectedMessage = null
                            reloadKey++
                            coroutineScope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }
    ) {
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
                    androidx.compose.material3.Icon(
                        imageVector = menuIcon,
                        contentDescription = "Abrir menu de pastas"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedFolder.title,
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
                    onClick = { reloadKey++ },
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

            if (currentInbox != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${currentInbox.messages.size} mensagens",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (currentInbox.unseenCount > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        androidx.compose.material3.Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "${currentInbox.unseenCount} não lidas",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                if (currentInbox.messages.isEmpty()) {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            androidx.compose.material3.Icon(
                                imageVector = folderIcons.getValue(selectedFolder),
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
                                text = "Nenhuma mensagem nesta caixa.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        currentInbox.messages.reversed().forEach { message ->
                            androidx.compose.material3.Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .semantics {
                                        stateDescription = if (message.isRead) "Lida" else "Não lida"
                                    }
                                    .clickable { selectedMessage = message },
                                shape = MaterialTheme.shapes.large,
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
                                    androidx.compose.material3.Surface(
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(42.dp),
                                        shape = androidx.compose.foundation.shape.CircleShape,
                                        color = if (message.isRead) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    ) {
                                        androidx.compose.foundation.layout.Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = (message.senders.firstOrNull()?.name
                                                    ?: message.senders.firstOrNull()?.email
                                                    ?: "?").trim().take(1).uppercase(),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (message.isRead) {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimary
                                                }
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = message.senders.firstOrNull()?.name
                                                    ?: message.senders.firstOrNull()?.email
                                                    ?: "Remetente desconhecido",
                                                modifier = Modifier.weight(1f),
                                                style = if (message.isRead) MaterialTheme.typography.bodyMedium
                                                    else MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = message.relativeDate,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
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
                                        Row(verticalAlignment = Alignment.CenterVertically) {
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
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                        }
                                    }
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

@Composable
fun EmailDetailsScreen(
    email: String,
    message: EmailMessage,
    folder: MailFolder,
    mailService: SOGoMailService,
    onBack: () -> Unit
) {
    val backIcon = remember { mailboxActionIcon("back") }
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
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.material3.IconButton(onClick = onBack) {
                androidx.compose.material3.Icon(
                    imageVector = backIcon,
                    contentDescription = "Voltar para a caixa"
                )
            }
            Text("Mensagem", style = MaterialTheme.typography.titleLarge)
        }
        HorizontalDivider()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            androidx.compose.material3.Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = details?.subject?.ifBlank { "(Sem assunto)" }
                            ?: message.subject.ifBlank { "(Sem assunto)" },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = details?.from?.firstOrNull()?.name
                            ?: details?.from?.firstOrNull()?.email
                            ?: message.senders.firstOrNull()?.name
                            ?: message.senders.firstOrNull()?.email
                            ?: "Remetente desconhecido",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    details?.from?.firstOrNull()?.email?.let { senderEmail ->
                        Text(
                            senderEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "Para: ${details?.to?.joinToString { it.email }
                            ?.ifBlank { "Não informado" } ?: "Não informado"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${details?.date ?: message.relativeDate}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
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
}
