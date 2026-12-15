package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code CREDENTIAL_LINKED} — a sign-in method was added. Linkless like every
 * did-you-do-this notice: the one remedy it names (change the password) goes through the site the reader
 * already knows. {@code {provider}} stays a brand name in every language.
 *
 * <p>Placeholders: {@code {displayName}}, {@code {provider}}.
 */
final class CredentialLinkedDefault {

    private CredentialLinkedDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "A new sign-in method was added",
                        "Eine neue Anmeldemethode wurde hinzugefügt",
                        "Добавлен новый способ входа",
                        "È stato aggiunto un nuovo metodo di accesso",
                        "Er is een nieuwe inlogmethode toegevoegd",
                        "Dodano nową metodę logowania",
                        "Додано новий спосіб входу",
                        "Se añadió un nuevo método de inicio de sesión",
                        "Byl přidán nový způsob přihlášení",
                        "A fost adăugată o nouă metodă de autentificare",
                        "Új bejelentkezési mód lett hozzáadva",
                        "Une nouvelle méthode de connexion a été ajoutée"),
                of(
                        """
                        Hello {displayName},

                        {provider} was just linked to your Not Just Tours account as a way to sign in.

                        If this was you, there is nothing to do. If it was NOT you, change your password now on the Not Just Tours website — that signs out every open session.
                        """,
                        """
                        Hallo {displayName},

                        {provider} wurde soeben als Anmeldemethode mit deinem Not-Just-Tours-Konto verknüpft.

                        Wenn du das warst, musst du nichts tun. Wenn NICHT, ändere jetzt dein Passwort auf der Not-Just-Tours-Website — das meldet alle offenen Sitzungen ab.
                        """,
                        """
                        Здравствуйте, {displayName}!

                        {provider} только что был привязан к вашему аккаунту Not Just Tours как способ входа.

                        Если это были вы, ничего делать не нужно. Если НЕТ — немедленно смените пароль на сайте Not Just Tours: это завершит все открытые сессии.
                        """,
                        """
                        Ciao {displayName},

                        {provider} è stato appena collegato al tuo account Not Just Tours come metodo di accesso.

                        Se sei stato tu, non devi fare nulla. Se NON sei stato tu, cambia subito la password sul sito Not Just Tours — questo disconnette tutte le sessioni aperte.
                        """,
                        """
                        Hallo {displayName},

                        {provider} is zojuist aan je Not Just Tours-account gekoppeld als inlogmethode.

                        Was jij dit, dan hoef je niets te doen. Was jij dit NIET, wijzig dan nu je wachtwoord op de Not Just Tours-website — dat meldt alle openstaande sessies af.
                        """,
                        """
                        Cześć {displayName},

                        {provider} został właśnie połączony z Twoim kontem Not Just Tours jako metoda logowania.

                        Jeśli to Ty, nie musisz nic robić. Jeśli NIE — zmień teraz hasło na stronie Not Just Tours: to wyloguje wszystkie otwarte sesje.
                        """,
                        """
                        Вітаємо, {displayName}!

                        {provider} щойно було прив'язано до вашого акаунта Not Just Tours як спосіб входу.

                        Якщо це були ви, нічого робити не треба. Якщо НІ — негайно змініть пароль на сайті Not Just Tours: це завершить усі відкриті сесії.
                        """,
                        """
                        Hola {displayName}:

                        {provider} se acaba de vincular a tu cuenta de Not Just Tours como método de inicio de sesión.

                        Si has sido tú, no tienes que hacer nada. Si NO has sido tú, cambia tu contraseña ahora en el sitio de Not Just Tours: eso cierra todas las sesiones abiertas.
                        """,
                        """
                        Dobrý den, {displayName},

                        {provider} byl právě propojen s vaším účtem Not Just Tours jako způsob přihlášení.

                        Pokud jste to byl(a) vy, nemusíte dělat nic. Pokud NE, změňte si nyní heslo na webu Not Just Tours — tím odhlásíte všechny otevřené relace.
                        """,
                        """
                        Bună, {displayName},

                        {provider} tocmai a fost conectat la contul tău Not Just Tours ca metodă de autentificare.

                        Dacă ai fost tu, nu trebuie să faci nimic. Dacă NU ai fost tu, schimbă-ți acum parola pe site-ul Not Just Tours — asta deconectează toate sesiunile deschise.
                        """,
                        """
                        Szia {displayName}!

                        A(z) {provider} az imént lett összekapcsolva a Not Just Tours-fiókoddal bejelentkezési módként.

                        Ha te voltál, nincs teendőd. Ha NEM te voltál, változtasd meg most a jelszavad a Not Just Tours oldalán — ez minden nyitott munkamenetet kijelentkeztet.
                        """,
                        """
                        Bonjour {displayName},

                        {provider} vient d'être associé à votre compte Not Just Tours comme méthode de connexion.

                        Si c'était vous, vous n'avez rien à faire. Si ce n'était PAS vous, changez votre mot de passe dès maintenant sur le site Not Just Tours — cela déconnecte toutes les sessions ouvertes.
                        """));
    }
}
