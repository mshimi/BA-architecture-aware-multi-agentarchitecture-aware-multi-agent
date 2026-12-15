package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code SUPPORT_TICKET_ALERT} — the staff alert when a customer opens a ticket.
 *
 * <p>The one {@code STAFF} template. It goes to a single office inbox, which has no language preference of its
 * own, so it always renders in English at send time. The other eleven translations are still filled: the
 * audience is a policy, not a permanent fact, and a half-translated row would be the thing nobody remembers to
 * finish on the day a second office opens.
 *
 * <p>Deliberately terse and carries no customer identity beyond the subject line — it is a nudge to go and look
 * at the ticket, not a copy of it.
 *
 * <p>Placeholders: {@code {subject}}, {@code {category}}.
 */
final class SupportTicketAlertDefault {

    private SupportTicketAlertDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "New support ticket: {subject}",
                        "Neues Support-Ticket: {subject}",
                        "Новое обращение в поддержку: {subject}",
                        "Nuovo ticket di assistenza: {subject}",
                        "Nieuw supportticket: {subject}",
                        "Nowe zgłoszenie: {subject}",
                        "Нове звернення до підтримки: {subject}",
                        "Nueva solicitud de soporte: {subject}",
                        "Nový požadavek podpory: {subject}",
                        "Solicitare nouă de asistență: {subject}",
                        "Új support-jegy: {subject}",
                        "Nouveau ticket d'assistance : {subject}"),
                of(
                        """
                        A customer opened a support ticket.

                        Subject: {subject}
                        Category: {category}

                        Open the admin portal to read and reply.
                        """,
                        """
                        Ein Kunde hat ein Support-Ticket eröffnet.

                        Betreff: {subject}
                        Kategorie: {category}

                        Öffne das Admin-Portal, um zu lesen und zu antworten.
                        """,
                        """
                        Клиент создал обращение в поддержку.

                        Тема: {subject}
                        Категория: {category}

                        Откройте админ-портал, чтобы прочитать и ответить.
                        """,
                        """
                        Un cliente ha aperto un ticket di assistenza.

                        Oggetto: {subject}
                        Categoria: {category}

                        Apri il portale admin per leggere e rispondere.
                        """,
                        """
                        Een klant heeft een supportticket geopend.

                        Onderwerp: {subject}
                        Categorie: {category}

                        Open het adminportaal om te lezen en te reageren.
                        """,
                        """
                        Klient utworzył zgłoszenie do wsparcia.

                        Temat: {subject}
                        Kategoria: {category}

                        Otwórz panel administracyjny, aby przeczytać i odpowiedzieć.
                        """,
                        """
                        Клієнт створив звернення до підтримки.

                        Тема: {subject}
                        Категорія: {category}

                        Відкрийте адмін-портал, щоб прочитати та відповісти.
                        """,
                        """
                        Un cliente ha abierto una solicitud de soporte.

                        Asunto: {subject}
                        Categoría: {category}

                        Abre el portal de administración para leer y responder.
                        """,
                        """
                        Zákazník založil požadavek na podporu.

                        Předmět: {subject}
                        Kategorie: {category}

                        Otevřete administraci, kde si jej přečtete a odpovíte.
                        """,
                        """
                        Un client a deschis o solicitare de asistență.

                        Subiect: {subject}
                        Categorie: {category}

                        Deschide portalul de administrare pentru a citi și a răspunde.
                        """,
                        """
                        Egy ügyfél support-jegyet nyitott.

                        Tárgy: {subject}
                        Kategória: {category}

                        Nyisd meg az admin portált az elolvasáshoz és a válaszadáshoz.
                        """,
                        """
                        Un client a ouvert un ticket d'assistance.

                        Objet : {subject}
                        Catégorie : {category}

                        Ouvrez le portail admin pour lire et répondre.
                        """));
    }
}
