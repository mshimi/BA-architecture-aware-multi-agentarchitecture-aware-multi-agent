package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code CREDENTIAL_UNLINKED} — a sign-in method was removed. Same linkless
 * courtesy as its sibling, other direction.
 *
 * <p>Placeholders: {@code {displayName}}, {@code {provider}}.
 */
final class CredentialUnlinkedDefault {

    private CredentialUnlinkedDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "A sign-in method was removed",
                        "Eine Anmeldemethode wurde entfernt",
                        "Способ входа удалён",
                        "È stato rimosso un metodo di accesso",
                        "Er is een inlogmethode verwijderd",
                        "Usunięto metodę logowania",
                        "Спосіб входу видалено",
                        "Se eliminó un método de inicio de sesión",
                        "Byl odebrán způsob přihlášení",
                        "A fost eliminată o metodă de autentificare",
                        "Egy bejelentkezési mód el lett távolítva",
                        "Une méthode de connexion a été supprimée"),
                of(
                        """
                        Hello {displayName},

                        {provider} was just removed from your Not Just Tours account as a way to sign in. Your other sign-in methods keep working.

                        If this was you, there is nothing to do. If it was NOT you, change your password now on the Not Just Tours website.
                        """,
                        """
                        Hallo {displayName},

                        {provider} wurde soeben als Anmeldemethode von deinem Not-Just-Tours-Konto entfernt. Deine übrigen Anmeldemethoden funktionieren weiterhin.

                        Wenn du das warst, musst du nichts tun. Wenn NICHT, ändere jetzt dein Passwort auf der Not-Just-Tours-Website.
                        """,
                        """
                        Здравствуйте, {displayName}!

                        {provider} только что был удалён из вашего аккаунта Not Just Tours как способ входа. Остальные способы входа продолжают работать.

                        Если это были вы, ничего делать не нужно. Если НЕТ — немедленно смените пароль на сайте Not Just Tours.
                        """,
                        """
                        Ciao {displayName},

                        {provider} è stato appena rimosso dal tuo account Not Just Tours come metodo di accesso. Gli altri metodi di accesso continuano a funzionare.

                        Se sei stato tu, non devi fare nulla. Se NON sei stato tu, cambia subito la password sul sito Not Just Tours.
                        """,
                        """
                        Hallo {displayName},

                        {provider} is zojuist als inlogmethode van je Not Just Tours-account verwijderd. Je overige inlogmethoden blijven werken.

                        Was jij dit, dan hoef je niets te doen. Was jij dit NIET, wijzig dan nu je wachtwoord op de Not Just Tours-website.
                        """,
                        """
                        Cześć {displayName},

                        {provider} został właśnie usunięty z Twojego konta Not Just Tours jako metoda logowania. Pozostałe metody logowania działają dalej.

                        Jeśli to Ty, nie musisz nic robić. Jeśli NIE — zmień teraz hasło na stronie Not Just Tours.
                        """,
                        """
                        Вітаємо, {displayName}!

                        {provider} щойно було видалено з вашого акаунта Not Just Tours як спосіб входу. Решта способів входу працюють далі.

                        Якщо це були ви, нічого робити не треба. Якщо НІ — негайно змініть пароль на сайті Not Just Tours.
                        """,
                        """
                        Hola {displayName}:

                        {provider} se acaba de eliminar de tu cuenta de Not Just Tours como método de inicio de sesión. Tus demás métodos siguen funcionando.

                        Si has sido tú, no tienes que hacer nada. Si NO has sido tú, cambia tu contraseña ahora en el sitio de Not Just Tours.
                        """,
                        """
                        Dobrý den, {displayName},

                        {provider} byl právě odebrán z vašeho účtu Not Just Tours jako způsob přihlášení. Ostatní způsoby přihlášení fungují dál.

                        Pokud jste to byl(a) vy, nemusíte dělat nic. Pokud NE, změňte si nyní heslo na webu Not Just Tours.
                        """,
                        """
                        Bună, {displayName},

                        {provider} tocmai a fost eliminat din contul tău Not Just Tours ca metodă de autentificare. Celelalte metode de autentificare funcționează în continuare.

                        Dacă ai fost tu, nu trebuie să faci nimic. Dacă NU ai fost tu, schimbă-ți acum parola pe site-ul Not Just Tours.
                        """,
                        """
                        Szia {displayName}!

                        A(z) {provider} az imént lett eltávolítva a Not Just Tours-fiókodból mint bejelentkezési mód. A többi bejelentkezési módod továbbra is működik.

                        Ha te voltál, nincs teendőd. Ha NEM te voltál, változtasd meg most a jelszavad a Not Just Tours oldalán.
                        """,
                        """
                        Bonjour {displayName},

                        {provider} vient d'être supprimé de votre compte Not Just Tours comme méthode de connexion. Vos autres méthodes de connexion continuent de fonctionner.

                        Si c'était vous, vous n'avez rien à faire. Si ce n'était PAS vous, changez votre mot de passe dès maintenant sur le site Not Just Tours.
                        """));
    }
}
