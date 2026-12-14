# MotorSim — simulateur de moteurs et de transmissions (Android)

MotorSim est une application Android hors ligne qui simule **le moteur, l'embrayage, la boîte de vitesses et le son** de voitures réelles. Ce n'est pas un jeu de conduite : il n'y a ni route, ni décor, ni circuit. L'écran montre le combiné d'instruments de la voiture, ses pédales, son levier ou ses palettes, le démarrage et le frein de stationnement.

- Plein écran, paysage, fond sombre, aucune publicité, aucun abonnement, aucune progression ni déblocage.
- Multitouch : on peut appuyer sur les trois pédales et manier le levier en même temps.
- Aucune dépendance externe : Kotlin et SDK Android uniquement. Rendu sur `Canvas`, audio via `AudioTrack` en mode faible latence.

> **À lire avant tout : ce qui est réel et ce qui ne l'est pas**
>
> - **Les sons sont tous synthétisés.** Aucun enregistrement de voiture réelle n'est livré : je n'ai pas trouvé d'enregistrements dont la licence autorise la redistribution dans une application. Le moteur audio *calcule* le son (impulsions d'échappement aux angles d'allumage réels, résonances de lignes, admission, turbo, cliquetis diesel…). Il peut aussi lire de vrais enregistrements si vous en ajoutez (voir « Ajouter des enregistrements »).
> - **Les combinés ne sont pas des copies exactes.** Chaque véhicule a un combiné dédié, dessiné d'après une photo de référence quand il y en avait une, sinon d'après la description courante du modèle, sans relevé cote par cote. Le tableau « véhicule par véhicule » indique la source et les hypothèses de chacun. Aucun logo de marque n'est reproduit.
> - **Les rapports de boîte et de pont sont souvent estimés** quand je n'ai pas trouvé de source primaire. C'est indiqué dans le champ `sources` de chaque fichier `vehicle.json`.
> - **L'application n'a jamais été lancée sur un téléphone réel ni sur un émulateur** (pas d'accélération matérielle disponible dans l'environnement de développement). Ce qui a été vérifié : la compilation de l'APK, des tests JVM de la physique et de l'audio, et des captures d'écran rendues sur la JVM (Robolectric). La latence audio, la fluidité à 60 i/s, le multitouch et les vibrations n'ont **pas** été testés sur appareil.

## Installer

- **APK prêt à installer** : `dist/MotorSim-0.6.0.apk` (signé avec une clé de débogage : Android demandera d'autoriser l'installation depuis une source inconnue). Android 8.0 (API 26) minimum.
- **Compilé par GitHub Actions** : le workflow `.github/workflows/motorsim-apk.yml` lance les tests puis produit l'APK à chaque push qui touche `motorsim/`. L'APK est dans l'onglet *Actions* → l'exécution → *Artifacts* → `motorsim-apk`.

## Compiler soi-même

Prérequis : JDK 17 et le SDK Android (plate-forme 34, build-tools 34.0.0).

```bash
cd motorsim
echo "sdk.dir=/chemin/vers/android-sdk" > local.properties   # ou variable ANDROID_HOME
./gradlew assembleRelease          # → app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest        # tests physique + audio + captures d'écran
```

Les tests écrivent :
- `app/build/sim-wav/*.wav` : démonstrations audio rendues par le vrai moteur de l'application (Golf TDI, 208, Huracán, Aventador) ;
- `app/build/sim-wav/catalog_performance.txt` : 0-100 km/h et vitesse atteinte pour tout le catalogue ;
- `app/build/screenshots/*.png` : captures de l'interface.

## Utilisation

