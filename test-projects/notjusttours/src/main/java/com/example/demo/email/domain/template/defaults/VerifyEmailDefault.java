package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code VERIFY_EMAIL} — the link that activates an account.
 *
 * <p>The most load-bearing mail the platform sends: without it an email registration can never complete, so
 * this default has to be correct in every language before anybody has edited anything.
 *
 * <p>Placeholders: {@code {displayName}}, {@code {verifyLink}}, {@code {validUntil}}.
 */
final class VerifyEmailDefault {

    private VerifyEmailDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "Confirm your email address",
                        "Bestätige deine E-Mail-Adresse",
                        "Подтвердите адрес электронной почты",
                        "Conferma il tuo indirizzo email",
                        "Bevestig je e-mailadres",
                        "Potwierdź swój adres e-mail",
                        "Підтвердьте адресу електронної пошти",
                        "Confirma tu dirección de correo electrónico",
                        "Potvrďte svou e-mailovou adresu",
                        "Confirmă-ți adresa de e-mail",
                        "Erősítsd meg az e-mail-címedet",
                        "Confirmez votre adresse e-mail"),
                of(
                        """
                        Hello {displayName},

                        Welcome to Not Just Tours. Please confirm your email address to activate your account:

                        {verifyLink}

                        This link is valid until {validUntil}. If you did not create an account, you can ignore this message.
                        """,
                        """
                        Hallo {displayName},

                        willkommen bei Not Just Tours. Bitte bestätige deine E-Mail-Adresse, um dein Konto zu aktivieren:

                        {verifyLink}

                        Dieser Link ist gültig bis {validUntil}. Falls du kein Konto erstellt hast, kannst du diese Nachricht ignorieren.
                        """,
                        """
                        Здравствуйте, {displayName}!

                        Добро пожаловать в Not Just Tours. Подтвердите адрес электронной почты, чтобы активировать аккаунт:

                        {verifyLink}

                        Ссылка действительна до {validUntil}. Если вы не создавали аккаунт, просто проигнорируйте это письмо.
                        """,
                        """
                        Ciao {displayName},

                        benvenuto in Not Just Tours. Conferma il tuo indirizzo email per attivare il tuo account:

                        {verifyLink}

                        Il link è valido fino al {validUntil}. Se non hai creato un account, puoi ignorare questo messaggio.
                        """,
                        """
                        Hallo {displayName},

                        welkom bij Not Just Tours. Bevestig je e-mailadres om je account te activeren:

                        {verifyLink}

                        Deze link is geldig tot {validUntil}. Heb je geen account aangemaakt? Dan kun je dit bericht negeren.
                        """,
                        """
                        Cześć {displayName},

                        witamy w Not Just Tours. Potwierdź swój adres e-mail, aby aktywować konto:

                        {verifyLink}

                        Link jest ważny do {validUntil}. Jeśli nie zakładałeś konta, zignoruj tę wiadomość.
                        """,
                        """
                        Вітаємо, {displayName}!

                        Ласкаво просимо до Not Just Tours. Підтвердьте адресу електронної пошти, щоб активувати обліковий запис:

                        {verifyLink}

                        Посилання дійсне до {validUntil}. Якщо ви не створювали обліковий запис, просто проігноруйте цей лист.
                        """,
                        """
                        Hola {displayName}:

                        Te damos la bienvenida a Not Just Tours. Confirma tu dirección de correo electrónico para activar tu cuenta:

                        {verifyLink}

                        El enlace es válido hasta {validUntil}. Si no has creado una cuenta, puedes ignorar este mensaje.
                        """,
                        """
                        Dobrý den, {displayName},

                        vítejte v Not Just Tours. Potvrďte prosím svou e-mailovou adresu a aktivujte si účet:

                        {verifyLink}

                        Odkaz je platný do {validUntil}. Pokud jste si účet nezakládali, tuto zprávu ignorujte.
                        """,
                        """
                        Bună, {displayName},

                        bine ai venit la Not Just Tours. Confirmă-ți adresa de e-mail pentru a-ți activa contul:

                        {verifyLink}

                        Linkul este valabil până la {validUntil}. Dacă nu ți-ai creat un cont, poți ignora acest mesaj.
                        """,
                        """
                        Szia {displayName},

                        üdvözlünk a Not Just Toursnál! Erősítsd meg az e-mail-címedet a fiókod aktiválásához:

                        {verifyLink}

                        A link {validUntil}-ig érvényes. Ha nem te hoztad létre a fiókot, hagyd figyelmen kívül ezt az üzenetet.
                        """,
                        """
                        Bonjour {displayName},

                        bienvenue chez Not Just Tours. Confirmez votre adresse e-mail pour activer votre compte :

                        {verifyLink}

                        Ce lien est valable jusqu'au {validUntil}. Si vous n'avez pas créé de compte, ignorez ce message.
                        """));
    }
}
