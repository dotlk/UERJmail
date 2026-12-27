package com.uerjmail.domain.model

/**
 * Standard special-mailbox names used by SOGo's mail routes.
 *
 * SOGo deployments can configure different IMAP mailbox names. These route
 * identifiers follow the conventional SOGo defaults and have not yet been
 * confirmed against the UERJ instance.
 */
enum class MailFolder(
    val title: String,
    val routeName: String
) {
    Inbox("Caixa de entrada", "folderINBOX"),
    Drafts("Rascunhos", "folderDrafts"),
    Sent("Enviados", "folderSent"),
    Trash("Lixeira", "folderTrash"),
    Junk("Lixo eletrônico", "folderJunk")
}