| Élément | Geste |
|---|---|
| Pédales | Glisser le doigt verticalement sur la pédale : course progressive de 0 à 100 %. Chaque pédale suit son propre doigt (multitouch). |
| Levier en H | Faire glisser le pommeau dans la grille. Le levier ne passe que par les couloirs réels ; sans débrayer, la vitesse craque et le levier est repoussé. La marche arrière demande la manœuvre du modèle (bague à soulever, levier à enfoncer). |
| Palettes (boîtes robotisées / double embrayage) | Palette droite : monter ; gauche : descendre ; les deux ensemble : point mort. |
| Console | P / R / N / A-M (mode manuel) / MODE (modes de conduite réels du modèle) ; « + / − » pour les boîtes automatiques sans palettes. |
| Clé | Un appui : contact (autotest des témoins, montée de l'éclairage). Appui maintenu : démarreur. Appui moteur tournant : coupure. Sur les diesels, attendre l'extinction du témoin de préchauffage. |
| Bouton START | Selon le modèle : pied sur le frein et/ou embrayage enfoncé, puis appui. Sur la Huracán, le bouton est sous un clapet rouge à relever. |
| Frein de stationnement | Levier, tirette, pédale au pied ou bouton électrique selon le modèle (béquille pour le Solex). |
| VéloSoleX | Maintenir le pédalier pour lancer le moteur, glisser le levier de galet vers le haut pour l'abaisser sur le pneu ; leviers de frein et de gaz au guidon ; l'embrayage centrifuge est automatique. |
| Haut de l'écran | Retour au menu, feux (éclairage de nuit du combiné), son intérieur/échappement, vibrations activées ou non. |

Le moteur peut caler (lâcher d'embrayage, rapport trop long, régime trop bas), démarrer « à la poussette » avec une boîte manuelle, freiner sur le frein moteur, rebondir sur le rupteur, etc.

## Catalogue

| Catégorie | Modèle | Moteur | Puissance / couple | Transmission | Combiné |
|---|---|---|---|---|---|
| Atmosphérique | Alfa Romeo 156 GTA | V6 3.2 24 soupapes « Busso » (932A000) | 250 ch / 300 N·m | Manuelle 6 rapports | Dédié |
| Atmosphérique | BMW M5 (E60) | V10 5.0 atmosphérique 90° (S85B50) | 507 ch / 520 N·m | SMG III robotisée 7 rapports (Drivelogic) | Dédié |
| Atmosphérique | Dodge Viper GTS | V10 8.0 atmosphérique à soupapes en tête (Viper V10 Gen II) | 456 ch / 664 N·m | Manuelle 6 rapports (T56) | Dédié |
| Atmosphérique | Ferrari 458 Speciale | V8 4.5 atmosphérique, vilebrequin plat (F136 FL) | 605 ch / 540 N·m | Double embrayage Getrag 7 rapports | Dédié |
| Atmosphérique | Ferrari 812 Superfast | V12 6.5 atmosphérique 65° (F140 GA) | 800 ch / 718 N·m | Double embrayage 7 rapports | Dédié |
| Atmosphérique | Ferrari Testarossa | Douze cylindres à plat 4.9 (V12 à 180°) (F113A) | 390 ch / 490 N·m | Manuelle 5 rapports à grille (dogleg) | Dédié |
| Atmosphérique | Ford Mustang GT (S550) | V8 5.0 atmosphérique « Coyote » (Coyote Gen 3) | 460 ch / 569 N·m | Manuelle 6 rapports (Getrag MT82) | Dédié |
| Atmosphérique | Honda Civic Type R (EP3) | Quatre cylindres 2.0 i-VTEC (K20A2) | 200 ch / 196 N·m | Manuelle 6 rapports | Dédié |
| Atmosphérique | Honda S2000 (AP1) | Quatre cylindres 2.0 VTEC (F20C) | 240 ch / 208 N·m | Manuelle 6 rapports | Dédié |
| Atmosphérique | Lamborghini Aventador LP 780-4 Ultimae | V12 6.5 atmosphérique (L539) | 780 ch / 720 N·m | ISR (Independent Shifting Rods) robotisée 7 rapports | Dédié |
| Atmosphérique | Lamborghini Huracán Performante | V10 5.2 atmosphérique (DGF/CSJ (V10 FSI+MPI)) | 640 ch / 600 N·m | LDF (Lamborghini Doppia Frizione) 7 rapports | Dédié |
| Atmosphérique | Lexus LFA | V10 4.8 atmosphérique 72° (1LR-GUE) | 560 ch / 480 N·m | ASG robotisée 6 rapports (simple embrayage) | Dédié |
| Atmosphérique | Mercedes-Benz C 63 AMG (W204) | V8 6.2 atmosphérique, vilebrequin croisé (M156) | 457 ch / 600 N·m | Automatique 7 rapports à convertisseur (7G-TRONIC) | Dédié |
| Atmosphérique | Nissan 350Z | V6 3.5 atmosphérique 60° (VQ35DE) | 280 ch / 363 N·m | Manuelle 6 rapports (FS6R31A) | Dédié |
| Atmosphérique | Porsche 911 GT3 RS (992) | Six cylindres à plat 4.0 atmosphérique (MA2.75) | 525 ch / 465 N·m | PDK 7 rapports | Dédié |
| Atmosphérique | Porsche Carrera GT | V10 5.7 atmosphérique 68° (M80/01) | 612 ch / 590 N·m | Manuelle 6 rapports (G96/96) | Dédié |
| Atmosphérique | Renault Clio III RS | Quatre cylindres 2.0 16V atmosphérique (F4R 830) | 197 ch / 215 N·m | Manuelle 6 rapports (TL4) | Dédié |
| Turbo | Audi RS 3 (8V) | Cinq cylindres 2.5 TFSI (DAZA) | 400 ch / 480 N·m | S tronic 7 rapports (DQ500) | Dédié |
| Turbo | Bugatti Chiron | W16 8.0 quadri-turbo séquentiel (W16) | 1500 ch / 1600 N·m | DSG 7 rapports (Ricardo) | Dédié |
| Turbo | Ferrari F40 | V8 2.9 biturbo, vilebrequin plat (F120A) | 478 ch / 577 N·m | Manuelle 5 rapports à grille (dogleg) | Dédié |
| Turbo | Lancia Delta HF Integrale Evoluzione II | Quatre cylindres 2.0 16V turbo (831E5.000) | 215 ch / 314 N·m | Manuelle 5 rapports | Dédié |
| Turbo | Nissan Skyline GT-R (R34) | Six cylindres en ligne 2.6 biturbo (RB26DETT) | 280 ch / 392 N·m | Manuelle 6 rapports (Getrag 233) | Dédié |
| Turbo | Porsche 911 Turbo S (992) | Six cylindres à plat 3.8 biturbo VTG (MDH.NA) | 650 ch / 800 N·m | PDK 8 rapports | Dédié |
| Turbo | Renault Mégane III RS | Quatre cylindres 2.0 turbo (F4Rt 874) | 265 ch / 360 N·m | Manuelle 6 rapports (PK4) | Dédié |
| Turbo | Subaru Impreza WRX STI (GD) | Quatre cylindres à plat 2.5 turbo (EJ257) | 280 ch / 392 N·m | Manuelle 6 rapports (TY856) | Dédié |
| Turbo | Toyota Supra (A80) Turbo | Six cylindres en ligne 3.0 biturbo séquentiel (2JZ-GTE) | 330 ch / 451 N·m | Manuelle 6 rapports (Getrag V160) | Dédié |
| Quotidien / architecture particulière | BMW 330d (E46) | Six cylindres en ligne 3.0 diesel (M57D30 (306D2)) | 204 ch / 410 N·m | Manuelle 6 rapports (GS6-37DZ) | Dédié |
| Quotidien / architecture particulière | Citroën 2CV 6 | Bicylindre à plat refroidi par air (M28) | 29 ch / 39 N·m | Manuelle 4 rapports, levier au tableau de bord | Dédié |
| Quotidien / architecture particulière | Fiat 500 | Quatre cylindres 1.2 8 soupapes FIRE (169A4000) | 69 ch / 102 N·m | Manuelle 5 rapports (C514) | Dédié |
| Quotidien / architecture particulière | Mazda RX-8 | Moteur rotatif Wankel bi-rotor 1.3 (13B-MSP Renesis) | 231 ch / 211 N·m | Manuelle 6 rapports | Dédié |
| Quotidien / architecture particulière | Peugeot 208 | 1.2 PureTech 110 trois cylindres turbo (EB2DTS (HN05)) | 110 ch / 205 N·m | Manuelle 6 rapports | Dédié |
| Quotidien / architecture particulière | Renault Clio III | Quatre cylindres 1.5 dCi common rail (K9K 766) | 86 ch / 200 N·m | Manuelle 5 rapports (JR5) | Dédié |
| Quotidien / architecture particulière | Smart Fortwo (451) | Trois cylindres 1.0 12V (3B21) | 71 ch / 92 N·m | Robotisée 5 rapports (Softouch), simple embrayage | Dédié |
| Quotidien / architecture particulière | Volkswagen Golf IV | 1.9 TDI Pumpe-Düse (ASZ) | 130 ch / 310 N·m | Manuelle 6 rapports (02M) | Dédié |
| Quotidien / architecture particulière | Volkswagen Golf IV R32 | VR6 3.2 24 soupapes (BFH) | 241 ch / 320 N·m | Manuelle 6 rapports (02M) | Dédié |
| Quotidien / architecture particulière | VéloSoleX 3800 | Monocylindre 49 cm³ deux-temps, refroidi par air (3800) | 1 ch / 1.9 N·m | Galet sur pneu avant, levier de débrayage (galet relevé) | Aucun (comme l'original) |

« Dédié » : combiné dessiné spécifiquement pour ce modèle (voir « Ce qui est vérifié, ce qui est supposé, véhicule par véhicule »).

## Animations V9 : recherches en ligne et comportement physique

Ce qui a changé dans la version 0.6.0. J'ai cherché sur internet des descriptions écrites des séquences de démarrage (dossiers de presse, manuels d'atelier, bulletins techniques, forums de propriétaires). **Je ne peux pas regarder de vidéos** : je n'ai retenu que des textes, et ils sont rares. Quand rien n'était trouvé, je n'ai pas inventé de séquence « signature » : le combiné garde un allumage sobre (rétroéclairage, autotest des voyants).

### Séquences appuyées sur une source

| Véhicule | Ce qui est animé | Source et degré de confiance |
|---|---|---|
| Lexus LFA | Au contact, le tachymètre numérique s'allume et l'indicateur de rapport clignote, avec la couronne du compte-tours éteinte. Quand on actionne les palettes, les index s'allument un par un de 0 à 10 et l'aiguille s'illumine. L'ancien coulissement de la bague et le balayage d'aiguille, qui étaient inventés, sont supprimés. | [Dossier de presse Lexus LFA (2009)](https://prensa.lexusauto.es/wp-content/uploads/2009/10/Dossier%20Lexus_LFA%20ingles.pdf) : séquence décrite en toutes lettres. **Durées estimées.** Choix de l'appli, non documenté : si on démarre sans toucher aux palettes, l'éveil se fait 0,8 s après la mise en route. |
| Mercedes C63 AMG (W204) | Recalage des moteurs pas-à-pas : à la mise du contact puis à la coupure, les aiguilles passent quelques degrés sous le zéro, contre la butée, puis reviennent. | Témoignages de propriétaires ([mbworld.org](https://mbworld.org/forums/c63-amg-w204/848224-c63-speedometer-needole-noise-when-turning-off-car.html), [W204](https://mbworld.org/forums/c-class-w204/241307-somwthing-i-found-about-speed-needle-today.html)). Source de forum, **amplitude (4°) estimée**. |
| Ferrari 458 Speciale | Le voyant moteur reste allumé environ 25 s après le démarrage. | Propriétaires sur [FerrariChat](https://www.ferrarichat.com/forum/posts/150217075) (« reste 20–30 s sur toutes les 458 »). Source de forum. |
| BMW M5 (E60) | Aiguilles sur moteurs pas-à-pas ; contrôle avant départ : les principaux voyants s'allument brièvement au contact. **Pas de balayage**, aucune source n'en décrit. | [Manuel d'atelier BMW E60 M5, combiné](https://workshop-manuals.com/bmw/5_series_e60/m5_s85_sal/6_si_techniques/62__instruments/3_sbt__instrument_cluster_e60_e61_e63_e64_e70/). |
| Peugeot 208 (2012) | Balayage des aiguilles au contact (existait déjà). | Témoignages de propriétaires sur [forum-peugeot.com](https://www.forum-peugeot.com/Forum/threads/animation-compteurs-au-d%C3%A9marrage.26443/latest), qui indiquent que le balayage n'apparaît pas sur toutes les versions. |
| Porsche 911 (992) Turbo S / GT3 RS | Autotest du compte-tours analogique : montée en butée, court maintien, retour. | **Déduction, pas confirmation.** Un [bulletin Porsche](https://static.nhtsa.gov/odi/tsbs/2024/MC-11001074-0001.pdf) parle d'un « autotest habituel du combiné » avec les aiguilles, mais pour un autre modèle (Macan). Rien ne le confirme pour la 992. |

**Correction :** l'Audi RS 3 (8V, 2017–2020) a un virtual cockpit. J'avais d'abord ajouté un balayage en m'appuyant sur un [bulletin Audi](https://static.nhtsa.gov/odi/tsbs/2016/MC-10118352-9999.pdf) qui concerne les aiguilles **analogiques** de la S3. Ce bulletin ne s'applique pas à un écran : le balayage a été retiré. Défaut constaté au passage et corrigé : les graduations et l'aiguille virtuelles de la RS 3 et de la Mustang S550 numérique restaient visibles écran éteint. Elles sont maintenant des pixels de l'écran (mode `EMISSIVE`) : invisibles éteintes, sans relief ni ombre portée.

**Recherches restées sans résultat écrit exploitable :** Nissan 350Z, Mazda RX-8, Subaru Impreza STI (GD), Honda S2000, Bugatti Chiron, Ferrari 458 (balayage), Lamborghini Aventador et Huracán, Ford Mustang S550, Nissan Skyline R34 (un écran d'accueil « GT-R » est mentionné sans description). Pour ces modèles, aucune animation n'a été ajoutée sur la foi d'une supposition.

### Comportement physique, tous combinés (principes généraux, non mesurés)

- **Aiguilles à moteur pas-à-pas** (combinés électroniques récents) : profil trapézoïdal, avec une accélération et une vitesse bornées (3 200 °/s², 460 °/s) et un arrêt net sans rebond. Avant, c'était un ressort amorti identique pour toutes les voitures.
- **Galvanomètres à noyau d'air et compteurs à câble** (2CV, Fiat 500, F40, Testarossa, Delta, Supra Mk4, Viper) : ressort sous-amorti, donc léger dépassement. Le compteur à câble de la 2CV flotte un peu en roulant.
- **Chute de tension au démarreur** : l'éclairage baisse pendant le lancement. La baisse est forte avec des ampoules (≈ 35–40 %) et faible avec des LED régulées (≈ 10 %), puis l'éclairage remonte. Les valeurs sont estimées.
- **Voyants échelonnés** : la plupart s'éteignent à la fin de l'autotest. L'airbag reste allumé 2,5 s de plus. Le voyant moteur reste allumé tant que le moteur ne tourne pas, comme le prévoit le contrôle d'ampoule OBD. Le voyant de charge s'éteint 0,2 s après le démarrage, celui de pression d'huile 0,45 s après (montée en pression). Les durées sont estimées.

### Commandes

- **Levier** : le pommeau suit la main avec un peu d'inertie. Relâché au point mort, le ressort de rappel le recentre dans le plan 3-4 avec un léger dépassement latéral.
- **Clé** : rotation amortie. Relâchée en position DÉMARRAGE, elle revient d'un coup sec sur MARCHE sous l'effet du ressort.
- **Palettes** : la lame vient frapper sa butée avec un petit rebond, puis revient sous l'effet du ressort.
- **Pédales** : enfoncées sans retard. Relâchées, elles remontent et rebondissent légèrement sur la butée haute. Seul l'affichage est animé : la commande envoyée au moteur reste instantanée.
- **Frein à main à levier ou à tirette** : il monte cran par cran (crémaillère à 7 crans) et redescend d'un trait au desserrage.
- **Frein de parking électrique** : le serrage prend environ 1 s, le témoin clignote pendant la manœuvre et le texte affiche « Serrage… » puis « Desserrage… ». Ce comportement est courant mais ses durées sont supposées.
- **Défaut corrigé** : la poignée de la tirette de la 2CV et le boîtier du frein électrique étaient invisibles. Le dégradé était peint avec une couleur de base transparente.

### Vérification réellement effectuée (V9)

- Rendus Robolectric (moteur Skia natif) des séquences de démarrage des 32 combinés « photo » et des combinés LFA, Huracán et Aventador. J'ai examiné image par image la RS 3, la C63, la 992, la F40 et la LFA (éveil de 5,3 à 6,5 s).
- Pellicules d'animation des commandes, une image toutes les 50 ms (test `VisualTest.controlAnims`), examinées pour la Golf R32, la 2CV, la 458 et la M5.
- Vidéos de démarrage régénérées dans `docs/demarrages/`. Le scénario attend maintenant la fin de l'autotest avant de lancer le démarreur.
- **Toujours rien n'a été testé sur un téléphone.** La fluidité des ressorts (60 i/s, `postInvalidateOnAnimation`) n'a pas été mesurée sur appareil.

## Refonte V8 : tout le catalogue — combinés, commandes, catalogue

Ce qui a changé dans la version 0.5.0 :

- **Plus aucun combiné générique ni provisoire.** Les 31 véhicules qui en avaient un ont reçu un combiné dédié, dessiné par un nouveau moteur de rendu déclaratif (`ui/cluster/photo/`). Le VéloSoleX, qui n'a aucun instrument d'origine, montre la vue du guidon (phare, levier de décompresseur) au lieu d'un compteur inventé.
- **Rendu « photographique » des combinés** :
  - verre (reflet de fenêtre, croissant de lunette, bande de Fresnel), ombre de visière ;
  - fûts profonds vus en perspective plongeante, lunettes en tore (chrome, satiné, noir, peint) ;
  - aiguilles en relief avec ombre portée décalée selon leur hauteur, arête éclairée, contrepoids, moyeux bombés ou chromés ;
  - polices libres (OFL) choisies par style : DIN condensé, Michroma, Oswald, Saira…, totaliseurs à tambours, afficheurs LCD positifs/négatifs, matrices de points, TFT ;
  - matières de la visière (cuir surpiqué, feutre, aluminium brossé, plastique grainé), ombres de contact ;
  - **mode nuit** (bouton « Feux » dans le simulateur) : rétroéclairage transmissif ou éclairage par ampoules (F40, Testarossa, 2CV, Delta : seulement feux allumés), halo des chiffres.
- **Animations au contact.** Je n'ai trouvé de description fiable de la séquence d'allumage que pour quelques modèles. Par défaut, **aucun balayage d'aiguilles n'est inventé** : le contact déclenche l'autotest des témoins puis la montée progressive du rétroéclairage ; les jauges lentes (eau, essence, huile) montent avec leur inertie. Comportements documentés reproduits : zone rouge variable de la M5 E60 selon la température d'huile, compte-tours à 85 barres de la S2000 qui clignote au régime maxi, segments de passage de rapport de l'Audi RS 3, compteur 500 km/h de la Chiron dont les écrans s'épurent avec la vitesse, écran droit de la 458 Speciale réservé à la vitesse. La LFA garde son animation dédiée. *(V9 : séquences complétées et sourcées, voir « Animations V9 ».)*
- **Commandes propres à chaque véhicule** (`ui/ControlStyles.kt`) :
  - levier : pommeau (sphère aluminium tourné, cuir surpiqué, cuir et calotte aluminium, bakélite noire, bois), bague de marche arrière, schéma de grille gravé (rétroéclairé la nuit sur la BMW) ;
  - soufflet en cuir dont les plis se tassent du côté où penche le levier et se tendent de l'autre, coutures des quatre panneaux ; grille ouverte chromée des Ferrari F40 et Testarossa ; levier « parapluie » et soufflet en accordéon de la 2CV ; levier haut placé de la Civic EP3 ;
  - contact : clé dans le Neiman de colonne ou de planche, tête de clé du modèle (caoutchouc, repliable VW, maillechort ancien, télécommande), positions imprimées du constructeur (« STOP / MAR / AVV », « St / A / M / D », « 0 R 1 2 », « LOCK / ACC / ON / START »…), porte-clés qui oscille avec la rotation et les vibrations du moteur ;
  - démarrage : bouton chromé ou rouge (S2000), ENGINE START rouge sur la branche de volant carbone (Ferrari récentes), commande rotative de la 992, bouton aluminium de la Chiron, carte Renault Sport, télécommande en fente (M5) ;
  - pédales : aluminium percé (F40), petites pédales au plancher (2CV, Fiat 500), accélérateur « orgue » articulé au plancher (Porsche, BMW, Mercedes) ;
  - palettes : aluminium, carbone, noir ou magnésium, courtes au volant ou longues fixées à la colonne ;
  - frein de stationnement : levier à cliquet en cuir, tirette sous la planche (2CV), pédale au pied (C 63), électrique, béquille (Solex) ;
  - **VéloSoleX** : levier de galet sur le bloc moteur, frein et manette des gaz au guidon, démarrage en pédalant (appui maintenu), **embrayage centrifuge** automatique.
- **Catalogue façon configurateur** : grande photo en fondu enchaîné avec lent travelling, fiche typographiée (chiffres clés, transmission), **aperçu animé du combiné réel** qui « met le contact » à chaque sélection, bandeau de vignettes par famille. Les 36 véhicules ont maintenant une photo libre (Wikimedia Commons, crédits dans l'application et `CREDITS.md`).

### Ce qui est vérifié, ce qui est supposé, véhicule par véhicule

« Photo V6 » : combiné dessiné d'après la photo correspondante du dossier V6 (non incluse dans l'APK). « Connaissance générale » : aucune photo de référence n'était disponible, la disposition est celle couramment décrite pour le modèle et peut différer dans le détail. Aucun combiné n'est une reproduction cote par cote.

| Véhicule | Combiné : source et hypothèses | Commandes : source et hypothèses |
|---|---|---|
| Alfa Romeo 156 GTA | Dédié (photo V6 img021) | Pommeau sphérique aluminium, soufflet cuir, contact STOP/MAR/AVV ; tête de clé (hyp.) |
| Audi RS 3 (8V) | Dédié (connaissance générale, sans photo) | Bouton ENGINE START STOP sur console, palettes effet aluminium, pédalier inox à pastilles caoutchouc (hyp. de forme) |
| BMW 330d (E46) | Dédié (connaissance générale, sans photo) | Pommeau cuir à grille rétroéclairée, contact au tableau à droite de la colonne (0-R-1-2), accélérateur au plancher |
| BMW M5 (E60) | Dédié (photo V6 img014) — Hypothèse : pas de balayage d'aiguilles au contact (non trouvé dans les sources). | Clé-télécommande insérée dans la fente, bouton START/STOP, palettes SMG, accélérateur au plancher |
| Bugatti Chiron | Dédié (photo V6 img024) — Le macaron Bugatti n'est pas reproduit. | Bouton de démarrage aluminium sur la console centrale, grandes palettes aluminium (forme hyp.) |
| Citroën 2CV 6 | Dédié (photo V6 img033) | Levier « parapluie » sortant de la planche de bord peinte, soufflet caoutchouc, frein à main à tirette sous la planche ; pédales articulées au plancher (hyp.) |
| Dodge Viper GTS | Dédié (photo V6 img020) | Grand levier T56, soufflet cuir, contact LOCK/ACC/ON/START (pommeau hyp.) |
| Ferrari 458 Speciale | Dédié (connaissance générale, sans photo) | Bouton ENGINE START rouge au volant, longues palettes carbone fixées à la colonne |
| Ferrari 812 Superfast | Dédié (connaissance générale, sans photo) | Bouton ENGINE START rouge au volant, longues palettes carbone fixées à la colonne |
| Ferrari F40 | Dédié (photo V6 img027) — Le cheval cabré imprimé sur le cadran n'est pas reproduit (marque déposée). | Grille ouverte chromée, console feutrée, clé puis bouton de démarrage séparé, pédales aluminium percées (pommeau hyp.) |
| Ferrari Testarossa | Dédié (photo V6 img022) — Le cheval cabré n'est pas reproduit. | Grille ouverte chromée sur console cuir, pommeau boule noire (hyp.) |
| Fiat 500 | Dédié (photo V6 img031) | Fin levier au tunnel, boule noire, petit soufflet caoutchouc, tapis caoutchouc ; pédales au plancher (hyp.) |
| Ford Mustang GT (S550) | Dédié (connaissance générale, sans photo) | Bouton ENGINE START STOP sur la console centrale, pommeau cuir/alu (forme hyp.) |
| Honda Civic Type R (EP3) | Dédié (photo V6 img017) — Éclairage de nuit supposé par fond translucide. | Levier haut placé dans la planche de bord, pommeau sphérique aluminium |
| Honda S2000 (AP1) | Dédié (photo V6 img019) | Clé de contact puis bouton ENGINE START rouge à gauche de la colonne, pommeau sphérique |
| Lamborghini Aventador LP 780-4 Ultimae | Dédié (AventadorCluster, img005/008/010) — voir section V7 | Dédiées (V7) : cache rouge et bouton START en 3D, basculeur STRADA/SPORT/EGO/CORSA, palettes aluminium, pédales articulées au plancher (img006/img011) |
| Lamborghini Huracán Performante | Dédié (HuracanCluster, photos V6 img002/img003) — voir section V7 | Dédiées (V7) : cache rouge hexagonal et bouton START en 3D, palettes aluminium, pédales aluminium à bandes caoutchouc (img004) |
| Lancia Delta HF Integrale Evoluzione II | Dédié (photo V6 img028-029) — Les photos sont prises de loin : teintes et graduations exactes à confirmer. | Contact STOP/MAR/AVV ; pommeau cuir, console Alcantara (hyp.) |
| Lexus LFA | Dédié (LfaCluster, img012) — voir section V7 | Longues palettes fixées à la colonne (teinte hyp.), bouton rouge (emplacement hyp.) |
| Mazda RX-8 | Dédié (connaissance générale, sans photo) | Pommeau cuir à bague aluminium (hyp.), contact LOCK/ACC/ON/START |
| Mercedes-Benz C 63 AMG (W204) | Dédié (photo V6 img016) — Le logo AMG n'est pas reproduit. | Clé-télécommande tournée dans le tableau (0-1-2-3), frein de stationnement au pied, accélérateur au plancher |
| Nissan 350Z | Dédié (photo V6 img015) | Pommeau cuir à calotte aluminium (hyp.), contact LOCK/ACC/ON/START |
| Nissan Skyline GT-R (R34) | Dédié (connaissance générale, sans photo) — Disposition de la jauge de suralimentation à confirmer. | Pommeau cuir (hyp.), contact LOCK/ACC/ON/START |
| Peugeot 208 | Dédié (Peugeot208Cluster, i-Cockpit, de mémoire) | Dédiées, de mémoire : pommeau noir à jonc chromé, pédales caoutchouc, démarrage embrayage enfoncé |
| Porsche 911 GT3 RS (992) | Dédié (photo V6 img026) | Commande rotative de démarrage à gauche du volant, accélérateur articulé au plancher |
| Porsche 911 Turbo S (992) | Dédié (photo V6 img026) | Commande rotative de démarrage à gauche du volant, accélérateur articulé au plancher |
| Porsche Carrera GT | Dédié (connaissance générale, sans photo) — Disposition et graduations à confirmer. | Pommeau bois, console magnésium/aluminium, clé à gauche du volant, accélérateur au plancher |
| Renault Clio III | Dédié (photo V6 img018) | Contact St/A/M/D, pommeau noir, bague de marche arrière à soulever |
| Renault Clio III RS | Dédié (photo V6 img018) | Carte mains libres et bouton START, bague de marche arrière ; couleur des surpiqûres (hyp.) |
| Renault Mégane III RS | Dédié (photo V6 img025) | Carte mains libres et bouton START, bague de marche arrière ; couleur des surpiqûres (hyp.) |
| Smart Fortwo (451) | Dédié (photo V6 img034) | Contact dans la console centrale entre les sièges |
| Subaru Impreza WRX STI (GD) | Dédié (connaissance générale, sans photo) | Pédalier aluminium, contact LOCK/ACC/ON/START, pommeau (hyp.) |
| Toyota Supra (A80) Turbo | Dédié (photo V6 img023 trop lointaine : détails de mémoire) | Pommeau cuir (hyp.), contact LOCK/ACC/ON/START |
| VéloSoleX 3800 | Aucun instrument (comme l'original) : vue du guidon, phare, levier de décompresseur | Pas de clé ni de pédales automobiles : démarrage au pédalage, levier de galet, leviers au guidon, béquille |
| Volkswagen Golf IV R32 | Dédié (photo V6 img032) | Clé à lame repliable, pommeau cuir/aluminium, pédalier aluminium |
| Volkswagen Golf IV | Dédié (dérivé de la photo V6 img032 de la R32 ; fonds noirs et éclairage bleu du TDI de mémoire) | Clé à lame repliable, pommeau à grille gravée |

### Vérification réellement effectuée (V8)

- **Compilation** de l'APK et des tests à chaque étape.
- **Rendus Robolectric (Skia natif)** de chaque combiné : coupé, contact, lancement, ralenti, régime, nuit (`VisualTest.photoClusters`, planches `ph_<id>.png`) ; planche des commandes de chaque véhicule (`VisualTest.controlSheets`, `ctl_<id>.png`) ; écran complet du simulateur moteur tournant pour les 36 véhicules (`ScreenshotTest.catalog`) ; catalogue et transitions (`ScreenshotTest.menu`). Les captures sont regroupées dans `docs/captures/`.
- **Vidéos de mise en route** de chaque combiné, image par image à partir de ces rendus : `docs/demarrages/`.
- Ces rendus ont révélé et fait corriger : un plantage à l'ouverture du pédalier (ordre d'initialisation), un mode de fusion qui rendait les textures semi-transparentes dans les caches, des chevauchements de libellés.
- **Non vérifié** : aucun téléphone ni émulateur Android n'est disponible ici (pas d'accélération matérielle). La fluidité réelle, le rendu GPU, le multitouch et les vibrations n'ont pas été testés sur appareil. `BlurMaskFilter` (plis du soufflet) n'est pas accéléré avant Android 9 : les plis y seront plus nets.

## Refonte visuelle (V7) : ce qui est fait, ce qui ne l'est pas

> Section historique, conservée telle qu'écrite à l'époque. Les combinés génériques, le Solex et les commandes ont depuis été refaits : voir « Refonte V8 ».

Priorité donnée au photoréalisme des trois véhicules de tête : **Huracán Performante, Aventador Ultimae, Lexus LFA**. Les 33 autres véhicules gardent pour l'instant leur combiné (dédié ou provisoire) ; ils bénéficient seulement des nouvelles pédales, palettes et touches de console en relief.

Tout est dessiné par le code : aucune photo du dossier V6 n'est incluse dans l'APK, et aucun logo de marque n'est reproduit. Les écrans d'accueil affichent donc le nom du modèle en texte, sans logo.

### Moteur de rendu
- **Mini moteur 3D** (`ui/material/Scene3D.kt`) :
  - caméra perspective, facettes triées, faces cachées éliminées ;
  - ombrage Lambert plus reflets d'un « studio » à trois lumières placées à distance finie : les reflets glissent quand une pièce tourne ;
  - Fresnel, taches de reflet sur les vernis, ombres portées douces ;
  - textures plaquées en perspective exacte (homographie).
- **Matériaux procéduraux** (`ui/material/Materials.kt`) : carbone forgé, carbone tissé sergé 2×2, Alcantara, aluminium brossé, cuir grainé, caoutchouc, plastique grainé, laque noire. Ce sont des textures générées et raccordables, pas des scans de matériaux réels.

### Cache rouge et bouton START (Huracán, Aventador)
`ui/LamboStartView.kt`.
- **Le cache** est un solide facetté qui pivote autour de sa charnière (côté pare-brise) :
  - il suit le doigt quand on le fait glisser vers le haut ;
  - un ressort amorti le ramène en position, avec un rebond sur les butées et un retour haptique au contact ;
  - reflets et ombre changent avec l'angle.
- **Huracán** : fenêtre hexagonale à travers laquelle on voit le bouton, avec parallaxe réelle. Le cache est serti dans un entourage en aluminium brossé et poli, sur des bandes de carbone forgé et de la laque noire (photo img004).
- **Aventador** : cache à creux de préhension dans un logement noir, sur carbone tissé. Le basculeur STRADA/SPORT/EGO/CORSA est rétroéclairé et fonctionne : gauche = mode précédent, droite = mode suivant (photos img006/img011).
- **Le bouton START ENGINE STOP** est un prisme hexagonal qui s'enfonce physiquement. Son marquage est rétroéclairé : faible contact coupé, plein contact mis.
- **Hypothèses** :
  - le dessous du cache et le bouton de l'Aventador n'apparaissent sur aucune photo de référence : ils sont supposés ;
  - les proportions ont été relevées à l'œil sur les photos, il n'existe pas de cotes constructeur.

### Combinés
**Huracán** (`HuracanCluster.kt`, d'après img002/img003) :
- **Vue SPORT** :
  - compte-tours rond à gauche, gradué 0–10, avec 9 et 10 en rouge, bande rouge à partir de 8,5 et bande ambre en bas (comme sur la photo) ;
  - aiguille avec ombre portée et moyeu argenté ;
  - rapport en italique dans la séquence « P R [N] 1 2 », ESC SPORT ;
  - barres eau et essence, panneau hexagonal « Car » ;
  - heure, autonomie, température, odomètre et vitesse « 000 ».
- **Vue CORSA** :
  - grand arc de segments en relief qui s'allument jusqu'au régime, avec un index rouge ;
  - énorme rapport orange ;
  - jauges huile, eau et essence latérales, V MED et V MAX calculées, g longitudinal mesuré ;
  - plaques blanches en bas.
- **Allumage** : vague d'hexagones, puis « HURACÁN PERFORMANTE », puis apparition des instruments et balayage de l'aiguille.
- **Changement de mode** : fondu enchaîné. **Coupure** : fondu du rétroéclairage.
- **Non vérifié** :
  - la vue STRADA reprend la vue SPORT en blanc ;
  - la séquence d'accueil réelle utilise un logo animé que nous ne reproduisons pas ;
  - le contenu du panneau central est simplifié.

**Aventador** (`AventadorCluster.kt`, d'après img005/img008/img010) :
- **Cadre** : noir vissé avec touches SET et 0.0, deux écrans latéraux portant des jauges verticales (huile °C et bar, eau °C, essence %, autonomie).
- **Accueil** : cercle crénelé qui se trace, ailes lumineuses, AVENTADOR soulignée d'un filet tricolore, puis ULTIMAE.
- **STRADA** : tunnel de lignes bleues en perspective qui défile, cadran crénelé 0–10, index rouge du régime, grand « N » italique et « A » ou « M ».
- **CORSA** : grand arc, traînée orange jusqu'au régime, rapport rouge, accéléromètre.
- **Hypothèses** :
  - couleurs de SPORT (jaune) et d'EGO (cyan) ;
  - zone rouge abaissée à 6 000 tr/min moteur froid, ce que montre la photo img008 ; la règle exacte n'est pas documentée.

**LFA** (`LfaCluster.kt`, d'après img012) :
- **Cadran** : face noire et couronne bleu ardoise, graduations en points, 0 en bas et 6 en haut (environ 30° par millier), zone rouge 9–10, aiguille rouge fine et vive (réponse rapide, comme l'écran TFT réel).
- **Lectures centrales** : vitesse, rapport avec R et N grisés, TRIP A, autonomie.
- **Bague chromée** en relief avec 12 index en saillie.
- **Arcs latéraux** : eau et carburant à gauche, huile et pression à droite.
- **Bague mobile** : un appui sur le combiné la fait glisser vers la droite et dégage un panneau d'informations. Le contenu de ce panneau est une approximation, de même que l'animation d'allumage.

### Pédales, palettes, console
- **Pédales** :
  - patins en volume qui pivotent autour de leur axe réel, suspendus ou articulés au plancher (Aventador) ;
  - texture (aluminium brossé, caoutchouc) appliquée dans le plan du patin, en perspective ;
  - ombre portée sur la moquette, qui se déplace.
- **Palettes** : lames d'aluminium brossé avec chants et chanfreins. Appuyer les fait pivoter vers le conducteur autour de leur fixation, avec une animation de 30 à 60 ms.
- **Console** (R/P/N/A-M/mode) : touches en relief en plastique grainé, avec logement, ombre, enfoncement et marquage rétroéclairé.

### Vérification réellement effectuée
- **Rendus Robolectric (moteur graphique Skia natif) comparés visuellement aux photos V6**, état par état :
  - éteint ;
  - accueil à 0,6 s et 1,5 s ;
  - contact ;
  - lancement puis ralenti ;
  - chaque mode ;
  - montée en régime ;
  - fondu entre modes ;
  - coupure.
- Pour le cache : fermé (contact coupé ou mis), 30°, 60°, ouvert, bouton enfoncé.
- **Vidéos de contrôle** générées image par image à partir de ces rendus, dans `docs/controle/` : `clapet_huracan.mp4`, `clapet_aventador.mp4`, `combine_huracan.mp4`, `combine_aventador.mp4`, `combine_lfa.mp4`. Elles sont produites par le test `VisualTest` (option `-Dmotorsim.flapframes=1`).
- **Non vérifié** :
  - la fluidité et le rendu sur un vrai téléphone (aucun appareil ni émulateur disponible ici) ;
  - le rendu matériel Android (accélération GPU), qui peut différer légèrement du rendu Skia de Robolectric.

## Dossier V6 (photos intégrées) : état réel

> Section historique, conservée telle qu'écrite à l'époque. Les combinés génériques, le Solex et les commandes ont depuis été refaits : voir « Refonte V8 ».

Le document `MotorSim_V6_photos_integrees` contient 36 photos (24 véhicules illustrés, 12 sans photo). Il précise que **les droits ne sont pas établis** : ces images servent de référence de dessin, **elles ne sont pas incluses dans l'APK**. Aucun son authentique, aucune vidéo, aucune cartographie ECU n'y figure.

| Demande | État |
|---|---|
| Refonte du son | **Partielle, qualité non jugée.** Le moteur audio reposait déjà sur des événements de combustion par cylindre, des bancs, des lignes d'échappement, l'admission et la mécanique séparées. Changements : dispersion déterministe du gain et du retard de chaque cylindre (fin de la régularité parfaite), intervalles d'allumage irréguliers 90°/54° pour la Huracán (**hypothèse non vérifiée**), suppression de toutes les pétarades et claquements de passage de rapport, car aucun comportement d'origine n'est documenté (le F40 perd aussi sa soupape atmosphérique). **Je ne peux pas écouter : aucune validation à l'oreille, aucun test sur téléphone.** Aucun enregistrement authentique n'a été trouvé ni intégré. |
| Compteurs d'après les photos | **Un seul refait** : le mode CORSA de la Huracán (large arc, grand rapport rouge, vitesse en bas), recréé à la main d'après la photo, détails simplifiés. Les modes STRADA/SPORT de la Huracán, l'Aventador, la LFA, la Golf IV, la 208 et les 31 compteurs génériques n'ont pas été redessinés. |
| Solex | Compteur inventé **retiré** (cadre sombre avec mention). Le modèle mécanique (embrayage, un rapport) reste une approximation : pas de galet par friction ni d'embrayage centrifuge. |
| Commandes, pédales, matériaux, animations, alertes sonores d'origine | **Non refaits.** |

## Complément V2 (dossier de références) : état réel

> Section historique, conservée telle qu'écrite à l'époque. Les combinés génériques, le Solex et les commandes ont depuis été refaits : voir « Refonte V8 ».

Le dossier `MotorSim_references_V2.html` reçu ne contient **que des liens de recherche** Google Images et YouTube (251 + 108) et deux liens lamborghini.com. Aucune image, aucun son, aucune source technique n'y est incorporé, et il annonce lui-même que les photos ne sont pas vérifiées. Je ne l'ai donc pas utilisé comme preuve. Ce qui a été fait, ce qui ne l'a pas été :

| Demande | État |
|---|---|
| Ajouter le VéloSoleX 3800 | **Fait, approximatif.** Moteur, rapport de galet, masse et courbe sont des estimations (voir son `vehicle.json`). Le galet sur pneu est modélisé par un embrayage et un rapport. Pas de photo libre trouvée (Wikimedia limitait les requêtes). Compteur : générique, non d'origine. |
| Audit du son | **Fait en partie.** Mesures sur les extraits rendus : pas d'écrêtage, pas de clic. Écart mesuré : niveaux très différents d'un véhicule à l'autre (rms 0,05 à 0,24). Les niveaux sont maintenant égalisés (rms ≈ 0,11 sur un scénario commun, test `loudness`). **La qualité perçue n'a pas été jugée : je ne peux pas écouter.** |
| Enregistrements authentiques par véhicule, multi-régimes | **Non fait.** Aucun enregistrement dont la licence permet la redistribution n'a été obtenu (Wikimedia Commons n'en propose pas par modèle à plusieurs régimes, et les vidéos YouTube ne sont pas redistribuables). Le son reste **synthétisé**. Le code sait lire de vrais enregistrements (voir « Ajouter des enregistrements »). |
| Test sur téléphone réel, casque et haut-parleur | **Non fait** : aucun appareil disponible. |
| Photo constructeur de chaque modèle | **Non fait.** 32 photos Commons (voir `CREDITS.md`), pas de photos constructeur dont les droits soient vérifiés. Absentes : Carrera GT, Viper GTS, Mégane III RS, Solex. |
| Compteurs fidèles, animations, modes attestés, alertes sonores réelles, matériaux, pédales réelles | **Non fait pour les 31 compteurs génériques**, faute de sources visuelles vérifiées ouvertes. Les 4 compteurs dédiés restent des reconstitutions. Les bips actuels sont des sons génériques synthétisés, pas ceux des voitures. |

Aucun véhicule n'est déclaré « terminé et validé » : chacun est fonctionnel en simulation JVM, rien de plus.

## Simulation mécanique

Tout est calculé à 1 kHz (pas de 1 ms) dans le fil audio, pour que le son suive la mécanique sans retard.

- **Moteur** : courbe de couple à pleine charge (valeurs constructeur de couple et de puissance maxi ; la forme entre ces points est reconstituée), frottements internes et pertes par pompage dépendant du régime et de l'ouverture des gaz, inertie du vilebrequin et du volant moteur, régulation de ralenti, ralenti accéléré à froid, enrichissement au démarrage, montée en température du liquide de refroidissement, frein moteur pied levé, rupteur avec hystérésis.
- **Turbo** : pression de suralimentation avec temps de réponse et seuil de régime, part de couple disponible sans pression, sifflement et soupape de décharge.
- **Démarrage** : démarreur avec couple résistant de compression (cylindre par cylindre), temps de lancement, préchauffage des diesels, calage.
- **Embrayage** : couple transmissible progressif autour d'un point de patinage propre au modèle, résolu par impulsions bornées (le moteur et la voiture échangent réellement du couple : on peut faire caler, patiner, coller).
- **Boîte manuelle** : grille réelle (rapports, emplacement de la marche arrière, verrouillage), synchroniseurs qui exigent l'embrayage, craquement, talon-pointe et double débrayage possibles.
- **Boîtes robotisées et double embrayage** : phases réelles d'un passage (coupure de couple, ouverture, sélection, réengagement), durées propres à chaque mode, coup de gaz au rétrogradage, gestion du départ arrêté, rampage, lois de passage automatiques, kickdown.
- **Automatique à convertisseur** (C63 AMG) : convertisseur de couple avec multiplication et pontage.
- **Véhicule** : masse, rayon de roue calculé depuis la dimension des pneus, adhérence limitée avec report de charge, résistance au roulement, traînée aérodynamique, pertes de transmission (8 % en deux roues motrices, 11 % en intégrale), freins, limiteur de vitesse électronique des modèles bridés.

### Performances obtenues en simulation

Mesurées par le test `catalogPerformance` avec un pilote automatique simple : pédale à fond, passages au régime maxi, départ dosé à l'embrayage pour les manuelles. Ce pilote est moins bon qu'un pilote d'essai, surtout avec les boîtes manuelles, et les chiffres constructeur sont souvent obtenus avec un départ optimisé. Les écarts sont publiés tels quels.

| Modèle | 0-100 simulé | 0-100 constructeur | Vitesse après 90 s | Vmax constructeur |
|---|---|---|---|---|
| Alfa Romeo 156 GTA * | 8.1 s | 6.3 s | 253 km/h | 250 km/h |
| Audi RS 3 (8V) | 4.0 s | 4.1 s | 249 km/h | 250 km/h (bridée) |
| BMW 330d (E46) | 8.5 s | 6.9 s | 248 km/h | 250 km/h (bridée) |
| BMW M5 (E60) | 4.9 s | 4.7 s | 250 km/h | 250 km/h (bridée) |
| Bugatti Chiron | 2.6 s | 2.4 s | 404 km/h | 420 km/h (bridée) |
| Citroën 2CV 6 | 41.5 s | 32 s | 109 km/h | 115 km/h |
| Dodge Viper GTS | 5.2 s | 4.1 s | 297 km/h | 296 km/h |
| Ferrari 458 Speciale * | 3.0 s | 3.0 s | 324 km/h | 325 km/h |
| Ferrari 812 Superfast * | 3.4 s | 2.9 s | 341 km/h | 340 km/h |
| Ferrari F40 | 4.5 s | 4.1 s | 318 km/h | 324 km/h |
| Ferrari Testarossa | 5.7 s | 5.8 s | 286 km/h | 290 km/h |
| Fiat 500 * | 13.8 s | 12.9 s | 161 km/h | 160 km/h |
| Ford Mustang GT (S550) | 5.6 s | 4.6 s | 249 km/h | 250 km/h (bridée) |
| Honda Civic Type R (EP3) * | 8.7 s | 6.8 s | 235 km/h | 235 km/h |
| Honda S2000 (AP1) * | 7.6 s | 6.2 s | 243 km/h | 240 km/h |
| Lamborghini Aventador LP 780-4 Ultimae * | 3.5 s | 2.8 s | 355 km/h | 355 km/h |
| Lamborghini Huracán Performante * | 3.6 s | 2.9 s | 327 km/h | 325 km/h |
| Lancia Delta HF Integrale Evoluzione II * | 7.3 s | 5.7 s | 223 km/h | 220 km/h |
| Lexus LFA * | 4.0 s | 3.7 s | 330 km/h | 325 km/h |
| Mazda RX-8 * | 7.0 s | 6.4 s | 234 km/h | 235 km/h |
| Mercedes-Benz C 63 AMG (W204) | 5.2 s | 4.5 s | 250 km/h | 250 km/h (bridée) |
| Nissan 350Z | 6.8 s | 5.9 s | 249 km/h | 250 km/h (bridée) |
| Nissan Skyline GT-R (R34) | 6.2 s | 4.9 s | 180 km/h | 180 km/h (bridée) |
| Peugeot 208 * | 10.6 s | 9.6 s | 192 km/h | 190 km/h |
| Porsche 911 GT3 RS (992) * | 3.0 s | 3.2 s | 294 km/h | 296 km/h |
| Porsche 911 Turbo S (992) * | 3.0 s | 2.7 s | 328 km/h | 330 km/h |
| Porsche Carrera GT | 4.3 s | 3.9 s | 322 km/h | 330 km/h |
| Renault Clio III * | 13.4 s | 12.6 s | 175 km/h | 174 km/h |
| Renault Clio III RS * | 8.7 s | 6.9 s | 218 km/h | 215 km/h |
| Renault Mégane III RS * | 7.8 s | 6.0 s | 256 km/h | 255 km/h |
| Smart Fortwo (451) | 13.3 s | 13.3 s | 144 km/h | 145 km/h (bridée) |
| Subaru Impreza WRX STI (GD) * | 6.7 s | 5.2 s | 257 km/h | 255 km/h |
| Toyota Supra (A80) Turbo | 7.0 s | 4.6 s | 249 km/h | 250 km/h (bridée) |
| Volkswagen Golf IV | 11.1 s | 9.0 s | 200 km/h | 205 km/h |
| Volkswagen Golf IV R32 | 7.4 s | 6.6 s | 241 km/h | 247 km/h |
| VéloSoleX 3800 | -1.0 s | 99 s | 25 km/h | 25 km/h (bridée) |

Pour les modèles marqués d'un astérisque, le Cx du fichier a été recalé pour retrouver la vitesse maximale officielle (voir les `sources` du véhicule). La valeur ne doit pas être lue comme le Cx officiel.

## Son

Le moteur audio (`audio/EngineSynth.kt`) produit pour chaque échantillon :

- une **impulsion d'échappement par combustion**, à l'angle de vilebrequin réel de chaque cylindre (ordre d'allumage, V à plan croisé ou à vilebrequin plat, cinq cylindres, boxer à collecteurs inégaux, rotatif, bicylindre…), avec un retard propre à chaque banc ;
- des **lignes d'échappement** modélisées par guides d'onde (longueur et réflexion par banc), puis des formants et un filtrage qui dépendent de la charge ;
- l'**admission** (souffle, résonance, bascule VTEC sur les Honda), la **distribution**, le **cliquetis diesel**, le **turbo** (sifflement, soupape de décharge, ou absence de soupape), les **pétarades** et claquements au passage de rapport, le **démarreur**, le sifflement de boîte, le bruit aérodynamique et de roulement ;
- une vue **intérieure** (résonance d'habitacle, filtrage par la cloison) ou **échappement**.

S'y ajoutent des bruitages mécaniques synthétisés : relais, levier, palettes, craquement, frein à main, bip de la boîte, clé, bouton, clapet.

Ce que ce son n'est pas : un enregistrement. Je ne l'ai pas écouté et comparé au véritable moteur (je ne peux pas écouter d'audio), donc la ressemblance avec chaque voiture n'est pas vérifiée. Les tests vérifient seulement le niveau (pas de silence, pas de saturation) et la cohérence avec la mécanique. Des démonstrations rendues par l'application sont fournies pour juger à l'oreille.

### Ajouter des enregistrements

Si vous disposez d'enregistrements dont vous avez les droits, placez dans `app/src/main/assets/vehicles/<id>/audio/` des boucles WAV mono 16 bits enregistrées à régime stabilisé, et un `samples.json` :

```json
{ "exterior": [ {"file": "on_1000.wav", "rpm": 1000, "load": 1}, {"file": "off_1000.wav", "rpm": 1000, "load": 0}, … ],
  "interior": [ … ] }
```

Les deux boucles qui encadrent le régime courant sont lues avec une légère correction de hauteur, mélangées à puissance constante, puis les jeux en charge et pied levé sont mélangés. La synthèse continue de fournir le turbo, les bruitages et les transitoires.

## Architecture

```
motorsim/app/src/main/
├── assets/vehicles/<id>/vehicle.json   un fichier par voiture : moteur, boîte, châssis, son, interface, sources
├── assets/vehicles/<id>/photo.jpg      photo sous licence libre (voir CREDITS.md)
└── java/fr/motorsim/
    ├── model/    VehicleSpec, chargeur JSON sans dépendance
    ├── sim/      Powertrain (moteur + véhicule), Gearbox (manuelle, robotisée/double embrayage, automatique), SimCore
    ├── audio/    EngineSynth (synthèse), Sfx (bruitages), SampleLayer (enregistrements facultatifs), AudioEngine
    └── ui/       SimActivity, MenuActivity, pédales, levier, palettes, console, clé, frein à main, vibrations
        └── cluster/  combinés dédiés (Golf IV, 208, Huracán, Aventador) et génériques paramétrés
```

### Ajouter une voiture

1. Créer `assets/vehicles/<id>/vehicle.json` en copiant un modèle proche (manuel : `vw_golf4_tdi130`, double embrayage : `lambo_huracan_performante`, robotisée : `lambo_aventador_ultimae`, automatique : `mercedes_c63_amg_w204`).
2. Renseigner les données constructeur, la grille de boîte (`pattern`, `reversePos`, `reverseLockout`), l'ordre d'allumage via `firingAngles` / `banks` / `delaysMs` si l'architecture est particulière, et la liste des `sources`.
3. Pour un combiné dédié, écrire une classe `ClusterRenderer` dans `ui/cluster/` et l'ajouter à la fabrique `ClusterRenderer.create`.
4. Lancer `./gradlew testDebugUnitTest` : `allVehiclesLoadAndIdle` vérifie que le moteur démarre, tient son ralenti et atteint son rupteur. `catalogPerformance` donne le 0-100 et la vitesse atteinte.

## Limites connues

- Combinés génériques pour 31 modèles. Les combinés dédiés sont des reconstitutions, pas des copies au pixel près.
- Son entièrement synthétisé, ressemblance non vérifiée à l'oreille.
- Courbes de couple reconstituées entre les points constructeur. Rapports souvent estimés.
- Pas de gestion de la température d'huile, de l'usure de l'embrayage ni de la consommation réelle.
- Pas encore testé sur un appareil réel. Selon le téléphone, la latence audio et le rendu peuvent demander des réglages (taille du tampon dans `AudioEngine.kt`).
- Clé de signature de débogage : pour une diffusion publique, signer avec votre propre clé.

## Licences

- Code : à la discrétion du propriétaire du dépôt (aucune licence n'est imposée ici).
- Photos : licences libres de Wikimedia Commons, auteur et licence de chaque fichier dans [`CREDITS.md`](CREDITS.md) et affichés dans le menu.
- Polices : polices système Android.
- Sons : aucun fichier audio tiers ; tout est généré par le code de l'application.
- Les noms et marques des constructeurs servent uniquement à identifier les véhicules simulés. L'application n'est ni affiliée à ces constructeurs ni approuvée par eux.
