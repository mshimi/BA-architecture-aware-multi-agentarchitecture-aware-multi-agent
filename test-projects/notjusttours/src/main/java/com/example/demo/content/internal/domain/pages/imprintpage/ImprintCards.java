package com.example.demo.content.internal.domain.pages.imprintpage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The <strong>labels</strong> on the imprint's four fact cards — "Company", "Represented by", "Contact", "Register
 * &amp; VAT" and the row captions inside them. Stable {@link #key()} is {@code "imprintCards"}.
 *
 * <p>Labels only, deliberately: every <em>value</em> on those cards (the legal name, the address, the register court
 * and number, the VAT id) already lives on the {@code company} page and is printed across the footer, the terms and
 * the contact page. Duplicating it here would create a second place to update a statutory fact, and a second place to
 * forget. What is genuinely page-specific is the wording that labels it — and that is what an admin edits here.
 */
public record ImprintCards(String key, boolean visible, Translated<String> companyHeading,
        Translated<String> representedHeading, Translated<String> representativeNote, Translated<String> contactHeading,
        Translated<String> registerHeading, List<Translated<String>> rowLabels, Translated<String> vatNote,
        Translated<String> footnote) implements Section {

    /** The stable section key for the imprint cards. */
    public static final String KEY = "imprintCards";

    public ImprintCards {
        rowLabels = rowLabels == null ? List.of() : List.copyOf(rowLabels);
    }

    /**
     * The built-in default imprint cards — shown, carrying the labels the storefront shipped with. {@code rowLabels}
     * is the fixed five in render order: phone, email, hours, register court, register number, VAT id.
     */
    public static ImprintCards defaults() {
        return new ImprintCards(
                KEY,
                true,
                Translations.of("Company", "Unternehmen", "Компания", "Azienda", "Bedrijf", "Firma", "Компанія",
                        "Empresa", "Společnost", "Companie", "Cég", "Société"),
                Translations.of("Represented by", "Vertreten durch", "В лице", "Rappresentata da",
                        "Vertegenwoordigd door", "Reprezentowana przez", "В особі", "Representada por",
                        "Zastoupena", "Reprezentată de", "Képviseli", "Représentée par"),
                Translations.of("Managing director / authorised representative",
                        "Geschäftsführer / vertretungsberechtigte Person", "Директор / уполномоченный представитель",
                        "Amministratore / rappresentante autorizzato", "Directeur / bevoegd vertegenwoordiger",
                        "Dyrektor zarządzający / przedstawiciel", "Директор / уповноважений представник",
                        "Director gerente / representante autorizado", "Jednatel / oprávněný zástupce",
                        "Administrator / reprezentant autorizat", "Ügyvezető / meghatalmazott képviselő",
                        "Gérant / représentant autorisé"),
                Translations.of("Contact", "Kontakt", "Контакты", "Contatti", "Contact", "Kontakt", "Контакти",
                        "Contacto", "Kontakt", "Contact", "Kapcsolat", "Contact"),
                Translations.of("Register & VAT", "Register & USt-IdNr.", "Реестр и НДС", "Registro e P. IVA",
                        "Register & btw", "Rejestr i VAT", "Реєстр і ПДВ", "Registro e IVA", "Rejstřík a DIČ",
                        "Registru și TVA", "Cégjegyzék és adószám", "Registre et TVA"),
                List.of(
                        Translations.of("Phone", "Telefon", "Телефон", "Telefono", "Telefoon", "Telefon", "Телефон",
                                "Teléfono", "Telefon", "Telefon", "Telefon", "Téléphone"),
                        Translations.of("Email", "E-Mail", "Эл. почта", "Email", "E-mail", "E-mail", "Ел. пошта",
                                "Correo", "E-mail", "E-mail", "E-mail", "E-mail"),
                        Translations.of("Hours", "Zeiten", "Часы работы", "Orari", "Openingstijden", "Godziny",
                                "Години роботи", "Horario", "Otevírací doba", "Program", "Nyitvatartás", "Horaires"),
                        Translations.of("Register court", "Registergericht", "Регистрационный суд",
                                "Tribunale del registro", "Registerrechtbank", "Sąd rejestrowy", "Реєстраційний суд",
                                "Registro mercantil", "Rejstříkový soud", "Instanța de registru", "Cégbíróság",
                                "Tribunal d'enregistrement"),
                        Translations.of("Register number", "Registernummer", "Регистрационный номер",
                                "Numero di registro", "Registernummer", "Numer rejestrowy", "Реєстраційний номер",
                                "Número de registro", "Číslo v rejstříku", "Număr de înregistrare", "Cégjegyzékszám",
                                "Numéro d'enregistrement"),
                        Translations.of("VAT ID", "USt-IdNr.", "НДС", "P. IVA", "Btw-nummer", "NIP", "ПДВ", "NIF/IVA",
                                "DIČ", "Cod TVA", "Adószám", "N° de TVA")),
                Translations.englishOnly("(§ 27a UStG)"),
                Translations.englishOnly(
                        "See also our [terms & conditions](/terms) and [privacy policy](/privacy), or [get in touch](/contact)."));
    }
}
