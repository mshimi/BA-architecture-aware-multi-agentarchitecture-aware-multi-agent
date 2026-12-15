package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code EMAIL_CHANGE_CONFIRM} — sent TO THE NEW address, which must prove itself
 * before the account moves. Two things every language says: nothing has changed yet (a half-moved account
 * would be alarming), and the link expires — unlike a review link, this one genuinely does.
 *
 * <p>Placeholders: {@code {displayName}}, {@code {confirmLink}}, {@code {validUntil}}.
 */
final class EmailChangeConfirmDefault {

    private EmailChangeConfirmDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "Confirm your new email address",
                        "Bestätige deine neue E-Mail-Adresse",
                        "Подтвердите новый адрес электронной почты",
                        "Conferma il tuo nuovo indirizzo email",
                        "Bevestig je nieuwe e-mailadres",
                        "Potwierdź nowy adres e-mail",
                        "Підтвердьте нову електронну адресу",
                        "Confirma tu nueva dirección de correo",
                        "Potvrďte novou e-mailovou adresu",
                        "Confirmă noua adresă de e-mail",
                        "Erősítsd meg az új e-mail-címed",
                        "Confirmez votre nouvelle adresse e-mail"),
                of(
                        """
                        Hello {displayName},

                        You asked to move your Not Just Tours account to this email address. Confirm it here:

                        {confirmLink}

                        This link is valid until {validUntil}. Nothing changes until you confirm — until then you keep signing in with your current address. If you did not ask for this, you can ignore this message.
                        """,
                        """
                        Hallo {displayName},

                        du hast darum gebeten, dein Not-Just-Tours-Konto auf diese E-Mail-Adresse umzuziehen. Bestätige das hier:

                        {confirmLink}

                        Dieser Link ist gültig bis {validUntil}. Bis zur Bestätigung ändert sich nichts — du meldest dich weiterhin mit deiner bisherigen Adresse an. Falls du das nicht warst, kannst du diese Nachricht ignorieren.
                        """,
                        """
                        Здравствуйте, {displayName}!

                        Вы попросили перенести ваш аккаунт Not Just Tours на этот адрес электронной почты. Подтвердите это здесь:

                        {confirmLink}

                        Ссылка действительна до {validUntil}. До подтверждения ничего не меняется — вы по-прежнему входите со своим текущим адресом. Если это были не вы, просто проигнорируйте это письмо.
                        """,
                        """
                        Ciao {displayName},

                        hai chiesto di spostare il tuo account Not Just Tours su questo indirizzo email. Confermalo qui:

                        {confirmLink}

                        Questo link è valido fino al {validUntil}. Fino alla conferma non cambia nulla — continui ad accedere con il tuo indirizzo attuale. Se non sei stato tu, puoi ignorare questo messaggio.
                        """,
                        """
                        Hallo {displayName},

                        je hebt gevraagd je Not Just Tours-account naar dit e-mailadres te verhuizen. Bevestig dat hier:

                        {confirmLink}

                        Deze link is geldig tot {validUntil}. Tot je bevestigt verandert er niets — je logt gewoon in met je huidige adres. Was jij dit niet, dan kun je dit bericht negeren.
                        """,
                        """
                        Cześć {displayName},

                        poprosiłeś(-aś) o przeniesienie konta Not Just Tours na ten adres e-mail. Potwierdź to tutaj:

                        {confirmLink}

                        Link jest ważny do {validUntil}. Do potwierdzenia nic się nie zmienia — nadal logujesz się dotychczasowym adresem. Jeśli to nie Ty, zignoruj tę wiadomość.
                        """,
                        """
                        Вітаємо, {displayName}!

                        Ви попросили перенести ваш акаунт Not Just Tours на цю електронну адресу. Підтвердьте це тут:

                        {confirmLink}

                        Посилання дійсне до {validUntil}. До підтвердження нічого не змінюється — ви й далі входите зі своєю поточною адресою. Якщо це були не ви, просто проігноруйте цей лист.
                        """,
                        """
                        Hola {displayName}:

                        Has pedido trasladar tu cuenta de Not Just Tours a esta dirección de correo. Confírmalo aquí:

                        {confirmLink}

                        Este enlace es válido hasta {validUntil}. Hasta que confirmes no cambia nada: sigues iniciando sesión con tu dirección actual. Si no lo has pedido tú, puedes ignorar este mensaje.
                        """,
                        """
                        Dobrý den, {displayName},

                        požádal(a) jste o přesun účtu Not Just Tours na tuto e-mailovou adresu. Potvrďte to zde:

                        {confirmLink}

                        Odkaz platí do {validUntil}. Do potvrzení se nic nemění — přihlašujete se dál svou stávající adresou. Pokud jste o to nežádal(a), tuto zprávu ignorujte.
                        """,
                        """
                        Bună, {displayName},

                        ai cerut mutarea contului tău Not Just Tours pe această adresă de e-mail. Confirmă aici:

                        {confirmLink}

                        Linkul este valabil până la {validUntil}. Până la confirmare nu se schimbă nimic — te autentifici în continuare cu adresa actuală. Dacă nu ai cerut tu asta, poți ignora acest mesaj.
                        """,
                        """
                        Szia {displayName}!

                        Azt kérted, hogy a Not Just Tours-fiókod erre az e-mail-címre költözzön. Erősítsd meg itt:

                        {confirmLink}

                        A link {validUntil}-ig érvényes. A megerősítésig semmi sem változik — továbbra is a jelenlegi címeddel jelentkezel be. Ha nem te kérted, hagyd figyelmen kívül ezt az üzenetet.
                        """,
                        """
                        Bonjour {displayName},

                        vous avez demandé à déplacer votre compte Not Just Tours vers cette adresse e-mail. Confirmez-le ici :

                        {confirmLink}

                        Ce lien est valable jusqu'au {validUntil}. Rien ne change tant que vous n'avez pas confirmé — vous continuez à vous connecter avec votre adresse actuelle. Si vous n'êtes pas à l'origine de cette demande, vous pouvez ignorer ce message.
                        """));
    }
}
