package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code REVIEW_INVITATION} — sent when the operator records the trip as completed:
 * we hope it was good, and here is the door straight to the review form.
 *
 * <p>Deliberately short and warm: this is the one mail that arrives AFTER we have been paid, so it must read
 * as interest, not marketing. {@code {reviewLink}} lands on the review page for this very booking, which
 * opens the review lazily — no token, nothing to expire, the link works whenever they get around to it.
 * That is also why no urgency is written into the copy: a review never expires here.
 *
 * <p>Placeholders: {@code {displayName}}, {@code {reference}}, {@code {reviewLink}}.
 */
final class ReviewInvitationDefault {

    private ReviewInvitationDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "How was your trip, {displayName}?",
                        "Wie war deine Tour, {displayName}?",
                        "Как прошла ваша поездка, {displayName}?",
                        "Com'è andata la tua escursione, {displayName}?",
                        "Hoe was je trip, {displayName}?",
                        "Jak było na wycieczce, {displayName}?",
                        "Як пройшла ваша поїздка, {displayName}?",
                        "¿Qué tal tu excursión, {displayName}?",
                        "Jaký byl váš výlet, {displayName}?",
                        "Cum a fost excursia ta, {displayName}?",
                        "Milyen volt a kirándulás, {displayName}?",
                        "Comment était votre excursion, {displayName} ?"),
                of(
                        """
                        Hello {displayName},

                        We hope you had a wonderful time on your trip ({reference})!

                        We would love to hear how it went — your words help other travellers choose, and they
                        help us and our local teams get better. It only takes a minute:

                        {reviewLink}

                        Thank you for travelling with us — and hopefully until next time!
                        """,
                        """
                        Hallo {displayName},

                        wir hoffen, du hattest eine wunderbare Zeit auf deiner Tour ({reference})!

                        Wir würden sehr gern hören, wie es war — deine Bewertung hilft anderen Reisenden bei
                        der Wahl und uns und unseren Teams vor Ort, besser zu werden. Es dauert nur eine Minute:

                        {reviewLink}

                        Danke, dass du mit uns unterwegs warst — hoffentlich bis zum nächsten Mal!
                        """,
                        """
                        Здравствуйте, {displayName}!

                        Надеемся, поездка ({reference}) вам понравилась!

                        Нам будет очень приятно узнать, как всё прошло: ваш отзыв помогает другим
                        путешественникам с выбором, а нам и нашим командам на месте — становиться лучше.
                        Это займёт всего минуту:

                        {reviewLink}

                        Спасибо, что путешествуете с нами — и, надеемся, до новых встреч!
                        """,
                        """
                        Ciao {displayName},

                        speriamo che la tua escursione ({reference}) sia stata fantastica!

                        Ci piacerebbe molto sapere com'è andata: la tua recensione aiuta altri viaggiatori a
                        scegliere e aiuta noi e i nostri team locali a migliorare. Bastano un paio di minuti:

                        {reviewLink}

                        Grazie per aver viaggiato con noi — e speriamo alla prossima!
                        """,
                        """
                        Hallo {displayName},

                        we hopen dat je een geweldige tijd had tijdens je trip ({reference})!

                        We horen heel graag hoe het was — jouw review helpt andere reizigers bij het kiezen en
                        helpt ons en onze lokale teams om beter te worden. Het kost maar een minuutje:

                        {reviewLink}

                        Bedankt dat je met ons op pad ging — en hopelijk tot de volgende keer!
                        """,
                        """
                        Cześć {displayName},

                        mamy nadzieję, że wycieczka ({reference}) była udana!

                        Chętnie dowiemy się, jak było — Twoja opinia pomaga innym podróżnym w wyborze, a nam i
                        naszym lokalnym zespołom pozwala stawać się lepszymi. To zajmie tylko chwilę:

                        {reviewLink}

                        Dziękujemy, że podróżujesz z nami — i do zobaczenia następnym razem!
                        """,
                        """
                        Вітаємо, {displayName}!

                        Сподіваємося, ваша поїздка ({reference}) вам сподобалася!

                        Нам буде дуже приємно дізнатися, як усе минуло: ваш відгук допомагає іншим мандрівникам
                        із вибором, а нам і нашим командам на місці — ставати кращими. Це займе лише хвилину:

                        {reviewLink}

                        Дякуємо, що подорожуєте з нами — і, сподіваємось, до нових зустрічей!
                        """,
                        """
                        Hola {displayName}:

                        ¡Esperamos que hayas disfrutado muchísimo de tu excursión ({reference})!

                        Nos encantaría saber qué tal fue: tu opinión ayuda a otros viajeros a elegir y nos
                        ayuda a nosotros y a nuestros equipos locales a mejorar. Solo te llevará un minuto:

                        {reviewLink}

                        Gracias por viajar con nosotros — ¡y esperamos verte pronto!
                        """,
                        """
                        Dobrý den, {displayName},

                        doufáme, že jste si výlet ({reference}) skvěle užili!

                        Rádi bychom věděli, jaké to bylo — vaše recenze pomáhá ostatním cestovatelům s výběrem
                        a nám a našim místním týmům pomáhá se zlepšovat. Zabere to jen minutku:

                        {reviewLink}

                        Děkujeme, že cestujete s námi — a snad zase příště!
                        """,
                        """
                        Bună, {displayName},

                        sperăm că te-ai simțit minunat în excursia ta ({reference})!

                        Ne-ar plăcea mult să aflăm cum a fost — recenzia ta îi ajută pe alți călători să
                        aleagă și ne ajută pe noi și echipele noastre locale să devenim mai buni. Durează doar
                        un minut:

                        {reviewLink}

                        Îți mulțumim că ai călătorit cu noi — și sperăm să ne revedem!
                        """,
                        """
                        Szia {displayName},

                        reméljük, remekül érezted magad a kiránduláson ({reference})!

                        Nagyon örülnénk, ha megosztanád, milyen volt — az értékelésed segít más utazóknak a
                        választásban, nekünk és a helyi csapatainknak pedig abban, hogy jobbak legyünk.
                        Csak egy percet vesz igénybe:

                        {reviewLink}

                        Köszönjük, hogy velünk utaztál — és reméljük, találkozunk legközelebb is!
                        """,
                        """
                        Bonjour {displayName},

                        nous espérons que vous avez passé un merveilleux moment lors de votre excursion
                        ({reference}) !

                        Nous serions ravis de savoir comment cela s'est passé — votre avis aide d'autres
                        voyageurs à choisir, et il nous aide, nous et nos équipes locales, à nous améliorer.
                        Cela ne prend qu'une minute :

                        {reviewLink}

                        Merci d'avoir voyagé avec nous — et à bientôt, nous l'espérons !
                        """));
    }
}
