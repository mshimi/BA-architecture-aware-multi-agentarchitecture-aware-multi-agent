package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code SUPPORT_REPLY} — the customer's copy of an admin's answer.
 *
 * <p>{@code {excerpt}} is a preview, not the whole reply, so every language ends by pointing at the ticket
 * rather than inviting a reply to the mailbox this was sent from: answering here would land nowhere.
 *
 * <p>Placeholders: {@code {displayName}}, {@code {excerpt}}.
 */
final class SupportReplyDefault {

    private SupportReplyDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "We replied to your request",
                        "Wir haben auf deine Anfrage geantwortet",
                        "Мы ответили на ваше обращение",
                        "Abbiamo risposto alla tua richiesta",
                        "We hebben op je vraag gereageerd",
                        "Odpowiedzieliśmy na Twoje zgłoszenie",
                        "Ми відповіли на ваше звернення",
                        "Hemos respondido a tu solicitud",
                        "Odpověděli jsme na váš požadavek",
                        "Ți-am răspuns la solicitare",
                        "Válaszoltunk a kérésedre",
                        "Nous avons répondu à votre demande"),
                of(
                        """
                        Hello {displayName},

                        Our team has replied to your support request:

                        {excerpt}

                        Open the request in your account to read the full reply and answer.
                        """,
                        """
                        Hallo {displayName},

                        unser Team hat auf deine Support-Anfrage geantwortet:

                        {excerpt}

                        Öffne die Anfrage in deinem Konto, um die vollständige Antwort zu lesen und zu antworten.
                        """,
                        """
                        Здравствуйте, {displayName}!

                        Наша команда ответила на ваше обращение в поддержку:

                        {excerpt}

                        Откройте обращение в личном кабинете, чтобы прочитать ответ полностью и написать нам.
                        """,
                        """
                        Ciao {displayName},

                        il nostro team ha risposto alla tua richiesta di assistenza:

                        {excerpt}

                        Apri la richiesta nel tuo account per leggere la risposta completa e rispondere.
                        """,
                        """
                        Hallo {displayName},

                        ons team heeft op je supportvraag gereageerd:

                        {excerpt}

                        Open de vraag in je account om het volledige antwoord te lezen en te reageren.
                        """,
                        """
                        Cześć {displayName},

                        nasz zespół odpowiedział na Twoje zgłoszenie:

                        {excerpt}

                        Otwórz zgłoszenie na swoim koncie, aby przeczytać pełną odpowiedź i odpisać.
                        """,
                        """
                        Вітаємо, {displayName}!

                        Наша команда відповіла на ваше звернення до підтримки:

                        {excerpt}

                        Відкрийте звернення в особистому кабінеті, щоб прочитати відповідь повністю та відповісти.
                        """,
                        """
                        Hola {displayName}:

                        Nuestro equipo ha respondido a tu solicitud de soporte:

                        {excerpt}

                        Abre la solicitud en tu cuenta para leer la respuesta completa y contestar.
                        """,
                        """
                        Dobrý den, {displayName},

                        náš tým odpověděl na váš požadavek:

                        {excerpt}

                        Otevřete požadavek ve svém účtu, kde si přečtete celou odpověď a můžete reagovat.
                        """,
                        """
                        Bună, {displayName},

                        echipa noastră ți-a răspuns la solicitarea de asistență:

                        {excerpt}

                        Deschide solicitarea din contul tău pentru a citi răspunsul complet și a răspunde.
                        """,
                        """
                        Szia {displayName},

                        csapatunk válaszolt a support-kérésedre:

                        {excerpt}

                        Nyisd meg a kérést a fiókodban a teljes válasz elolvasásához és a válaszadáshoz.
                        """,
                        """
                        Bonjour {displayName},

                        notre équipe a répondu à votre demande d'assistance :

                        {excerpt}

                        Ouvrez la demande dans votre compte pour lire la réponse complète et y répondre.
                        """));
    }
}
