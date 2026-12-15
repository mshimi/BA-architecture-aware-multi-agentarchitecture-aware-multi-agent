package com.example.demo.content.internal.domain.pages.privacypage;

import java.util.HashMap;
import java.util.Map;

/** French privacy copy. Keys and placeholder conventions are documented on {@link PrivacyCopyDe}. */
final class PrivacyCopyFr {

    private PrivacyCopyFr() {}

    static Map<String, String> copy() {
        Map<String, String> fr = new HashMap<>();

        fr.put("who-we-are.heading", "Qui nous sommes");
        fr.put("who-we-are.body", """
                {legalName}, exerçant sous le nom **{tradingName}**, est le responsable du traitement des données \
                personnelles décrites ici — c'est-à-dire que nous décidons pourquoi et comment elles sont utilisées. \
                Nous sommes un entrepreneur individuel établi en Allemagne, non une société ; les informations \
                légales complètes, y compris l'adresse postale pour la correspondance formelle, sont publiées dans \
                les [mentions légales](/imprint).

                Demandes relatives aux données : [{privacyEmail}](mailto:{privacyEmail})

                Comme nous sommes établis en Allemagne, tout ce qui est décrit ici relève du Règlement général de \
                l'UE sur la protection des données (RGPD) et de la loi fédérale allemande sur la protection des \
                données (BDSG) — d'où que vous réserviez dans le monde et où que vous voyagiez.

                Nous sommes très en dessous de la taille à partir de laquelle le droit allemand impose un délégué à \
                la protection des données, de sorte qu'une demande arrive à l'adresse ci-dessus et reçoit une réponse \
                du propriétaire.

                Cette politique couvre ce site, le parcours de réservation et l'assistance autour de votre voyage. \
                Elle ne couvre pas les sites tiers vers lesquels nous renvoyons, qui ont leurs propres politiques.""");

        fr.put("what-we-collect.heading", "Ce que nous collectons");
        fr.put("what-we-collect.body", """
                Uniquement ce qu'il nous faut pour vous vendre un voyage et vous y amener. Concrètement :

                - **Votre compte** — votre adresse e-mail, vos nom et prénom, vos numéros de téléphone et WhatsApp, \
                votre nationalité et votre date de naissance, votre langue et votre devise, vos favoris enregistrés, \
                les niveaux d'activité et les éventuelles notes d'ordre alimentaire ou d'accessibilité que vous \
                choisissez de conserver, ainsi que la trace de votre accord ou non au marketing. Votre mot de passe \
                est conservé sous forme d'empreinte à sens unique et n'est jamais lisible, pas même par nous.
                - **Votre réservation** — qui voyage, l'adresse de votre hôtel ou de prise en charge, votre numéro de \
                vol, et les réponses aux questions posées par l'expérience elle-même. **Cette dernière partie varie \
                selon l'expérience.** Lorsqu'un site, un poste frontière ou une compagnie aérienne l'exige, le \
                formulaire peut demander les données d'une pièce d'identité, et celles-ci figurent en entier sur le \
                bon que vous téléchargez : la personne qui le contrôle doit pouvoir les lire.
                - **Paiement** — traité par Stripe. Nous recevons le résultat, le montant, le réseau de la carte et \
                les quatre derniers chiffres. **Nous ne voyons ni ne conservons jamais votre numéro de carte \
                complet.**
                - **Assistance** — les messages que vous nous envoyez et tout **fichier ou photo** que vous joignez.
                - **Avis** — ce que vous écrivez et la note que vous donnez. Votre nom n'apparaît que si vous l'avez \
                demandé au moment de l'envoi, et alors uniquement sous forme de prénom suivi d'une initiale ; sinon \
                l'avis est anonyme. Nous ne publions pas votre pays.
                - **L'usage du site** — quelles expériences ont été consultées, depuis quel type d'appareil, dans \
                quelle langue, depuis quel pays, et si la visite était authentifiée. **Nous ne conservons pas votre \
                adresse IP.** Elle sert sur le moment à limiter les tentatives de connexion et figure dans les \
                journaux de serveur, de courte durée, de notre hébergeur.""");
        fr.put("what-we-collect.callout.title", "Informations de santé, alimentaires et d'accessibilité");
        fr.put("what-we-collect.callout.body", """
                Tout ce que vous nous dites d'une condition médicale, d'un besoin de mobilité ou d'une exigence \
                alimentaire relève des catégories particulières de données, et nous le traitons comme tel. Nous ne \
                l'utilisons **que** pour rendre votre voyage sûr et adapté, et nous ne transmettons au prestataire \
                qui réalise l'expérience que ce qu'il lui faut savoir pour y parvenir.

                Une note que vous enregistrez sur votre profil y reste sous votre contrôle jusqu'à ce que vous la \
                modifiiez ou la supprimiez. Nous ne la copions nulle part et elle disparaît avec votre compte.""");

        fr.put("why-we-use-it.heading", "Pourquoi nous les utilisons, et sur quelle base légale");
        fr.put("why-we-use-it.body", """
                - **Pour exécuter votre réservation** — la confirmer, produire votre bon, transmettre les détails à \
                votre guide ou à votre chauffeur, et vous accompagner avant et pendant le voyage. Base : exécution du \
                contrat conclu avec vous.
                - **Pour encaisser le paiement et prévenir la fraude.** Base : le contrat, et notre intérêt légitime \
                à nous protéger des transactions frauduleuses.
                - **Pour tenir les registres légaux, fiscaux et comptables.** Base : nos obligations légales.
                - **Pour savoir quelles expériences les gens recherchent** — lesquelles sont consultées, depuis quel \
                appareil et quel pays. Cela tourne sur nos propres serveurs, ne stocke rien sur votre appareil et \
                n'alimente aucun profil vous concernant. Base : notre intérêt légitime à savoir quoi proposer.
                - **Pour mesurer le fonctionnement du site, avec Google Analytics.** Celui-ci stocke bien des cookies \
                sur votre appareil, il ne se déclenche donc **qu'après votre accord** — et rien n'est demandé à \
                Google avant cela. Base : votre consentement.
                - **Pour vous envoyer des communications commerciales**, si vous y consentez. Base : votre \
                consentement. Nous enregistrons quand vous l'avez donné et par quel geste, et vous pouvez le retirer \
                à tout moment dans votre [profil](/profile). Le retrait ne défait pas ce qui a été envoyé avant.
                - **Pour répondre à un besoin de santé, alimentaire ou d'accessibilité.** Base : votre consentement \
                explicite, donné au moment où vous nous en informez.

                Nous ne vendons pas vos données personnelles et nous ne prenons à votre sujet aucune décision \
                automatisée produisant des effets juridiques.""");

        fr.put("sharing.heading", "Avec qui nous les partageons");
        fr.put("sharing.body", """
                Le moins possible, avec le moins de destinataires possible. Voici la liste complète.

                - **Le prestataire qui réalise votre expérience** — le guide, l'exploitant du bateau ou le chauffeur \
                reçoit les noms des voyageurs, votre nombre, les détails de la prise en charge et tout besoin utile \
                à la sécurité. Rien sur votre paiement, et rien d'autre.
                - **Stripe** encaisse le paiement et traite les éventuels remboursements.
                - **Google Cloud** héberge ce site, sa base de données et les fichiers stockés, dans la région \
                `europe-west1` en Belgique.
                - **Google Analytics** reçoit des données d'usage du site — et seulement après que vous avez accepté \
                les cookies de mesure.
                - **Hostinger** achemine nos e-mails : un message que nous vous envoyons passe donc par leurs \
                serveurs.
                - **Les autorités**, lorsque la loi l'exige, ou pour constater ou défendre un droit en justice.
                - **Un acquéreur**, si l'activité venait à être cédée ou réorganisée, avec les mêmes garanties.

                Toutes ces parties traitent vos données sur nos instructions dans le cadre d'un accord de \
                sous-traitance — à l'exception des autorités, et du prestataire qui réalise le voyage, responsable \
                pour son propre compte de ce qu'il fait sur place.""");

        fr.put("transfers.heading", "Transferts hors de l'EEE");
        fr.put("transfers.body", """
                Vos données sont conservées dans l'Espace économique européen : la base de données, les fichiers \
                stockés et les sauvegardes se trouvent tous dans la région `europe-west1` de Google Cloud.

                Deux choses en sortent.

                - **Ce dont votre prestataire à destination a besoin.** Un voyage ne peut avoir lieu si ceux qui le \
                réalisent ignorent qui arrive : les noms des voyageurs, les détails de la prise en charge et tout ce \
                qui touche à la sécurité partent donc vers le prestataire à destination — aujourd'hui l'Égypte, pour \
                laquelle il n'existe pas de décision d'adéquation de l'UE. Nous transmettons le minimum qu'exige le \
                voyage, pour ce seul voyage, et nous mettons en place les clauses contractuelles types de la \
                Commission européenne avec nos prestataires comme base durable de ces transferts.
                - **Ce dont nos sous-traitants ont besoin.** Google est certifiée au titre de l'EU-US Data Privacy \
                Framework, de sorte que les transferts vers elle reposent sur la décision d'adéquation de la \
                Commission pour les États-Unis. Pour tout sous-traitant non couvert par une décision d'adéquation, \
                nous recourons aux clauses contractuelles types assorties de mesures techniques et organisationnelles \
                appropriées.

                Les pays hors EEE peuvent ne pas protéger les données au niveau fixé par le droit de l'UE, et dans \
                certains les autorités disposent de droits d'accès plus larges. Vous pouvez à tout moment nous \
                demander quelles garanties s'appliquent à un transfert précis.""");

        fr.put("cookies.heading", "Cookies");
        fr.put("cookies.body", """
                Nous réduisons les cookies au minimum, et il n'en existe que deux sortes.

                - **Essentiels** — le fait que vous soyez connecté, le contenu de votre panier, le jeton qui empêche \
                l'envoi d'un formulaire depuis ailleurs, ainsi que la langue et la devise que vous avez choisies. \
                Sans eux il n'y a pas de réservation : il n'y a donc pas de choix à vous offrir.
                - **De mesure** — Google Analytics, pour voir quelles pages aident et lesquelles gênent. Déposés \
                **uniquement** si vous l'acceptez, et jamais avant.

                **Il n'y a aucun cookie publicitaire et nous ne mesurons aucune campagne marketing.** Vous pouvez \
                changer votre réponse à tout moment depuis le lien de réglages des cookies en pied de page ; si vous \
                retirez le consentement à la mesure, nous demandons au tag de s'arrêter et supprimons les cookies \
                qu'il avait écrits.

                La [politique de cookies](/cookies) énumère chaque cookie par son nom, son rôle et sa durée.""");

        fr.put("retention.heading", "Combien de temps nous les conservons");
        fr.put("retention.body", """
                - **Les enregistrements de réservation, de paiement et de facturation** — pendant la durée exigée par \
                le droit fiscal et commercial allemand, qui va jusqu'à dix ans à compter de la fin de l'année à \
                laquelle la pièce se rapporte. Nous ne pouvons pas les supprimer plus tôt, même à votre demande.
                - **Votre compte** — tant qu'il existe. Demandez-nous de le fermer et nous supprimons ou anonymisons \
                tout ce que nous ne sommes pas tenus de conserver.
                - **Les échanges avec l'assistance et leurs pièces jointes** — après la clôture d'un dossier, afin de \
                garder le contexte si vous y revenez.
                - **Les notes de santé, alimentaires et d'accessibilité de votre profil** — à vous de les modifier ou \
                de les effacer quand vous le souhaitez ; elles disparaissent avec votre compte.
                - **Le consentement marketing** — la trace du consentement et de son éventuel retrait est conservée \
                même après le retrait, car prouver que vous avez été désinscrit à temps suppose la date de la \
                désinscription.
                - **Les données d'usage du site** — conservées pour suivre les tendances dans le temps.

                Lorsqu'une durée de conservation s'achève, nous supprimons les données ou les anonymisons \
                irréversiblement.""");

        fr.put("your-rights.heading", "Vos droits");
        fr.put("your-rights.body", """
                Vous avez le droit :

                - d'**accéder** aux données personnelles que nous détenons sur vous et d'en recevoir une copie ;
                - de faire **rectifier** ce qui est inexact ou incomplet — vous pouvez en modifier une grande part \
                vous-même dans votre [profil](/profile) ;
                - de faire **effacer** vos données, sauf lorsque la loi nous impose de les conserver (voir plus \
                haut, combien de temps nous les conservons) ;
                - de faire **limiter** le traitement ou de vous y **opposer**, y compris pour tout ce que nous \
                fondons sur un intérêt légitime ;
                - de **porter** vos données vers un autre prestataire dans un format lisible par machine ;
                - de **retirer votre consentement** à tout moment, sans effet sur ce qui a été fait auparavant.

                Si vous estimez que nous avons mal traité vos données, dites-le-nous d'abord afin que nous puissions \
                y remédier. Vous avez également le droit d'introduire une réclamation auprès d'une autorité de \
                contrôle — celle de votre lieu de résidence, ou celle compétente pour nous : la **Landesbeauftragte \
                für Datenschutz und Informationsfreiheit Nordrhein-Westfalen (LDI NRW)**.""");
        fr.put("your-rights.callout.title", "Exercer vos droits");
        fr.put("your-rights.callout.body", """
                Écrivez à [{privacyEmail}](mailto:{privacyEmail}). Nous répondons sous **un mois** et cela ne vous \
                coûte rien. Nous pourrons d'abord vous demander de confirmer votre identité, afin que personne \
                d'autre ne puisse réclamer vos données.""");

        fr.put("security.heading", "Comment nous les protégeons");
        fr.put("security.body", """
                Le trafic vers et depuis ce site est chiffré. Les mots de passe sont conservés sous forme \
                d'empreintes à sens unique et ne sont jamais lisibles. Les données de carte n'atteignent pas nos \
                serveurs : elles vont de votre navigateur à Stripe. L'accès administratif aux données personnelles \
                exige un compte distinct doté de ses propres autorisations, et ce que ce compte peut voir se limite à \
                ce que le travail requiert.

                Aucun système n'est parfaitement sûr. Si une violation devait mettre vos droits en péril, nous la \
                signalerons à l'autorité de contrôle dans les 72 heures et vous en informerons directement sans \
                délai injustifié.""");

        fr.put("children.heading", "Enfants");
        fr.put("children.body", """
                Nous vendons à des adultes. Les enfants voyagent souvent avec nous, mais leurs données nous sont \
                toujours communiquées par l'adulte qui réserve, et nous ne collectons pas sciemment de données \
                directement auprès d'un enfant. Si vous pensez qu'un enfant nous a transmis des données, \
                contactez-nous et nous les supprimerons.""");

        fr.put("changes.heading", "Modifications de cette politique");
        fr.put("changes.body", """
                Nous mettons cette politique à jour lorsque nos services ou la loi évoluent. La date en haut indique \
                la dernière révision, et nous vous préviendrons directement si un changement affecte sensiblement \
                l'usage que nous faisons de vos données.""");

        fr.put("contact.heading", "Nous écrire au sujet des données");
        fr.put("contact.body", """
                Écrivez à [{privacyEmail}](mailto:{privacyEmail}) pour tout ce qui concerne cette page, ou à \
                [{email}](mailto:{email}) pour le reste. Les deux arrivent au même endroit.

                Notre dénomination et l'adresse postale pour la correspondance formelle figurent dans les \
                [mentions légales](/imprint).

                Vous pouvez aussi utiliser la [page de contact](/contact) ou lire nos \
                [conditions générales](/terms) et notre [politique de cookies](/cookies).""");

        return Map.copyOf(fr);
    }
}
