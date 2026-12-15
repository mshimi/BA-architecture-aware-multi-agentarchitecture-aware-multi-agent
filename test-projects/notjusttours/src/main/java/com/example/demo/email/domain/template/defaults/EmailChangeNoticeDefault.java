package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code EMAIL_CHANGE_NOTICE} — the plain notice to the OLD address that someone
 * asked to move the account. Deliberately linkless: there is nothing here to click and so nothing to
 * phish; the one action it recommends (reset the password NOW if this wasn't you) goes through the site
 * the reader already knows. This mail is the whole reason a hijack attempt cannot happen silently.
 *
 * <p>Placeholders: {@code {displayName}}, {@code {newEmail}}.
 */
final class EmailChangeNoticeDefault {

    private EmailChangeNoticeDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "Your email address is being changed",
                        "Deine E-Mail-Adresse wird geändert",
                        "Ваш адрес электронной почты меняется",
                        "Il tuo indirizzo email sta per essere cambiato",
                        "Je e-mailadres wordt gewijzigd",
                        "Twój adres e-mail jest zmieniany",
                        "Вашу електронну адресу змінюють",
                        "Tu dirección de correo está siendo cambiada",
                        "Vaše e-mailová adresa se mění",
                        "Adresa ta de e-mail este în curs de schimbare",
                        "Az e-mail-címed módosítás alatt áll",
                        "Votre adresse e-mail est en cours de modification"),
                of(
                        """
                        Hello {displayName},

                        Someone — hopefully you — asked to move your Not Just Tours account to {newEmail}. The change only takes effect once that address confirms it.

                        If this was you, there is nothing to do here. If it was NOT you, change your password now on the Not Just Tours website — that cancels every open session, and the move cannot complete without your password.
                        """,
                        """
                        Hallo {displayName},

                        jemand — hoffentlich du — hat darum gebeten, dein Not-Just-Tours-Konto auf {newEmail} umzuziehen. Die Änderung wird erst wirksam, wenn diese Adresse sie bestätigt.

                        Wenn du das warst, musst du nichts weiter tun. Wenn NICHT, ändere jetzt dein Passwort auf der Not-Just-Tours-Website — das beendet alle offenen Sitzungen, und ohne dein Passwort kann der Umzug nicht abgeschlossen werden.
                        """,
                        """
                        Здравствуйте, {displayName}!

                        Кто-то — надеемся, что вы — попросил перенести ваш аккаунт Not Just Tours на адрес {newEmail}. Изменение вступит в силу только после подтверждения с этого адреса.

                        Если это были вы, ничего делать не нужно. Если НЕТ — немедленно смените пароль на сайте Not Just Tours: это завершит все открытые сессии, а без вашего пароля перенос не может быть завершён.
                        """,
                        """
                        Ciao {displayName},

                        qualcuno — speriamo tu — ha chiesto di spostare il tuo account Not Just Tours su {newEmail}. La modifica avrà effetto solo quando quell'indirizzo la confermerà.

                        Se sei stato tu, non devi fare nulla. Se NON sei stato tu, cambia subito la password sul sito Not Just Tours — questo chiude tutte le sessioni aperte, e senza la tua password lo spostamento non può completarsi.
                        """,
                        """
                        Hallo {displayName},

                        iemand — hopelijk jij — heeft gevraagd je Not Just Tours-account te verhuizen naar {newEmail}. De wijziging gaat pas in zodra dat adres haar bevestigt.

                        Was jij dit, dan hoef je niets te doen. Was jij dit NIET, wijzig dan nu je wachtwoord op de Not Just Tours-website — dat beëindigt alle openstaande sessies, en zonder jouw wachtwoord kan de verhuizing niet worden afgerond.
                        """,
                        """
                        Cześć {displayName},

                        ktoś — mamy nadzieję, że Ty — poprosił o przeniesienie konta Not Just Tours na adres {newEmail}. Zmiana wejdzie w życie dopiero po potwierdzeniu z tego adresu.

                        Jeśli to Ty, nie musisz nic robić. Jeśli NIE — zmień teraz hasło na stronie Not Just Tours: to zakończy wszystkie otwarte sesje, a bez Twojego hasła przeniesienie nie może zostać dokończone.
                        """,
                        """
                        Вітаємо, {displayName}!

                        Хтось — сподіваємося, що ви — попросив перенести ваш акаунт Not Just Tours на адресу {newEmail}. Зміна набуде чинності лише після підтвердження з цієї адреси.

                        Якщо це були ви, нічого робити не треба. Якщо НІ — негайно змініть пароль на сайті Not Just Tours: це завершить усі відкриті сесії, а без вашого пароля перенесення не може бути завершене.
                        """,
                        """
                        Hola {displayName}:

                        Alguien —esperamos que tú— ha pedido trasladar tu cuenta de Not Just Tours a {newEmail}. El cambio solo se hará efectivo cuando esa dirección lo confirme.

                        Si has sido tú, no tienes que hacer nada. Si NO has sido tú, cambia tu contraseña ahora en el sitio de Not Just Tours: eso cierra todas las sesiones abiertas, y sin tu contraseña el traslado no puede completarse.
                        """,
                        """
                        Dobrý den, {displayName},

                        někdo — doufejme, že vy — požádal o přesun vašeho účtu Not Just Tours na adresu {newEmail}. Změna se projeví, až ji tato adresa potvrdí.

                        Pokud jste to byl(a) vy, nemusíte dělat nic. Pokud NE, změňte si nyní heslo na webu Not Just Tours — tím ukončíte všechny otevřené relace a bez vašeho hesla nelze přesun dokončit.
                        """,
                        """
                        Bună, {displayName},

                        cineva — sperăm că tu — a cerut mutarea contului tău Not Just Tours pe {newEmail}. Schimbarea intră în vigoare abia după ce acea adresă o confirmă.

                        Dacă ai fost tu, nu trebuie să faci nimic. Dacă NU ai fost tu, schimbă-ți acum parola pe site-ul Not Just Tours — asta închide toate sesiunile deschise, iar fără parola ta mutarea nu se poate finaliza.
                        """,
                        """
                        Szia {displayName}!

                        Valaki — remélhetőleg te — azt kérte, hogy a Not Just Tours-fiókod a(z) {newEmail} címre költözzön. A módosítás csak akkor lép életbe, ha az a cím megerősíti.

                        Ha te voltál, nincs teendőd. Ha NEM te voltál, változtasd meg most a jelszavad a Not Just Tours oldalán — ez lezár minden nyitott munkamenetet, és a jelszavad nélkül a költözés nem fejeződhet be.
                        """,
                        """
                        Bonjour {displayName},

                        quelqu'un — vous, espérons-le — a demandé à déplacer votre compte Not Just Tours vers {newEmail}. Le changement ne prendra effet que lorsque cette adresse l'aura confirmé.

                        Si c'était vous, vous n'avez rien à faire. Si ce n'était PAS vous, changez votre mot de passe dès maintenant sur le site Not Just Tours — cela ferme toutes les sessions ouvertes, et sans votre mot de passe le déplacement ne peut pas aboutir.
                        """));
    }
}
