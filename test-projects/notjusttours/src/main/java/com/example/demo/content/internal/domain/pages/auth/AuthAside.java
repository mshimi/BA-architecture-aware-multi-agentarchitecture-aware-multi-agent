package com.example.demo.content.internal.domain.pages.auth;

import com.example.demo.content.internal.domain.pages.Image;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The marketing <strong>aside</strong> of an auth page (login / register / forgot-password / reset-password) — the
 * poster panel beside the form: its own {@code background} {@link Image}, {@code eyebrow} / {@code heading} /
 * {@code subheading}, a {@code socialProof} line, and a row of trust {@code highlights}. Its stable {@link #key()} is
 * {@code "aside"}; toggled via {@code visible}; all copy is {@link Translated} across every storefront language. The
 * {@code login/register/forgotPassword/resetPassword} factories are the built-in defaults (shared trust chips + social
 * proof, page-specific eyebrow / heading / sub; no background image until an admin uploads one — each page gets its own).
 */
public record AuthAside(String key, boolean visible, Image background, Translated<String> eyebrow,
        Translated<String> heading, Translated<String> subheading, Translated<String> socialProof,
        List<Translated<String>> highlights) implements Section {

    /** The stable section key for an auth page's aside. */
    public static final String KEY = "aside";

    /**
     * The stable section keys for the two asides of the verify-email page. That one route renders a different poster
     * depending on whether the token verified, so its page carries <strong>two</strong> asides distinguished by
     * {@link #key()} — exactly what the key exists for — rather than being split into two page keys.
     */
    public static final String KEY_SUCCESS = "aside-success";

    /** @see #KEY_SUCCESS */
    public static final String KEY_ERROR = "aside-error";

    /** The built-in default login aside. */
    public static AuthAside login() {
        return new AuthAside(
                KEY,
                true,
                null, // no background image until an admin uploads one
                Translations.of("Welcome back",
                        "Willkommen zurück",
                        "С возвращением",
                        "Bentornato",
                        "Welkom terug",
                        "Witaj ponownie",
                        "З поверненням",
                        "Bienvenido de nuevo",
                        "Vítejte zpět",
                        "Bine ai revenit",
                        "Üdv újra",
                        "Bon retour"),
                Translations.of("Your next adventure is one tap away.",
                        "Ihr nächstes Abenteuer ist nur einen Klick entfernt.",
                        "Ваше следующее приключение в одном касании.",
                        "La tua prossima avventura è a un tocco di distanza.",
                        "Je volgende avontuur is één tik verwijderd.",
                        "Twoja następna przygoda jest o jedno kliknięcie.",
                        "Ваша наступна пригода — за один дотик.",
                        "Tu próxima aventura está a un toque de distancia.",
                        "Vaše další dobrodružství je na jedno klepnutí.",
                        "Următoarea ta aventură este la o atingere distanță.",
                        "A következő kalandod egy érintésnyire van.",
                        "Votre prochaine aventure est à portée de clic."),
                Translations.of("Sign in to manage bookings, save favourites and check out faster.",
                        "Melden Sie sich an, um Buchungen zu verwalten, Favoriten zu speichern und schneller zu bezahlen.",
                        "Войдите, чтобы управлять бронированиями, сохранять избранное и быстрее оформлять заказ.",
                        "Accedi per gestire le prenotazioni, salvare i preferiti e pagare più velocemente.",
                        "Log in om boekingen te beheren, favorieten op te slaan en sneller af te rekenen.",
                        "Zaloguj się, aby zarządzać rezerwacjami, zapisywać ulubione i płacić szybciej.",
                        "Увійдіть, щоб керувати бронюваннями, зберігати улюблене й швидше оформлювати замовлення.",
                        "Inicia sesión para gestionar reservas, guardar favoritos y pagar más rápido.",
                        "Přihlaste se, abyste spravovali rezervace, ukládali oblíbené a rychleji platili.",
                        "Autentifică-te pentru a gestiona rezervările, a salva favoritele și a plăti mai repede.",
                        "Jelentkezz be, hogy kezeld a foglalásaidat, mentsd a kedvenceket és gyorsabban fizess.",
                        "Connectez-vous pour gérer vos réservations, enregistrer vos favoris et payer plus vite."),
                defaultSocialProof(),
                defaultHighlights());
    }

    /** The built-in default register aside. */
    public static AuthAside register() {
        return new AuthAside(
                KEY,
                true,
                null, // no background image until an admin uploads one
                Translations.of("Join us",
                        "Werden Sie Mitglied",
                        "Присоединяйтесь",
                        "Unisciti a noi",
                        "Doe mee",
                        "Dołącz do nas",
                        "Приєднуйтесь",
                        "Únete",
                        "Přidejte se",
                        "Alătură-te",
                        "Csatlakozz",
                        "Rejoignez-nous"),
                Translations.of("Start planning unforgettable trips.",
                        "Planen Sie unvergessliche Reisen.",
                        "Начните планировать незабываемые путешествия.",
                        "Inizia a pianificare viaggi indimenticabili.",
                        "Begin met het plannen van onvergetelijke reizen.",
                        "Zacznij planować niezapomniane podróże.",
                        "Почніть планувати незабутні подорожі.",
                        "Empieza a planear viajes inolvidables.",
                        "Začněte plánovat nezapomenutelné výlety.",
                        "Începe să planifici călătorii de neuitat.",
                        "Kezdd el megtervezni felejthetetlen utazásaidat.",
                        "Commencez à planifier des voyages inoubliables."),
                Translations.of("Create an account to book experiences and keep everything in one place.",
                        "Erstellen Sie ein Konto, um Erlebnisse zu buchen und alles an einem Ort zu behalten.",
                        "Создайте аккаунт, чтобы бронировать впечатления и хранить всё в одном месте.",
                        "Crea un account per prenotare esperienze e avere tutto in un unico posto.",
                        "Maak een account om ervaringen te boeken en alles op één plek te houden.",
                        "Załóż konto, aby rezerwować atrakcje i mieć wszystko w jednym miejscu.",
                        "Створіть акаунт, щоб бронювати враження й тримати все в одному місці.",
                        "Crea una cuenta para reservar experiencias y tenerlo todo en un solo lugar.",
                        "Vytvořte si účet, abyste rezervovali zážitky a měli vše na jednom místě.",
                        "Creează un cont pentru a rezerva experiențe și a ține totul într-un singur loc.",
                        "Hozz létre fiókot, hogy élményeket foglalj és mindent egy helyen tarts.",
                        "Créez un compte pour réserver des expériences et tout garder au même endroit."),
                defaultSocialProof(),
                defaultHighlights());
    }

    /** The built-in default forgot-password aside. */
    public static AuthAside forgotPassword() {
        return new AuthAside(
                KEY,
                true,
                null, // no background image until an admin uploads one
                Translations.of("Password help",
                        "Passwort-Hilfe",
                        "Помощь с паролем",
                        "Aiuto password",
                        "Wachtwoordhulp",
                        "Pomoc z hasłem",
                        "Допомога з паролем",
                        "Ayuda con la contraseña",
                        "Pomoc s heslem",
                        "Ajutor parolă",
                        "Jelszó-segítség",
                        "Aide mot de passe"),
                Translations.of("Forgot your password? No worries.",
                        "Passwort vergessen? Kein Problem.",
                        "Забыли пароль? Не беда.",
                        "Password dimenticata? Nessun problema.",
                        "Wachtwoord vergeten? Geen zorgen.",
                        "Nie pamiętasz hasła? Nic straconego.",
                        "Забули пароль? Не хвилюйтеся.",
                        "¿Olvidaste tu contraseña? Sin problema.",
                        "Zapomněli jste heslo? Žádný problém.",
                        "Ai uitat parola? Nicio grijă.",
                        "Elfelejtetted a jelszavad? Semmi gond.",
                        "Mot de passe oublié ? Pas de souci."),
                Translations.of("Enter your email and we'll send you a link to reset it.",
                        "Geben Sie Ihre E-Mail-Adresse ein und wir senden Ihnen einen Link zum Zurücksetzen.",
                        "Введите свой email, и мы отправим ссылку для сброса пароля.",
                        "Inserisci la tua email e ti invieremo un link per reimpostarla.",
                        "Voer je e-mailadres in en we sturen je een link om het opnieuw in te stellen.",
                        "Podaj swój adres e-mail, a wyślemy Ci link do zresetowania hasła.",
                        "Введіть свою електронну пошту, і ми надішлемо посилання для скидання.",
                        "Introduce tu correo y te enviaremos un enlace para restablecerla.",
                        "Zadejte svůj e-mail a pošleme vám odkaz pro obnovení.",
                        "Introdu adresa de e-mail și îți vom trimite un link pentru resetare.",
                        "Add meg az e-mail-címed, és küldünk egy linket a visszaállításhoz.",
                        "Saisissez votre e-mail et nous vous enverrons un lien pour le réinitialiser."),
                defaultSocialProof(),
                defaultHighlights());
    }

    /** The built-in default reset-password aside. */
    public static AuthAside resetPassword() {
        return new AuthAside(
                KEY,
                true,
                null, // no background image until an admin uploads one
                Translations.of("Password help",
                        "Passwort-Hilfe",
                        "Помощь с паролем",
                        "Aiuto password",
                        "Wachtwoordhulp",
                        "Pomoc z hasłem",
                        "Допомога з паролем",
                        "Ayuda con la contraseña",
                        "Pomoc s heslem",
                        "Ajutor parolă",
                        "Jelszó-segítség",
                        "Aide mot de passe"),
                Translations.of("Set a new password.",
                        "Neues Passwort festlegen.",
                        "Задайте новый пароль.",
                        "Imposta una nuova password.",
                        "Stel een nieuw wachtwoord in.",
                        "Ustaw nowe hasło.",
                        "Установіть новий пароль.",
                        "Establece una nueva contraseña.",
                        "Nastavte nové heslo.",
                        "Setează o parolă nouă.",
                        "Állíts be új jelszót.",
                        "Définissez un nouveau mot de passe."),
                Translations.of("Choose a strong password to secure your account.",
                        "Wählen Sie ein sicheres Passwort, um Ihr Konto zu schützen.",
                        "Выберите надёжный пароль, чтобы защитить свой аккаунт.",
                        "Scegli una password sicura per proteggere il tuo account.",
                        "Kies een sterk wachtwoord om je account te beveiligen.",
                        "Wybierz silne hasło, aby zabezpieczyć swoje konto.",
                        "Виберіть надійний пароль, щоб захистити свій акаунт.",
                        "Elige una contraseña segura para proteger tu cuenta.",
                        "Zvolte silné heslo pro zabezpečení účtu.",
                        "Alege o parolă puternică pentru a-ți proteja contul.",
                        "Válassz erős jelszót a fiókod védelméhez.",
                        "Choisissez un mot de passe fort pour protéger votre compte."),
                defaultSocialProof(),
                defaultHighlights());
    }

    /** The built-in default two-factor (TOTP) challenge aside. */
    public static AuthAside totp() {
        return new AuthAside(
                KEY,
                true,
                null, // no background image until an admin uploads one
                Translations.of("Security",
                        "Sicherheit",
                        "Безопасность",
                        "Sicurezza",
                        "Beveiliging",
                        "Bezpieczeństwo",
                        "Безпека",
                        "Seguridad",
                        "Zabezpečení",
                        "Securitate",
                        "Biztonság",
                        "Sécurité"),
                Translations.of("One more step to keep you safe.",
                        "Nur noch ein Schritt zu Ihrer Sicherheit.",
                        "Ещё один шаг для вашей безопасности.",
                        "Ancora un passo per la tua sicurezza.",
                        "Nog één stap voor je veiligheid.",
                        "Jeszcze jeden krok dla Twojego bezpieczeństwa.",
                        "Ще один крок для вашої безпеки.",
                        "Un paso más para mantenerte seguro.",
                        "Ještě jeden krok pro vaši bezpečnost.",
                        "Încă un pas pentru siguranța ta.",
                        "Még egy lépés a biztonságodért.",
                        "Encore une étape pour votre sécurité."),
                Translations.of("Enter the code from your authenticator to finish signing in.",
                        "Geben Sie den Code aus Ihrer Authenticator-App ein, um die Anmeldung abzuschließen.",
                        "Введите код из приложения-аутентификатора, чтобы завершить вход.",
                        "Inserisci il codice della tua app di autenticazione per completare l'accesso.",
                        "Voer de code uit je authenticator in om het inloggen te voltooien.",
                        "Wprowadź kod z aplikacji uwierzytelniającej, aby dokończyć logowanie.",
                        "Введіть код із програми-автентифікатора, щоб завершити вхід.",
                        "Introduce el código de tu aplicación de autenticación para completar el inicio de sesión.",
                        "Zadejte kód z autentizační aplikace pro dokončení přihlášení.",
                        "Introdu codul din aplicația de autentificare pentru a finaliza conectarea.",
                        "Add meg a hitelesítő alkalmazás kódját a bejelentkezés befejezéséhez.",
                        "Saisissez le code de votre application d'authentification pour terminer la connexion."),
                defaultSocialProof(),
                defaultHighlights());
    }

    /** The built-in default "check your inbox" aside shown right after registering. */
    public static AuthAside registerSuccess() {
        return new AuthAside(
                KEY,
                true,
                null, // no background image until an admin uploads one
                Translations.of("Almost there",
                        "Fast geschafft",
                        "Почти готово",
                        "Ci siamo quasi",
                        "Bijna klaar",
                        "Już prawie",
                        "Майже готово",
                        "Ya casi está",
                        "Už to skoro je",
                        "Aproape gata",
                        "Már majdnem",
                        "Presque terminé"),
                Translations.of("Check your inbox to confirm.",
                        "Prüfen Sie Ihr Postfach zur Bestätigung.",
                        "Проверьте почту для подтверждения.",
                        "Controlla la tua casella di posta per confermare.",
                        "Check je inbox om te bevestigen.",
                        "Sprawdź skrzynkę, aby potwierdzić.",
                        "Перевірте пошту для підтвердження.",
                        "Revisa tu bandeja de entrada para confirmar.",
                        "Zkontrolujte schránku pro potvrzení.",
                        "Verifică-ți e-mailul pentru confirmare.",
                        "Nézd meg a postaládád a megerősítéshez.",
                        "Consultez votre boîte mail pour confirmer."),
                Translations.of("We've sent you a verification link to finish setting up your account.",
                        "Wir haben Ihnen einen Bestätigungslink gesendet, um Ihr Konto fertig einzurichten.",
                        "Мы отправили вам ссылку для подтверждения, чтобы завершить настройку аккаунта.",
                        "Ti abbiamo inviato un link di verifica per completare la configurazione del tuo account.",
                        "We hebben je een verificatielink gestuurd om je account af te ronden.",
                        "Wysłaliśmy Ci link weryfikacyjny, aby dokończyć zakładanie konta.",
                        "Ми надіслали вам посилання для підтвердження, щоб завершити налаштування акаунта.",
                        "Te hemos enviado un enlace de verificación para terminar de configurar tu cuenta.",
                        "Poslali jsme vám ověřovací odkaz pro dokončení nastavení účtu.",
                        "Ți-am trimis un link de verificare pentru a finaliza configurarea contului.",
                        "Küldtünk egy megerősítő linket a fiókod beállításának befejezéséhez.",
                        "Nous vous avons envoyé un lien de vérification pour finaliser votre compte."),
                defaultSocialProof(),
                defaultHighlights());
    }

    /** The built-in default verify-email aside for a <strong>successful</strong> confirmation. */
    public static AuthAside verifyEmailSuccess() {
        return new AuthAside(
                KEY_SUCCESS,
                true,
                null, // no background image until an admin uploads one
                verificationEyebrow(),
                Translations.of("You're all set.",
                        "Alles erledigt.",
                        "Всё готово.",
                        "È tutto pronto.",
                        "Je bent helemaal klaar.",
                        "Wszystko gotowe.",
                        "Усе готово.",
                        "Todo listo.",
                        "Máte hotovo.",
                        "Totul e gata.",
                        "Minden kész.",
                        "Tout est prêt."),
                Translations.of("Your email is confirmed — time to start exploring.",
                        "Ihre E-Mail ist bestätigt — Zeit, auf Entdeckungsreise zu gehen.",
                        "Ваша почта подтверждена — пора отправляться в путешествие.",
                        "La tua email è confermata — è ora di esplorare.",
                        "Je e-mailadres is bevestigd — tijd om te ontdekken.",
                        "Twój e-mail został potwierdzony — czas na odkrywanie.",
                        "Вашу пошту підтверджено — час вирушати на пошуки пригод.",
                        "Tu correo está confirmado: es hora de explorar.",
                        "Váš e-mail je potvrzen — je čas objevovat.",
                        "E-mailul tău este confirmat — e timpul să explorezi.",
                        "Az e-mail-címed megerősítve — ideje felfedezni.",
                        "Votre e-mail est confirmé — place à l'exploration."),
                defaultSocialProof(),
                defaultHighlights());
    }

    /** The built-in default verify-email aside for an <strong>expired / invalid</strong> link. */
    public static AuthAside verifyEmailError() {
        return new AuthAside(
                KEY_ERROR,
                true,
                null, // no background image until an admin uploads one
                verificationEyebrow(),
                Translations.of("That link didn't work.",
                        "Dieser Link hat nicht funktioniert.",
                        "Ссылка не сработала.",
                        "Quel link non ha funzionato.",
                        "Die link werkte niet.",
                        "Ten link nie zadziałał.",
                        "Це посилання не спрацювало.",
                        "Ese enlace no funcionó.",
                        "Tento odkaz nefungoval.",
                        "Linkul nu a funcționat.",
                        "Ez a link nem működött.",
                        "Ce lien n'a pas fonctionné."),
                Translations.of("The verification link may have expired or already been used.",
                        "Der Bestätigungslink ist möglicherweise abgelaufen oder wurde bereits verwendet.",
                        "Возможно, срок действия ссылки истёк или она уже использована.",
                        "Il link di verifica potrebbe essere scaduto o già utilizzato.",
                        "De verificatielink is mogelijk verlopen of al gebruikt.",
                        "Link weryfikacyjny mógł wygasnąć lub został już użyty.",
                        "Можливо, термін дії посилання минув або його вже використано.",
                        "Es posible que el enlace de verificación haya caducado o ya se haya usado.",
                        "Ověřovací odkaz mohl vypršet nebo už byl použit.",
                        "Este posibil ca linkul de verificare să fi expirat sau să fi fost deja folosit.",
                        "A megerősítő link lejárhatott, vagy már felhasználták.",
                        "Le lien de vérification a peut-être expiré ou a déjà été utilisé."),
                defaultSocialProof(),
                defaultHighlights());
    }

    /** The shared eyebrow of both verify-email asides. */
    private static Translated<String> verificationEyebrow() {
        return Translations.of("Verification",
                "Bestätigung",
                "Подтверждение",
                "Verifica",
                "Verificatie",
                "Weryfikacja",
                "Підтвердження",
                "Verificación",
                "Ověření",
                "Verificare",
                "Megerősítés",
                "Vérification");
    }

    /**
     * A promise rather than a popularity figure.
     *
     * <p>This slot shipped "Loved by 50,000+ travellers" in all twelve languages, on every login, registration
     * and password screen — the highest-traffic placement of a number the company could not support: it began
     * trading in 2026. A fabricated volume claim is not optimism in EU consumer terms, it is a misleading
     * commercial practice, so it is replaced rather than softened.
     *
     * <p>What replaces it is something true today and independent of how many people have travelled: every
     * excursion is checked before it is listed. A claim a one-day-old company can make and a customer can hold
     * it to is worth more than a number it cannot.
     */
    private static Translated<String> defaultSocialProof() {
        return Translations.of("Every excursion tested before we list it",
                "Jeder Ausflug wird geprüft, bevor wir ihn anbieten",
                "Каждая экскурсия проверена, прежде чем попасть в каталог",
                "Ogni escursione è verificata prima di essere pubblicata",
                "Elke excursie is getest voordat we hem aanbieden",
                "Każda wycieczka sprawdzona, zanim trafi do oferty",
                "Кожна екскурсія перевірена, перш ніж потрапити до каталогу",
                "Cada excursión es verificada antes de publicarla",
                "Každý výlet prověříme, než ho nabídneme",
                "Fiecare excursie este verificată înainte de a fi listată",
                "Minden kirándulást ellenőrzünk, mielőtt meghirdetjük",
                "Chaque excursion est vérifiée avant d'être proposée");
    }

    /** The trust chips — shared by both auth pages. */
    private static List<Translated<String>> defaultHighlights() {
        return List.of(
                Translations.of("Trusted local guides", "Vertrauenswürdige lokale Guides", "Надёжные местные гиды",
                        "Guide locali di fiducia", "Vertrouwde lokale gidsen", "Zaufani lokalni przewodnicy",
                        "Надійні місцеві гіди", "Guías locales de confianza", "Důvěryhodní místní průvodci",
                        "Ghizi locali de încredere", "Megbízható helyi idegenvezetők", "Guides locaux de confiance"),
                Translations.of("Free cancellation", "Kostenlose Stornierung", "Бесплатная отмена",
                        "Cancellazione gratuita", "Gratis annuleren", "Bezpłatne anulowanie", "Безкоштовне скасування",
                        "Cancelación gratuita", "Zrušení zdarma", "Anulare gratuită", "Ingyenes lemondás",
                        "Annulation gratuite"),
                Translations.of("Best-price promise", "Bestpreis-Garantie", "Гарантия лучшей цены",
                        "Garanzia del miglior prezzo", "Beste-prijsgarantie", "Gwarancja najlepszej ceny",
                        "Гарантія найкращої ціни", "Garantía del mejor precio", "Záruka nejlepší ceny",
                        "Garanția celui mai bun preț", "Legjobb ár garancia", "Garantie du meilleur prix"),
                Translations.of("24/7 support", "Support rund um die Uhr", "Поддержка 24/7", "Assistenza 24/7",
                        "24/7 ondersteuning", "Wsparcie 24/7", "Підтримка 24/7", "Soporte 24/7", "Podpora 24/7",
                        "Asistență 24/7", "24/7 ügyfélszolgálat", "Assistance 24/7"),
                Translations.of("Instant confirmation", "Sofortige Bestätigung", "Мгновенное подтверждение",
                        "Conferma immediata", "Directe bevestiging", "Natychmiastowe potwierdzenie",
                        "Миттєве підтвердження", "Confirmación inmediata", "Okamžité potvrzení",
                        "Confirmare instantanee", "Azonnali visszaigazolás", "Confirmation instantanée"));
    }
}
