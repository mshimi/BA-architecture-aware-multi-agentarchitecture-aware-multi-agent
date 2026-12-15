package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code PASSWORD_RESET} — the link that sets a new password.
 *
 * <p>Every language says the same two things, and both matter: the link is short-lived, and someone who did
 * not ask for it should be told their password has NOT changed. A reset mail that only carries a link reads
 * like a compromise to the person who did not request it.
 *
 * <p>Placeholders: {@code {displayName}}, {@code {resetLink}}, {@code {validUntil}}.
 */
final class PasswordResetDefault {

    private PasswordResetDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "Reset your password",
                        "Setze dein Passwort zurück",
                        "Сброс пароля",
                        "Reimposta la tua password",
                        "Stel je wachtwoord opnieuw in",
                        "Zresetuj hasło",
                        "Скидання пароля",
                        "Restablece tu contraseña",
                        "Obnovení hesla",
                        "Resetează-ți parola",
                        "Állítsd vissza a jelszavad",
                        "Réinitialisez votre mot de passe"),
                of(
                        """
                        Hello {displayName},

                        We received a request to reset your Not Just Tours password. Choose a new one here:

                        {resetLink}

                        This link is valid until {validUntil}. If you did not ask for this, you can ignore this message — your password has not changed.
                        """,
                        """
                        Hallo {displayName},

                        wir haben eine Anfrage erhalten, dein Not-Just-Tours-Passwort zurückzusetzen. Hier kannst du ein neues wählen:

                        {resetLink}

                        Dieser Link ist gültig bis {validUntil}. Falls die Anfrage nicht von dir kam, kannst du diese Nachricht ignorieren — dein Passwort wurde nicht geändert.
                        """,
                        """
                        Здравствуйте, {displayName}!

                        Мы получили запрос на сброс пароля в Not Just Tours. Задайте новый пароль здесь:

                        {resetLink}

                        Ссылка действительна до {validUntil}. Если вы не запрашивали сброс, просто проигнорируйте это письмо — пароль остался прежним.
                        """,
                        """
                        Ciao {displayName},

                        abbiamo ricevuto una richiesta di reimpostazione della tua password Not Just Tours. Scegline una nuova qui:

                        {resetLink}

                        Il link è valido fino al {validUntil}. Se non hai fatto tu la richiesta, ignora questo messaggio: la tua password non è cambiata.
                        """,
                        """
                        Hallo {displayName},

                        we hebben een verzoek ontvangen om je Not Just Tours-wachtwoord opnieuw in te stellen. Kies hier een nieuw wachtwoord:

                        {resetLink}

                        Deze link is geldig tot {validUntil}. Heb je dit niet aangevraagd? Negeer dit bericht — je wachtwoord is niet gewijzigd.
                        """,
                        """
                        Cześć {displayName},

                        otrzymaliśmy prośbę o zresetowanie hasła w Not Just Tours. Ustaw nowe hasło tutaj:

                        {resetLink}

                        Link jest ważny do {validUntil}. Jeśli to nie Ty prosiłeś o zmianę, zignoruj tę wiadomość — Twoje hasło pozostaje bez zmian.
                        """,
                        """
                        Вітаємо, {displayName}!

                        Ми отримали запит на скидання пароля в Not Just Tours. Оберіть новий пароль тут:

                        {resetLink}

                        Посилання дійсне до {validUntil}. Якщо ви не надсилали запит, проігноруйте цей лист — ваш пароль не змінено.
                        """,
                        """
                        Hola {displayName}:

                        Hemos recibido una solicitud para restablecer tu contraseña de Not Just Tours. Elige una nueva aquí:

                        {resetLink}

                        El enlace es válido hasta {validUntil}. Si no lo has solicitado, ignora este mensaje: tu contraseña no ha cambiado.
                        """,
                        """
                        Dobrý den, {displayName},

                        obdrželi jsme žádost o obnovení hesla k účtu Not Just Tours. Nové heslo si nastavíte zde:

                        {resetLink}

                        Odkaz je platný do {validUntil}. Pokud jste o obnovení nežádali, zprávu ignorujte — vaše heslo se nezměnilo.
                        """,
                        """
                        Bună, {displayName},

                        am primit o solicitare de resetare a parolei tale Not Just Tours. Alege una nouă aici:

                        {resetLink}

                        Linkul este valabil până la {validUntil}. Dacă nu tu ai cerut asta, poți ignora mesajul — parola ta nu a fost schimbată.
                        """,
                        """
                        Szia {displayName},

                        kérést kaptunk a Not Just Tours jelszavad visszaállítására. Itt választhatsz újat:

                        {resetLink}

                        A link {validUntil}-ig érvényes. Ha nem te kérted, hagyd figyelmen kívül ezt az üzenetet — a jelszavad nem változott.
                        """,
                        """
                        Bonjour {displayName},

                        nous avons reçu une demande de réinitialisation de votre mot de passe Not Just Tours. Choisissez-en un nouveau ici :

                        {resetLink}

                        Ce lien est valable jusqu'au {validUntil}. Si vous n'êtes pas à l'origine de cette demande, ignorez ce message : votre mot de passe n'a pas été modifié.
                        """));
    }
}
