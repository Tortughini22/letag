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
> - **L'application n'a jamais été lancée sur un téléphone réel.** Depuis la 0.9.0, elle a été lancée sur un **émulateur Android 11** (x86_64), mais sans accélération matérielle : processeur émulé en logiciel, environ 10 images par seconde, son incapable de suivre. On a pu y vérifier le lancement, l'affichage plein écran, la mémoire et le multitouch à deux doigts. On n'a **pas** pu y juger la fluidité à 60 i/s, la latence ni la stabilité du son, ni les vibrations : voir « Vérification sur émulateur ». Le reste a été vérifié par la compilation de l'APK, des tests JVM de la physique, de l'audio et des gestes, et des captures d'écran rendues sur la JVM (Robolectric).

## Installer

- **APK prêt à installer** : `dist/MotorSim-0.11.3.apk` (signé avec une clé de débogage : Android demandera d'autoriser l'installation depuis une source inconnue). Android 8.0 (API 26) minimum.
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
| Disposition (V14) | Combiné centré en haut ; embrayage puis frein en bas à gauche ; accélérateur seul en bas à droite ; levier, grille ou console de boîte au-dessus de l'accélérateur ; palettes de part et d'autre du combiné ; clé ou bouton de démarrage en haut à gauche (cache START des Lamborghini en bas au centre) ; frein de stationnement en bas au centre. |
| Pédales | Glisser le doigt verticalement sur la pédale : course progressive de 0 à 100 %. Chaque pédale suit son propre doigt (multitouch), y compris un doigt sur le frein à gauche et un sur l'accélérateur à droite. |
| Levier en H | Faire glisser le pommeau dans la grille. Le levier ne passe que par les couloirs réels ; sans débrayer, la vitesse craque et le levier est repoussé. La marche arrière demande la manœuvre du modèle (bague à soulever, levier à enfoncer). |
| Palettes (boîtes robotisées / double embrayage) | Palette droite : monter ; gauche : descendre ; les deux ensemble : point mort. |
| Console (boîtes automatisées) | Commande propre au modèle, voir « Consoles de sélection par véhicule ». Levier : faire glisser le pommeau dans la grille ; il ne suit que les couloirs, s'arrête dans les crans, et les positions à impulsion (+, −, R et D des sélecteurs monostables) reviennent au centre sous leur ressort. Commande rotative : la tourner du doigt, ou toucher son côté gauche ou droit pour un cran. Elle a des butées et ne fait pas le tour. Interrupteur R des Lamborghini et du LFA : le tirer vers le haut. Tous ces gestes fonctionnent en même temps que les pédales. |
| Mode diagnostic | Appui long sur « ◀ Marque » : affiche ou masque l'état interne de la boîte, la cadence d'affichage, le coût du son et la mémoire. Masqué par défaut, le choix est mémorisé. |
| Commandes de mode secondaires (bandeau supérieur) | POWER, DSC/ESC/PSM/VSC/ESP, vitesse de passage, S tronic, échappement… Appui court : position suivante ; appui maintenu ≈0,9 s : appui long (DSC OFF, ESP OFF). Sur la Mustang et la Mégane RS (boîtes manuelles), toutes les commandes de mode sont dans ce bandeau. |
| Launch control (modèles et modes qui l'ont) | À l'arrêt, frein enfoncé, accélérateur au plancher : le régime de départ est tenu ; relâcher le frein (ou l'embrayage sur la Mustang). |
| Clé | Un appui : contact (autotest des témoins, montée de l'éclairage). Appui maintenu : démarreur. Appui moteur tournant : coupure. Sur les diesels, attendre l'extinction du témoin de préchauffage. |
| Bouton START | Selon le modèle : pied sur le frein et/ou embrayage enfoncé, puis appui. Sur la Huracán, le bouton est sous un clapet rouge à relever. |
| Frein de stationnement | Levier, tirette, pédale au pied ou bouton électrique selon le modèle (béquille pour le Solex). |
| VéloSoleX | Maintenir le pédalier pour lancer le moteur, glisser le levier de galet vers le haut pour l'abaisser sur le pneu ; leviers de frein et de gaz au guidon ; l'embrayage centrifuge est automatique. Au centre, aucun instrument : la roue avant, le bloc moteur qui pivote et le galet. |
| LFA : menus du combiné | Pavé de commande (copie de celui du volant) dans la console : il ouvre le menu et fait glisser la bague vers la droite ; second appui, retour. Toucher le cadran ne fait rien. |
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

## Version 0.11.3 : diagnostic du combiné Huracán, fin des replis silencieux

Aucun changement graphique. Détails et preuves : [`docs/V11_3_diagnostic_huracan.md`](docs/V11_3_diagnostic_huracan.md).

- **Commit dans l'APK.** Le commit compilé est inscrit dans l'APK et affiché en mode diagnostic (appui long sur « ◀ Marque »).
  On y lit aussi la version, le moteur de rendu actif, l'état de l'import, le nombre d'images, de pièces et de triangles chargés,
  l'accélération matérielle et la raison d'un éventuel retour au combiné de secours.
- **Avertissement au démarrage.** Si la Huracán démarre sans les ressources BeamNG, un avertissement visible le signale.
  Avant, l'ancien combiné CORSA dessiné s'affichait sans rien dire.
- **Menu.** Le lien d'import est mis en évidence quand les ressources manquent. L'import affiche son résultat détaillé
  et laisse une trace `import.txt`, qui survit aux mises à jour.
- **Vérifié sur émulateur** (Android 11, pas sur un téléphone réel) : import par le menu, persistance après arrêt, redémarrage et mise à jour,
  rendu identique au rendu Robolectric. **Une désinstallation efface l'import.**

## Version 0.11.2 : Huracán, cadre noir, chiffres Lamborghini, transitions sans superposition

Cette version garde la vue CORSA rendue avec les ressources BeamNG de la 0.11.1 et en corrige les défauts :

- **Combiné agrandi.** La façade occupe environ 90 % de la largeur.
- **Visière noire.** Elle épouse la forme de l'écran, avec sa profondeur : Alcantara, paroi intérieure et lèvre
  brillante. Le cadre gris anguleux est supprimé.
- **Chiffres Lamborghini.** L'italique à pans coupés est reconstruit sur l'appareil à partir des grands chiffres de
  rapport du mod. Il sert pour la vitesse, les compteurs et les graduations.
- **Tuiles et jauges.** Les tuiles métalliques sont éclaircies et les jauges latérales sont plus lisibles.
- **Rapport engagé.** Il a un contour orange lumineux.
- **Transitions entre modes.** Elles se font en deux temps et ne superposent plus jamais deux vues.
- **Bandeau « CORSA » supprimé.** Il masquait le rapport.

SPORT et STRADA reprennent le même cadre, les mêmes chiffres et les témoins du mod. Aucune ressource de jeu
fidèle et de licence claire n'a été trouvée pour ces vues ni pour l'Aventador Ultimae.

Rien d'autre ne change : simulation, son et commandes sont identiques. Le détail des corrections et de la
recherche est dans [`docs/V11_2_huracan_cadre_typo.md`](docs/V11_2_huracan_cadre_typo.md).

## Version 0.11.1 : vue CORSA de la Huracán à partir des ressources BeamNG de l'utilisateur

La vue CORSA de la Huracán peut désormais être rendue avec le **maillage COLLADA et les textures d'un mod
BeamNG** extraits par l'utilisateur : façade, tuiles en relief, aiguille en bande, chiffres de rapport, voyants de
régime et témoins. Les tuiles s'éclairent jusqu'à l'aiguille, et le rapport engagé est affiché par sa rangée de
texture.

**Ces fichiers ne sont ni dans le dépôt ni dans l'APK**, car l'archive ne donne aucune licence de
redistribution. On les importe sur l'appareil depuis la fiche Huracán du menu (« importer… », ZIP ou `.txt`
Base64), ou on les dépose dans `Android/data/fr.motorsim/files/huracan_beamng/`. Sans eux, la vue CORSA dessinée
de la 0.11.0 reste en place.

Rien d'autre n'a changé : simulation, audio et autres véhicules sont identiques. Le détail (analyse du maillage,
ordre des calques, loi angle/régime mesurée, écarts assumés, ce qui n'est pas vérifié) est dans
[`docs/V11_1_huracan_beamng.md`](docs/V11_1_huracan_beamng.md).

## Version 0.11.0 : les deux Lamborghini en priorité, plus des éléments manquants

Cette version ne touche ni à la simulation mécanique ni au moteur audio. Sur demande, l'essentiel du travail a porté sur deux
voitures : la **Huracán Performante** et l'**Aventador LP 780-4 Ultimae**. Le détail (recherche, licences,
ce qui est documenté, ce qui est supposé) est dans [`docs/V11_lamborghini_recherche.md`](docs/V11_lamborghini_recherche.md).

**Recherche avant de dessiner.**
- Pages officielles :
  - [licences logicielles](https://www.lamborghini.com/it-en/software-licenses) ;
  - [listes par modèle](https://www.lamborghini.com/it-en/software-licenses/license-and-copyright-information), où ni la Huracán ni l'Aventador ne figurent ;
  - [boutique erWin](https://lamborghini.erwin-store.com/erwin/showHome.do), réservée aux ateliers.
- Reproductions :
  - [RealDash](https://realdash.net/gallery.php), propriétaire et non copiable ;
  - OverTake, page inaccessible (403) ;
  - [GitHub](https://github.com/topics/lamborghini), aucun combiné.
- Bilan : **aucun code, aucune image ni aucune animation officielle ou libre n'a pu être réutilisé**, en dehors des polices OFL déjà présentes.
- Les vidéos n'ont pas pu être téléchargées pour être analysées image par image : les chronologies d'animation restent des hypothèses.

**Aventador Ultimae**
- Combiné redessiné d'après les photos du dossier V6 :
  - STRADA/SPORT/EGO : bague crénelée, zone rouge hachurée, ailes qui s'estompent, halo bleu, tunnel ;
  - CORSA : grand arc avec le « 5 » au sommet, lueur ambre, croix G en trapèzes ;
  - accueil AVENTADOR / liseré tricolore / ULTIMAE ;
  - transition de mode par zoom dans le tunnel.
- Console : le **bandeau STRADA / SPORT / EGO / CORSA à flèches** remplace les quatre touches génériques. Les touches R, A/M et P ont une forme supposée.

**Huracán Performante**
- CORSA : tuiles en relief anthracite et argent, filet cranté, emblème G ailé, jauges hachurées sur panneaux bleus.
- SPORT : fond noir, voiture vue de dessus sur fond bleu clair.
- Changement de mode ANIMA : nouvelle transition en **alvéoles hexagonales**.
- Commandes de tunnel relevées sur photo :
  - **palette R** facettée qu'on tire et qui revient seule ;
  - **P et M en quinconce** ;
  - basculeur **ANIMA** sur la branche basse du volant.
- Clapet START affiné, dans un entourage en aluminium satiné.

**Autres éléments 0.11**
- Habitacle dessiné derrière les commandes : planche de bord, tunnel, tapis en perspective.
- Huracán : vue STRADA.
- Chiron :
  - modes LIFT / EB / HANDLING / TOP SPEED ;
  - serrure **Speed Key** à gauche du siège, avec clé animée.
- 911 Turbo S : mode **WET** et **Sport Response** (20 s, anneau de décompte).
- Skyline R34 : écran **MFD** à trois pages, dont les valeurs non mesurées sont marquées « estim. ».
- 2CV : **tirette de starter** redessinée.

**Pas fait dans cette version**
- Fiat 500 : touche CITY et son témoin.
- Civic EP3 : levier intégré à la planche.
- Vidéos de démonstration et contrôle qualité exhaustif des 36 véhicules.

Les vidéos produites ne couvrent que les combinés des deux Lamborghini :
- `docs/videos/combine_huracan.mp4` ;
- `docs/videos/combine_aventador.mp4`.

Tout reste vérifié par rendus JVM, sans téléphone réel.

## Disposition commune et graphismes par véhicule (V14, version 0.10.0)

Cette version suit la consigne « V14 — graphismes, matériaux et animations ». Elle ne change ni la mécanique,
ni le son, ni la télémétrie. L'état détaillé, véhicule par véhicule (fait, hérité, supposé, à faire), est dans
[`docs/V14_conformite.md`](docs/V14_conformite.md). Les planches de contrôle sont dans `docs/captures/v14/` : pour
chaque véhicule, OFF, contact, moteur tournant de jour et de nuit, chaque position du mode principal et
l'extinction. Ce sont des rendus JVM, pas des captures de téléphone.

### Disposition commune aux 36 véhicules

- **Combiné centré** en haut de l'écran.
- **Pédalier scindé** : embrayage puis frein en bas à gauche, accélérateur seul en bas à droite. Chaque patin
  garde sa taille à l'écran ; les automatiques n'ont aucun embrayage.
- **Commande de transmission au-dessus de l'accélérateur** : levier en H, grille ouverte ou console de boîte
  automatisée, dans la colonne de droite.
- **Palettes isolées** de part et d'autre du combiné, sans volant.
- **Démarrage** : clé ou bouton dans la colonne de gauche. Le cache START des Lamborghini reste en bas au
  centre, sur la console.
- **Messages passagers** : ils ont leur propre bande entre le combiné et les pédales et ne couvrent plus le bas
  du combiné.
- **Jauges colorées supprimées** à côté des pédales : c'était une information artificielle.

### Corrections propres à certains véhicules

| Véhicule | Avant | Maintenant |
|---|---|---|
| Lexus LFA | Toucher le cadran faisait glisser la bague. | La bague ne se déplace que par un pavé de commande isolé du volant. Avec le menu affiché, le compteur principal se décale à droite, comme le décrit la [notice LFA](https://www.manualslib.com/manual/1291566/Lexus-Lfa.html?page=118) ; le [magazine Lexus](https://mag.lexus.co.uk/reinventing-the-speedo) décrit le même principe. Forme du pavé : **supposée**. |
| Porsche Carrera GT | Boule brune unie. | Bois lamellé : plis d'épaisseur variable, joints de colle, fil orienté, vernis satiné. La consigne parle de bois lamellé ; seule une [fiche de pièce](https://www.suncoastparts.com/product/SKUCGTKNOB.html) cite du hêtre. Nombre de plis **supposé**. |
| Citroën 2CV6 | Levier vu d'en haut, comme un levier en H. | Levier « parapluie » : la tige sort de la planche de bord vers le conducteur. Tirer approche le pommeau, pousser l'éloigne vers la planche, le côté fait pivoter la tige. Plus de repères sur la planche : le schéma de grille est sur le compteur. |
| VéloSoleX 3800 | Guidon et phare vus de face, avec une ligne de texte. | Aucun texte ni afficheur. Vue de côté : roue avant (rayons qui tournent avec la vitesse), fourche, bloc moteur au-dessus de la roue (carter, cylindre à ailettes, réservoir, levier de relevage), phare à l'avant, galet strié qui tourne avec le moteur. Le bloc pivote : relevé, le galet décolle ; abaissé, il appuie sur le pneu. Proportions **supposées**. |

### Ce qui reste non conforme

La consigne demande, pour presque chaque véhicule, de **documenter avant de dessiner** (photo de la variante
exacte, vidéo de démarrage). Ces références n'ont pas été obtenues. Les écarts connus sont listés dans
[`docs/V14_conformite.md`](docs/V14_conformite.md), par exemple :
- **Huracán** : l'écran STRADA reprend la composition SPORT, faute de source sur l'écran STRADA ;
- **Skyline R34** : écran MFD absent ;
- **Chiron** : modes Lift et Autobahn et Speed Key absents ;
- **911 Turbo S** : mode Wet absent ;
- **2CV** : tirette de starter absente.

Aucune vidéo des gestes n'a été filmée pour cette version.

### Vérification réellement effectuée (V14)

- **Tests JVM** : `./gradlew testDebugUnitTest` passe, 51 tests au total, dont les tests de consoles, de
  modes, de boîtes et de captures. Ces tests vérifient la logique et le rendu sur la JVM, pas un appareil.
- **Chevauchements** : `FrameCostTest` ne relève aucun chevauchement visible avec la nouvelle disposition
  sur les 5 véhicules mesurés. Les 36 véhicules ont aussi été contrôlés à l'œil sur leurs captures JVM.
- **Planches** : 36 planches (`docs/captures/v14/`) générées par `ScreenshotTest` avec
  `-Dmotorsim.planche=all`, puis assemblées par `tools/planche.py`. Ce sont des images fixes : selon la
  consigne elle-même, elles ne prouvent pas une animation.
- **Émulateur** : sur l'émulateur Android 11 sans accélération déjà décrit plus bas, l'APK 0.10.0 s'installe.
  La Carrera GT s'ouvre avec la nouvelle disposition et le pommeau en bois lamellé. Mesures : tas Java
  6 à 9 Mo, natif 32 à 35 Mo, environ 10 images/s (processeur émulé saturé). Pendant l'essai, la
  fenêtre « System UI isn't responding » de l'émulateur s'est affichée à plusieurs reprises.
  **Multitouch avec pédales séparées** : frein (vue de gauche) et accélérateur (vue de droite) sont maintenant
  deux vues distinctes. Deux doigts ont été injectés au niveau du noyau. Le système les a reçus aux bonnes
  positions. Le panneau de diagnostic a ensuite affiché « doigts posés 2 », pédale 68 % et frein 95 %
  **en même temps** :
  [`docs/captures/emulateur/v14_multitouch_frein_accel.jpg`](docs/captures/emulateur/v14_multitouch_frein_accel.jpg).
  Le premier essai a échoué : la fenêtre « ne répond pas » de l'émulateur captait les doigts. L'application
  réagit aussi avec plusieurs secondes de retard, faute de processeur. Ces deux défauts tiennent à
  l'émulateur ; ce relevé ne dit rien de la latence sur un téléphone.
- **Non vérifié** : aucun téléphone réel, aucune vidéo, aucune mesure de fluidité représentative.

## Boîtes par véhicule, consoles réelles, vérification sur émulateur (V12, version 0.9.0)

### Erreur corrigée : la C 63 AMG W204 restylée a une boîte MCT

La 0.8.0 simulait une 7G-Tronic à convertisseur de couple. C'est la boîte des C 63 de 2007 à 2011. La C 63 restylée (millésime 2012, présentée en février 2011) reçoit l'**AMG SPEEDSHIFT MCT 7 rapports** : la base planétaire de la 7G-Tronic, avec un **embrayage de démarrage multidisque humide à la place du convertisseur**. Le véhicule du catalogue est maintenant cette version (2011-2014, V8 M156).

| Point | Source | Dans la simulation |
|---|---|---|
| Embrayage de démarrage humide à la place du convertisseur | [Winding Road](https://windingroad.com/articles/news/first-look-2012-mercedes-benz-c63-amg-coupe/), [Autoblog](https://www.autoblog.com/2011/02/01/official-2012-mercedes-benz-c63-amg-details-released/), [eMercedesBenz](https://emercedesbenz.com/autos/mercedes-benz/c-class/2012-mercedes-benz-c63-amg-officially-unveiled/) | Pas de multiplication de couple au décollage : l'embrayage patine puis se ferme. Il y a du rampage, comme avec un convertisseur, mais par patinage dosé. |
| Programmes C, S, S+, M et RACE START sur une commande rotative ; passages de 0,1 s en S+ et M ; coup de gaz au rétrogradage | mêmes sources | Commande rotative C / S / S+ / M / RS sur la console. S+ et M : 100 ms. C et S : 350 et 200 ms (**supposé**). |
| C « Controlled Efficiency » : passages précoces et doux | mêmes sources | Départ en 2e en C (**supposé**). Pas de coup de gaz en C. |
| Pré-restylage en 7G-Tronic à convertisseur | [communiqué MBUSA](https://www.media.mbusa.com/releases/release-62db3bdb5f50fb9d07f544004e176361-mercedes-benz-debuts-more-fuel-efficient-seven-speed-automatic-transmission), [mbworld](https://mbworld.org/forums/c63-amg-w204/385267-question-about-mct.html) | La 0.8.0 était donc juste pour la C 63 2008-2011, pas pour la version restylée. |
| Levier de console en 2012-2014 | référence de pièce « selector lever handle » distincte pour 2012-2014 ([catalogue MBUSA](https://www.mbpartsgiant.com/oem-mercedes_benz-c63_amg-shift_knob)) | Levier P-R-N-D avec soufflet en cuir. Les impulsions −/+ à gauche et à droite de D sont **supposées** pour la MCT. |

Sauts de rapports : la MCT, sur base planétaire, peut sauter des rapports (kickdown 6→3 en un seul passage), comme la [7G-Tronic](https://en.wikipedia.org/wiki/Mercedes-Benz_7G-Tronic_transmission). Le passage se fait par coupure d'allumage, sans ouvrir l'embrayage.

### Sauts de rapports en double embrayage : pas de règle universelle

La 0.8.0 imposait le passage par le rapport intermédiaire (7→6→5) pour deux rapports portés par le même arbre. Ce n'est **pas une règle générale**. Certaines DCT sautent directement ; le passage est seulement plus lent quand le rapport visé n'est pas présélectionné ([Grassroots Motorsports](https://grassrootsmotorsports.com/articles/how-twin-clutch-transmission-works/), brevet [US 6 869 382](https://patents.google.com/patent/US6869382) « double-downshift strategy », [mechanic.com.au](https://trade.mechanic.com.au/news/dsg-transmissions-explained1)). La boîte simulée a maintenant deux voies, et chaque véhicule a sa stratégie (`sameShaft`) :

- **« open »**, embrayage ouvert : l'arbre libre est synchronisé pendant que les deux embrayages sont ouverts, puis le rapport est engagé. Il y a une courte rupture de couple, sans rapport intermédiaire.
- **« via »**, par le rapport intermédiaire de l'autre arbre : deux transferts d'embrayage, sans rupture de couple, mais plus longs.
- **« auto »** (stratégie par défaut, **supposée**) : « via » sous charge (pédale > 30 %), « open » pied levé.

Mesuré en simulation (GT3 RS, 7e vers 5e) : pied levé [7, 5] avec un bref point mort ; sous charge [7, 6, 5] sans point mort. Les constructeurs ne publient pas leur logique de choix.

### Personnalité de chaque boîte

Chaque véhicule a un bloc `transmission.logic` (`model/GearLogic.kt`) qui règle :
- le rampage ;
- le mode de coupure (embrayage ouvert, recouvrement des deux embrayages, coupure d'allumage) ;
- l'à-coup d'engagement ;
- le nombre de rapports sautés en kickdown et le seuil de pédale ;
- le rétrogradage au freinage ;
- la courbe de passage selon la pédale ;
- le temps de présélection ;
- la mordance au décollage ;
- le comportement moteur froid.

Mesures en simulation (test `gearboxPersonalities`, 2→3 à fond) :

| Boîte | Véhicule | Rampage (5 s, frein relâché) | Rupture de couple 2→3 à fond | Décélération mini pendant le passage |
|---|---|---|---|---|
| ISR (simple embrayage robotisé) | Aventador LP 780-4 Ultimae | 0,0 km/h | 479 ms | −1,6 m/s² |
| SMG III | M5 (E60) | 0,0 km/h | 449 ms | −1,0 m/s² |
| PDK | 911 Turbo S (992) | 6,9 km/h | 80 ms | +3,9 m/s² |
| S tronic | RS 3 (8V) | 5,2 km/h | 95 ms | +3,1 m/s² |
| MCT | C 63 AMG (W204) | 8,6 km/h | 0 ms | +3,1 m/s² |
| Getrag DCT | 458 Speciale | 9,3 km/h | 90 ms | +2,9 m/s² |

Pendant un passage, les boîtes à simple embrayage (ISR, SMG) **ralentissent** la voiture : décélération négative, coup de tête vers l'avant. Les double embrayage et la MCT continuent d'accélérer.

| Comportement | Statut |
|---|---|
| SMG E60 sans rampage, avec assistant de démarrage en côte | Documenté : [document de formation BMW E60 M5](https://ia600902.us.archive.org/26/items/BMWTechnicalTrainingDocuments/ST505%20E60%20M5%20Complete%20Vehicle/E60_M5_Complete_Vehicle.pdf), [PistonHeads](https://www.pistonheads.com/gassing/topic.asp?h=0&f=23&t=1331667). |
| ISR de l'Aventador sans rampage | **Supposé**, faute de source vérifiable. |
| Rampage des Ferrari réduit de moitié | **Supposé** : sources contradictoires ([FerrariChat](https://www.ferrarichat.com/forum/threads/ferraris-new-creep-feature-in-the-california.271894/)). |
| Kickdown : SMG un cran à la fois (M5 : 4→3→2) ; MCT et DCT plusieurs rapports d'un coup (C 63 : 6→3 ; 812, palette maintenue : 6→3→2) | Principe documenté ; seuils **supposés**. |
| Moteur froid : passages relevés (911 Turbo S à 30 % de pédale : 1→2 à 3 580 tr/min froid, contre 3 271 chaud) et passages plus lents tant que le liquide n'est pas chaud | **Supposé** : comportement courant des boîtes pilotées, sans chiffres constructeur. Dans la simulation, le liquide de refroidissement part de 20 °C ; le comportement « froid » s'estompe jusqu'à 85 °C. |
| Roue libre PDK en NORMAL (850 tr/min pied levé, contre 2 394 en SPORT) | Voir la section V11. |
| En manuel, la SMG et l'ISR ne passent pas seuls au rupteur ; la MCT en M non plus | Rupteur en M : témoignages, **non vérifié** sur document. |

### Immersion : télémétrie en mode diagnostic seulement

La ligne de texte sous le combiné a été retirée. L'écran principal ne montre plus que le combiné, les commandes et un message bref et passager (2 à 5 s) sur fond sombre, comme « Calé ! ». L'état interne de la boîte et les mesures de fonctionnement sont dans un **mode diagnostic**, masqué par défaut. On l'ouvre par un appui long sur « ◀ Marque », ou par `adb shell am start … --ez diag true` sur une version de débogage. Le texte de télémétrie n'est construit que si ce mode est ouvert : il ne coûte rien sinon.

### Consoles de sélection par véhicule

Les touches génériques empilées (R, P, N, A/M, MODE, +, −) sont remplacées par une commande dessinée pour chaque boîte automatisée. Chaque pièce a son mouvement mécanique :
- levier dans une grille à crans (ressort, petit rebond en butée) ;
- positions monostables qui reviennent au centre ;
- bouton de déverrouillage qui s'enfonce ;
- commande rotative à crans et butées ;
- interrupteur à tirer qui pivote autour de son axe ;
- touches à course courte.

Planche : `docs/captures/consoles/consoles_planche.jpg`.

| Véhicule | Commande | Statut |
|---|---|---|
| C 63 AMG | Levier P-R-N-D, soufflet en cuir, bouton de déverrouillage ; commande rotative C / S / S+ / M / RS | Commande rotative documentée (sources ci-dessus) ; levier de console 2012-2014 attesté par la référence de pièce ; forme exacte du pommeau **supposée**. |
| 911 GT3 RS (992) | Levier PDK « de course », couloir manuel : on tire pour monter, on pousse pour descendre ; sélecteur de mode rotatif | Sens des impulsions : témoignages de propriétaires ([Car Throttle](https://www.carthrottle.com/news/best-thing-about-porsche-911-gt3-rs-its-shifter), [Rennlist](https://rennlist.com/forums/991/747057-porsche-reversing-pdk-shifter-direction.html)). Côté du couloir **supposé**. |
| 911 Turbo S (992) | Petit sélecteur à impulsions : vers l'avant R et N, vers l'arrière D, retour au centre ; touche P ; un second D passe en manuel | Petit sélecteur sur les 992 non GT ([Rennlist](https://rennlist.com/forums/991/1257507-992-gts-pdk.html)). D tiré une deuxième fois pour passer en manuel : **supposé**. |
| RS 3 (8V) | Levier S tronic P-R-N-D/S, couloir tiptronic à droite (+ vers l'avant), bouton de déverrouillage ; touche drive select | Côté et sens du couloir **supposés**. |
| M5 (E60) | Levier SMG monostable : R et N d'un côté, D/S de l'autre, − et + dans l'axe ; rapport engagé éclairé sur le pommeau ; touche Drivelogic avec barres de niveau | R, N, D/S, impulsions + et −, éclairage dans le pommeau : [document de formation BMW](https://archive.org/download/BMWTechnicalTrainingDocuments/ST505%20E60%20M5%20Complete%20Vehicle/06_M%20Drivetrain.pdf). Disposition exacte de la grille **supposée**. |
| 458 Speciale, 812 Superfast | Pont en carbone : LAUNCH, R, AUTO ; manettino rouge | Pont de la 458 avec Launch Control, marche arrière et AUTO : [Ferrari](https://www.ferrari.com/en-US/auto/genuine/458-italia/carbon-fiber-bridge). 812 : même disposition **supposée**. Le launch control s'arme toujours dans le programme qui l'autorise ; la touche LAUNCH rappelle la procédure. Point mort : les deux palettes. |
| Huracán Performante | Interrupteur R à tirer, touches P et M, basculeur ANIMA rouge (vers le haut : mode suivant) | Position exacte des pièces **supposée**. |
| Aventador Ultimae | Interrupteur R à tirer, touches P et A/M, touches STRADA / SPORT / CORSA / EGO (choix direct) | **Supposé** pour la disposition. |
| LFA | Sélecteur de marche arrière à tirer, point mort par les deux palettes, touche AUTO, sélecteur de mode rotatif | Marche arrière par sélecteur à tirer, point mort par les deux palettes : [notice LFA](https://www.manualslib.com/manual/1291566/Lexus-Lfa.html?page=105). Forme du sélecteur de mode **supposée**. |
| Chiron, Smart fortwo (451) | Levier R-N-D aluminium avec couloir manuel ; levier R-N-A/M softouch | **Supposés** (aucune source trouvée). |

### Vérification réellement effectuée (V12)

**Tests JVM** (50, tous réussis, relancés après les dernières modifications) :
- `ConsoleTest` (6) : les consoles sont manipulées par de vrais `MotionEvent`.
  - Levier glissé de P à D le long de la grille : une seule commande est envoyée. Lâché à mi-course : aucune commande.
  - Impulsions monostables.
  - Couloir tiptronic.
  - Butées de la commande rotative.
  - Choix direct des modes de l'Aventador.
  - Deux doigts à la fois : impulsion « − » sur le levier et cran de la commande rotative.
  - Chaque boîte automatisée du catalogue a sa console.
- `GearboxLogicTest` (11) : personnalités, moteur froid, stratégie « même arbre » selon la charge, kickdown MCT.
- `FrameCostTest` : pour 5 véhicules, moteur tournant, il mesure les octets alloués et le temps de dessin par vue sur 120 images. Seules les vues réellement invalidées sont redessinées, comme sur l'appareil. Il vérifie aussi qu'**aucune commande ne chevauche visiblement une autre** (pixels dessinés par deux vues au même endroit). Ce test a trouvé deux problèmes :
  - le haut du combiné touchait le bandeau supérieur : le combiné commence maintenant sous le bandeau ;
  - la Huracán allouait **189 Ko par image** (un chemin neuf par hexagone) : 15 Ko aujourd'hui, la plus forte valeur du catalogue mesuré.
- `AudioCostTest` : allocations du fil audio et temps de calcul par tampon. Il a trouvé un itérateur créé **à chaque échantillon** dans le filtre de résonance, soit 2 128 Ko/s sur la 911 Turbo S, et la télémétrie construite même masquée. Après correction : 1 à 8 Ko/s, et 0,17 à 0,34 ms de calcul par tampon de 21,3 ms sur la JVM de développement (pas un téléphone).
- Les autres suites passent toujours. Le tableau de performances a été régénéré avec un moteur chaud.

### Vérification sur émulateur

Émulateur Android 11 (`system-images;android-30;default;x86_64`), écran 2280 × 1080, 440 ppp. **Sans KVM** : le processeur est émulé en logiciel (TCG) et le rendu passe par SwiftShader. Ce qui suit vaut pour cette configuration, pas pour un téléphone.

| Point demandé | Résultat | Peut-on conclure ? |
|---|---|---|
| Lancement, plein écran paysage, lisibilité | Menu et simulateur s'ouvrent sans plantage, plein écran à 2280 × 1080. Combiné, console, pédales et bandeau lisibles. Captures dans `docs/captures/emulateur/`. | Oui pour la mise en page à cette taille d'écran. |
| Chevauchements | Aucun chevauchement visible sur les captures ; contrôlé automatiquement par `FrameCostTest`. | Oui. |
| Multitouch | Deux doigts injectés au niveau du noyau (`sendevent` sur l'écran tactile virtuel) : « doigts posés 2 », accélérateur 53 % et frein 63 % **en même temps**, les deux pédales enfoncées à l'écran. | Oui pour la prise en charge de plusieurs doigts. La sensation sur un vrai écran n'est pas vérifiée. |
| Mémoire | Tas Java 6 à 12 Mo, natif 28 à 33 Mo. Le ramasse-miettes passait toutes les 3 à 4 s (≈ 4 Mo libérés) ; après corrections, environ une fois toutes les 50 s, mode diagnostic ouvert. | Oui pour l'ordre de grandeur. |
| 60 images par seconde | **Non mesurable** : environ 10 i/s, le processeur émulé étant saturé. Le coût mesuré sur la JVM (2 à 6 ms de dessin par image pour le combiné) laisse de la marge sur un téléphone, mais **ce n'est pas une mesure sur appareil**. | Non. |
| Stabilité du son | **Non mesurable** : 27 à 70 ms de calcul pour un tampon de 22 ms, d'où des sous-alimentations continues. Sur la JVM, le même calcul prend 0,2 à 0,35 ms. | Non. |
| Réactivité | Un « ne répond pas » a été provoqué par l'appel au **service de vibration**, bloquant sur ce système lent : les vibrations partent maintenant d'un fil dédié et ne peuvent plus bloquer l'interface. Il reste des dépassements du délai de saisie quand le processeur émulé est saturé ; au moment du relevé, le fil principal était inactif. | Correction réelle ; le reste n'est pas concluant sur émulateur. |

## Logique interne des boîtes et télémétrie (V11, version 0.8.0)

> **Corrigé en 0.9.0.** La ligne de télémétrie sous le combiné n'existe plus : ces informations sont dans le mode diagnostic, masqué par défaut. La C 63 n'a plus de 7G-Tronic à convertisseur : la version simulée, restylée, a la boîte MCT (voir la section V12). Les lignes ci-dessous qui parlent du convertisseur de la C 63 décrivent la 0.8.0.

La 0.7.0 décrivait les **modes** de chaque voiture. La 0.8.0 reprend **ce que fait la boîte entre deux rapports** et l'affiche. Sous le combiné, une ligne de télémétrie indique l'état réel de la transmission simulée, par exemple :
- « DCT rapport 5 (K1) · présélection 4 prête · embrayé · antipatinage veille » ;
- « Automatique 7 rapports · D4 · convertisseur ponté ».

Touchez cette ligne pour la masquer ou l'afficher ; le choix est mémorisé.

| Comportement | Où | Statut |
|---|---|---|
| **Double embrayage à deux demi-boîtes** : rapports impairs sur l'arbre de K1, pairs sur celui de K2. Le rapport « présélectionné » est déjà crabotté sur l'arbre libre : seul un passage vers lui est un simple transfert d'embrayages. Vers un autre rapport, il faut d'abord synchroniser l'arbre libre (≈ 180 ms, réglable par véhicule avec `preselectMs`). En accélération, la boîte prépare le rapport supérieur ; au freinage, l'inférieur. | 458, 812, Huracán, Turbo S, GT3 RS, RS 3, Chiron | Principe documenté ([Wikipedia, boîte à double embrayage](https://en.wikipedia.org/wiki/Dual-clutch_transmission)). La durée de synchronisation est **supposée**. Simulation : 3→4 en 0,165 s présélectionné, 0,325 s sinon (Turbo S, SPORT). |
| **Rapports du même arbre** : 7→5 passe forcément par le 6 ; une DCT peut en revanche sauter vers l'autre arbre (6→3). | DCT | Conséquence mécanique du principe ci-dessus. La logique de choix des constructeurs n'est pas publiée. |
| **File des palettes** : une impulsion donnée pendant un passage est mémorisée et exécutée juste après. Deux impulsions rapprochées enchaînent deux rapports. | toutes les boîtes à palettes | Double impulsion rapide sur Ferrari décrite par des propriétaires ([FerrariChat](https://www.ferrarichat.com/forum/posts/147377447)). Ailleurs, **supposé**. |
| **Palette gauche maintenue** (≥ 0,6 s) : rétrogradage multiple jusqu'au rapport le plus bas que le régime autorise, refusé au-delà avec un message (« Rétrogradage refusé : 7 400 tr/min en 2e… »). | robotisées et DCT | Ferrari : décrit par des propriétaires ([FerrariChat](https://ferrarichat.com/forum/posts/141466376)), pas par un document constructeur. Autres marques : **supposé**. |
| **Kickdown** : plein gaz, la boîte robotisée (M5 SMG, LFA, Aventador) descend cran par cran (4→3→2). La 7G-Tronic de la C 63 saute directement au rapport utile (6→3), en un seul passage un peu plus long. | M5, LFA, Aventador, C 63 | 7G-Tronic capable de sauter des rapports : [Wikipedia, 7G-Tronic](https://en.wikipedia.org/wiki/Mercedes-Benz_7G-Tronic_transmission). Choix du rapport (régime proche de la puissance maxi) : **supposé**. |
| **Roue libre PDK** (« coasting ») : en NORMAL, pied levé au-dessus de 25 km/h pendant 0,6 s, les deux embrayages s'ouvrent et le moteur redescend au ralenti. À la reprise (accélérateur ou frein), la boîte choisit le rapport adapté et recale le régime par un coup de gaz avant de refermer. Désactivé en SPORT et SPORT+. | 911 Turbo S | Documenté pour la PDK 991 : [dossier de presse Porsche](https://press.porsche.com/presskits_until_2015/products/2016/991SouthAfrica/html/en_26946_0.html), extrait de notice cité sur [Rennlist](https://rennlist.com/forums/991/690422-coasting-sailing-function-and-auto-on-off.html). Appliqué à la 992 par **hypothèse**. Seuils (25 km/h, 0,6 s) **supposés**. Non activé sur la GT3 RS, faute de source. |
| **C 63 : coup de gaz au rétrogradage** en S et M, pas en C ; pontage du convertisseur dès le 2e en S/M (dès le 3e en C) ; palette pendant un passage mémorisée ; en M, un rapport par impulsion. | C 63 AMG | Coup de gaz et un rapport à la fois en M : témoignages de propriétaires ([mbworld](https://mbworld.org/forums/c63-amg-w204/245970-downshift-blip.html), [mbworld](https://mbworld.org/forums/c63-amg-w204/243963-c63-owners-can-you-downshift-multiple-gears-time-s-mode-say-5-3-a.html)). Absence en C et rapports de pontage : **supposés**. |
| **Son selon le mode** : valve d'échappement et pétarades (`exhaust`, `crackle` par position de mode). | Huracán, Aventador (STRADA discrète, SPORT la plus bruyante), RS 3 (Comfort / Dynamic), Turbo S NORMAL, C 63 en C | **Hypothèses** : je n'ai pas trouvé de description constructeur de la logique de valve de ces modèles, seulement des documents de préparateurs. Seule la Mustang (Quiet / Normal / Sport / Track, 0.7.0) suit une notice. |

### Corrections de la simulation trouvées par ces tests

- **Accélérateur en charge partielle.** Le couple suivait la pédale presque linéairement, si bien qu'à 25 % de pédale une M5 plafonnait à 10 km/h. Le remplissage dépend maintenant de l'ouverture du papillon *rapportée au régime* : une petite ouverture remplit presque les cylindres à bas régime, et il en faut bien plus à haut régime. C'est un modèle physique simplifié, pas une cartographie relevée. Pied au plancher, rien ne change. Les départs et les reprises à mi-pédale sont plus vigoureux, et les 0-100 du tableau gagnent 0,1 à 0,3 s.
- **Pontage du convertisseur (C 63).** Une fois ponté, le convertisseur ne transmettait plus de couple : à charge partielle en 3e, le moteur s'emballait et la voiture ralentissait. Ce défaut existait depuis la première version. Il ne se voyait pas pied au plancher, car le pontage s'ouvre à pleine charge.
- **Palette « + » à l'arrêt** (boîtes robotisées et DCT) : elle passait en manuel et engageait le 2e, embrayage fermé, ce qui calait le moteur. Désormais, elle fait seulement passer en manuel ; le départ se fait en 1re.

### Vérification réellement effectuée (V11)

- `GearboxLogicTest` (8 tests JVM) :
  - présélection DCT (Turbo S) ;
  - 7→6→5 par double impulsion (458) ;
  - palette maintenue (812 : 6→5→2 sans surrégime, jamais deux rapports du même arbre à la suite) ;
  - file d'impulsions (LFA : 2→3→4) ;
  - kickdown séquentiel SMG (M5 : 4→3→2) et direct 7G-Tronic (C 63 : 6→3) ;
  - coup de gaz C 63 en S et pas en C ;
  - roue libre Turbo S : NORMAL ≈ 1 160 tr/min et 106,7 km/h après 2 s pied levé, contre 2 940 tr/min et 101,6 km/h en SPORT.
- `DriveModesTest` (11), `SimScenarioTest` (8), `VisualTest`, `ScreenshotTest` : tous passent. Le tableau de performances a été régénéré.
- Captures de la ligne de télémétrie en roulage, rendues sur la JVM : `docs/captures/boites/`.
- **Non vérifié** : rien n'a été essayé sur un téléphone. Le maintien de palette (0,6 s) et la lisibilité de la ligne de télémétrie sur un petit écran restent à confirmer.

## Modes de conduite et de boîte (V10, version 0.7.0)

Dans les versions précédentes, chaque véhicule avait une liste de modes réduite à un temps de passage et à une agressivité. En 0.7.0, un véhicule décrit ses **commandes de mode réelles**, chacune comme un axe indépendant (`transmission.driveModes` dans `vehicle.json`, voir `model/DriveModes.kt` et `sim/ModeState.kt`). Chaque position d'un axe peut régler :

- le temps de passage et de coupure ;
- la stratégie des passages automatiques (régimes de passage, rapport tenu au lever de pied, rétrogradage au freinage) ;
- la dureté de l'enclenchement ;
- le manuel imposé ou le retour en automatique ;
- le passage automatique au rupteur en manuel, ou non ;
- la cartographie de la pédale d'accélérateur ;
- un plafond de puissance ;
- le seuil de l'antipatinage, ou sa désactivation ;
- le launch control ;
- le rapport de départ ;
- la valve d'échappement ;
- une vitesse maximale propre au mode.

Les règles entre commandes sont aussi décrites :

- position accessible seulement si un autre axe est dans un état donné ;
- appui long ;
- position accessible seulement à l'arrêt ;
- remise à zéro à chaque démarrage ;
- mémoire séparée D/S.

Nouveaux comportements physiques communs :

- **Antipatinage** : la simulation calcule le glissement des roues motrices quand l'adhérence (et non l'embrayage) limite le couple transmis. La coupure de couple est régulée pour tenir ce glissement autour de la consigne du mode, et le témoin ESP clignote pendant l'intervention. Quand le système est désactivé, le témoin reste allumé.
- **Pneu** : au-delà d'environ 12 % de glissement, l'adhérence décroît progressivement jusqu'à 80 % du pic. Un patinage franc fait donc perdre du temps, et l'antipatinage devient utile. *Modèle générique, non mesuré sur ces pneus.*
- **Launch control** : à l'arrêt, frein enfoncé et pied au plancher dans une position qui l'autorise, la boîte tient le régime de départ. Au relâcher du frein, l'embrayage se referme en environ 0,3 s et l'antipatinage gère la motricité. Sans launch control, frein et accélérateur à l'arrêt brident le régime à 2 500 tr/min pour protéger l'embrayage. *Ce chiffre est une hypothèse.*
- **Valve d'échappement** : niveau et brillance de l'échappement synthétisé selon la position (Mustang).

Interface :

- La console (ou le clapet des Lamborghini) garde la commande du mode principal.
- Les autres commandes (POWER, DSC, ESC, PSM, VSC, vitesse de passage, EGO, S tronic, échappement) apparaissent en touches dans le bandeau supérieur : appui court pour la position suivante, appui maintenu environ 0,9 s pour l'appui long, avec une jauge de maintien.
- Chaque changement affiche une phrase qui dit ce que fait réellement la position, ou pourquoi elle est refusée.
- Le témoin ESP est animé sur les combinés de la M5, C 63, RS 3, 992, Chiron, Mégane RS, 458/812, Mustang, Huracán et Aventador (pas sur celui de la LFA). Le Mustang affiche son mode, la Mégane la position du bouton ESP. Le manettino 812 affiche ses cinq positions.

### Ce qui est documenté, ce qui est supposé, véhicule par véhicule

| Véhicule | Ce qui est appuyé sur une source | Ce qui est supposé |
|---|---|---|
| BMW M5 E60 (SMG III) | Programmes Drivelogic D1–D5 et S1–S6 ; programme 3 à chaque démarrage ; mémoire séparée D/S (le premier passage S→D donne 3) ; S6 seulement DSC OFF, retour en 5 au rallumage du DSC ; temps de passage 20 % plus courts que la SMG II ; POWER P400 à chaque démarrage (réponse douce, environ 400 ch) / P500 ; DSC ON / MDM (plus de glissement) / OFF ; MDM désactivé au démarrage ; launch control en S6 DSC OFF ([BMW, formation technique ST505 « M Drivetrain »](https://archive.org/download/BMWTechnicalTrainingDocuments/ST505%20E60%20M5%20Complete%20Vehicle/06_M%20Drivetrain.pdf) et [« M Performance Controls »](https://archive.org/download/BMWTechnicalTrainingDocuments/ST505%20E60%20M5%20Complete%20Vehicle/07_M%20Performance%20Controls.pdf)). D1 démarre en 2e (presse). | Durées exactes de chaque programme (seul S6 ≈ 65 ms est déduit du « −20 % » appliqué aux 80 ms de la SMG II) ; régime de launch control (4 000 tr/min) ; pas de passage automatique au rupteur en S ; appui long pour DSC OFF ; le launch control réel demande aussi de pousser le levier vers l'avant (non reproduit) ; P500 Sport (via MDrive) absent. |
| Mercedes C 63 AMG W204 (7G-Tronic) | Programmes C / S / M ; C démarre en 2e ([mbworld](https://mbworld.org/forums/c63-amg-w204/665932-7g-trans-starting-2nd-gear-but-s-possible.html), [mbworld](https://mbworld.org/forums/c63-amg-w204/493543-drive-mode-d1-vs-m.html)) ; S environ 30 % et M environ 50 % plus rapides que C (communiqué C 63 AMG repris par [PakWheels](https://www.pakwheels.com/forums/t/mercedes-benz-c63-amg-2008/41196)) ; en M, pas de passage automatique au rupteur (communiqué AMG SPEEDSHIFT de la CLK 63 Black Series repris par [supercars.net](https://www.supercars.net/blog/2007-mercedes-benz-clk-63-amg-black-series)). | Durée de base en C (450 ms) ; retour automatique après 8 s quand on utilise les palettes en C/S ; touche ESP réduite à ON/OFF. |
| Ferrari 458 Speciale | Manettino SPORT / RACE / CT OFF / ESC OFF ; en RACE et CT OFF, pas de passage automatique au rupteur ; boîte en automatique au démarrage, sortie par les palettes (« Auto easy exit ») ; launch control en RACE, à l'arrêt, en manuel ([manuel 458 Italia, extraits](https://manualzz.com/doc/o/1nl15u/ferrari-458-italia-owner-s-manual-driving-the-vehicle)) ; CT OFF coupe le F1-Trac en gardant l'ESC ([manuel 488](https://www.manualslib.com/manual/1208118/Ferrari-488gt.html?page=62)). | Seuils d'antipatinage, temps de passage par position, cartographie d'accélérateur plus vive en RACE. La procédure de la Speciale est supposée identique à celle de la 458 Italia. |
| Ferrari 812 Superfast | Manettino WET / SPORT / RACE / CT OFF / ESC OFF ; RACE donne des passages plus rapides ([FerrariChat](https://www.ferrarichat.com/forum/posts/150217075)). | Même logique que la 458 (launch control en RACE, maintien au rupteur) ; réglages de WET. |
| Lexus LFA (ASG) | AUTO (bouton A/M) passe les rapports seul ; WET / NORMAL / SPORT en manuel aux palettes ; 7 vitesses de passage sélectionnables, plus rapides = plus d'à-coup ([manuel LFA](https://www.manualslib.com/manual/1352013/Lexus-Lfa.html?page=43)). | Échelle des 7 vitesses (420 → 150 ms, interpolée) ; seuils VSC/TRC par mode ; VSC OFF par appui long. |
| Porsche 911 GT3 RS (992) | Modes Normal / Sport / Track, réglages individuels seulement en Track ([Porsche Newsroom](https://newsroom.porsche.com/en/2022/products/porsche-911-gt3-rs-world-premiere-29177.html)) ; en manuel, le PDK ne passe pas seul au rupteur (forum de propriétaires). | Launch control en Sport/Track, durées de passage, PSM OFF par appui long. |
| Porsche 911 Turbo S (992) | Normal / Sport / Sport Plus ; launch control en Sport Plus ([dossier de presse 992 Turbo](https://newsroom.porsche.com/dam/jcr%3A7757e681-a388-4c41-aef4-a81fefd6813a/Presskit%20-%20Type%20992%20Porsche%20911%20Turbo.pdf)). | Wet Mode non retenu (non trouvé pour la Turbo S) ; passage auto au rupteur en manuel ; durées. |
| Bugatti Chiron | Modes EB / Handling / Top Speed ; Autobahn s'enclenche seul au-delà de 180 km/h ; Top Speed à l'arrêt avec la clé Speed Key, 420 km/h, sinon 380 km/h ([Bugatti Newsroom](https://newsroom.bugatti.com/press-releases/geneva-international-motor-show-2016), [Yahoo Autos](https://autos.yahoo.com/chiron-lock-top-speed-mode-160000202.html)) ; launch control en première, acquitté à l'écran ([Bugatti Newsroom](https://newsroom.bugatti.com/press-releases/0-400-0-km-h-in-42-seconds-bugatti-chiron-sets-world-record)). | Effets des modes sur la boîte (les sources parlent surtout de hauteur de caisse, d'amortissement et d'ESC) ; mode Lift non reproduit (pas de suspension simulée). |
| Lamborghini Aventador Ultimae (ISR) | STRADA / SPORT / CORSA / EGO personnalisable ; STRADA en automatique par défaut ([Hagerty](https://hagerty.com/media/?p=319758)) ; CORSA en manuel imposé avec les passages les plus secs ; ISR jusqu'à environ 50 ms ([Lamborghini](https://lamborghini.com/en-en/history/aventador-lp-780-4-ultimae)). | Seuils d'antipatinage, launch control en CORSA, axe EGO limité au groupe motopropulseur. |
| Lamborghini Huracán Performante (LDF) | ANIMA agit sur moteur, boîte, transmission intégrale et stabilité ([Lamborghini](https://www.lamborghini.com/en-en/history/huracan)) ; CORSA en manuel ([Autoblog](https://www.autoblog.com/2017/07/12/2018-lamborghini-huracan-performante-first-drive/)) ; en SPORT, montée automatique même en manuel (essai Tecnica, [Motor Authority](https://www.motorauthority.com/news/1137634_2023-lamborghini-hurac-n-tecnica-test-drive-review)). | Seuils, launch control en CORSA, ESC OFF par appui long. |
| Audi RS 3 8V (S tronic) | drive select comfort / auto / dynamic + programme S ; launch control avec S ou dynamic, ESC sport ou off, pied gauche sur le frein ([Audiworld](https://audiworld.com/how-tos/a/audi-a3-how-to-perform-launch-control-421098)). ESC : appui court = sport, appui long = off. | Régime de launch control (3 500 tr/min), durées, passage au rupteur en tiptronic. |
| Smart Fortwo 451 (Softouch) | Bouton A : automatique / manuel ([notice smart 451](https://moba.i.mercedes-benz.com/markets-smart/ece-row/baix/cars/smart-fortwo-ed-451/en_GB/downloads/BA_smart_451_ECE_ev_AEJ2014_en_GB.pdf)). Inchangé. | — |
| Ford Mustang GT S550 (boîte manuelle) | Modes Normal / Sport+ / Track / Drag Strip / Snow-Wet : cartographie d'accélérateur, antipatinage, direction, échappement ([AmericanMuscle](https://americanmuscle.com/s550-mustang-driving-and-steering-modes.html), [Ford Media](https://media.ford.com/content/fordmedia/fna/us/en/products/icons/mustang/2018-mustang.html)) ; échappement actif Quiet / Normal / Sport / Track. | Valeurs des cartographies, launch control en Track et Drag Strip et son régime (3 000 tr/min) ; MyMode absent. |
| Renault Mégane III RS | Bouton ESP : appui court = mode Sport (ESP/ASR actifs, seuil plus tardif, pédale plus incisive), appui long = ESP désactivé ([Planète Renault, RS Dynamic Management](https://www.planeterenault.com/1-gamme/40-technologie/5129-rs-dynamic-management-rs-monitor/), [L'Automobile Sportive](https://www.automobile-sportive.com/guide/renault/megane3rs.php)). | Seuils ; les 5 cartographies de pédale du RS Monitor ne sont pas reproduites. |

Les autres véhicules n'ont pas de commande de mode : l'antipatinage n'y est pas simulé, ce qui correspond aux modèles anciens mais pas forcément aux versions récentes équipées d'ESP de série (Clio III, 208, Golf IV…).

### Vérification réellement effectuée (V10)

Tests JVM `DriveModesTest` (11 tests, tous passent ; chiffres de la simulation, pas mesurés sur une voiture) :

- **M5** : D3 au démarrage ; S3 au premier passage en S ; S6 inaccessible DSC actif ; MDM par appui court, DSC OFF par appui long ; S6 alors disponible (65 ms) puis replié en S5 au rallumage du DSC ; retour en D3 ; D1 part en 2e ; au redémarrage, programme 3, P400 et DSC ON. 0-160 km/h : P400 10,6 s, P500 9,6 s.
- **C 63** : C part en 2e, S en 1re ; en M, la boîte reste en 1re au rupteur (3,2 s au rupteur sur 6 s pied au plancher).
- **458** : en manuel, passage automatique au rupteur en SPORT, pas en RACE. **GT3 RS** : pas de passage au rupteur en manuel.
- **Turbo S** : en NORMAL, frein et accélérateur à l'arrêt brident le régime à environ 2 430 tr/min, sans launch control. En SPORT+, launch control armé (environ 4 420 tr/min), puis 0-100 en 3,2 s (constructeur 2,7 s).
- **812** : glissement moyen des roues arrière sur 3 s pied au plancher : 13 % en SPORT (intervention de l'antipatinage), 59 % en ESC OFF.
- **Chiron** : AUTOBAHN au-delà de 180 km/h ; TOP SPEED refusé en roulant ; 380 km/h maxi hors TOP SPEED.
- **Mégane** : séquence du bouton ESP (court, court, long, court). **Aventador** : CORSA impose le manuel et refuse le retour en auto ; EGO fait apparaître son axe ; STRADA rétablit l'automatique.
- **LFA** : passage 1→2 en 0,41 s en vitesse 1, 0,14 s en vitesse 7.
- **Mustang** : 40 % de pédale donnent 0,40 d'ouverture en NORMAL et 0,26 en SNOW/WET ; launch control à environ 2 950 tr/min.

Écran de conduite rendu sous Robolectric (rendu Skia natif) pour la M5, la Mustang, la Mégane RS, la RS 3, la LFA, la 812, la C 63 et l'Aventador avec plusieurs positions de mode. Rien n'a été essayé sur un téléphone réel.

Effet sur le tableau de performances : le pilote automatique du test lâche l'embrayage franchement. Avec le nouveau modèle de pneu, ce patinage coûte de l'adhérence. Les 0-100 des boîtes manuelles sont donc plus longs qu'en 0.6.0, de 0,1 à 1 s, et ceux des voitures avec antipatinage actif par défaut aussi. La M5 part en P400 : elle n'a plus que 400 ch tant qu'on n'appuie pas sur POWER.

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

- **Moteur** : courbe de couple à pleine charge (valeurs constructeur de couple et de puissance maxi ; la forme entre ces points est reconstituée), frottements internes et pertes par pompage dépendant du régime et de l'ouverture des gaz, remplissage en charge partielle fonction de l'ouverture du papillon rapportée au régime, inertie du vilebrequin et du volant moteur, régulation de ralenti, ralenti accéléré à froid, enrichissement au démarrage, montée en température du liquide de refroidissement, frein moteur pied levé, rupteur avec hystérésis.
- **Turbo** : pression de suralimentation avec temps de réponse et seuil de régime, part de couple disponible sans pression, sifflement et soupape de décharge.
- **Démarrage** : démarreur avec couple résistant de compression (cylindre par cylindre), temps de lancement, préchauffage des diesels, calage.
- **Embrayage** : couple transmissible progressif autour d'un point de patinage propre au modèle, résolu par impulsions bornées (le moteur et la voiture échangent réellement du couple : on peut faire caler, patiner, coller).
- **Boîte manuelle** : grille réelle (rapports, emplacement de la marche arrière, verrouillage), synchroniseurs qui exigent l'embrayage, craquement, talon-pointe et double débrayage possibles.
- **Boîtes robotisées et double embrayage** : phases réelles d'un passage (coupure de couple, ouverture, sélection, réengagement), durées propres à chaque mode, coup de gaz au rétrogradage, gestion du départ arrêté, rampage, lois de passage automatiques, kickdown. En DCT, deux demi-boîtes avec présélection ; file des palettes, rétrogradage multiple palette maintenue, roue libre PDK (voir V11).
- **Automatique à convertisseur** (C63 AMG) : convertisseur de couple avec multiplication et pontage, kickdown qui saute des rapports, coup de gaz au rétrogradage en S et M.
- **Véhicule** : masse, rayon de roue calculé depuis la dimension des pneus, adhérence limitée avec report de charge, résistance au roulement, traînée aérodynamique, pertes de transmission (8 % en deux roues motrices, 11 % en intégrale), freins, limiteur de vitesse électronique des modèles bridés.

### Performances obtenues en simulation

Mesurées par le test `catalogPerformance` avec un pilote automatique simple : pédale à fond, passages au régime maxi, départ dosé à l'embrayage pour les manuelles. Ce pilote est moins bon qu'un pilote d'essai, surtout avec les boîtes manuelles, et les chiffres constructeur sont souvent obtenus avec un départ optimisé. Les écarts sont publiés tels quels. Depuis la 0.7.0, chaque véhicule roule dans le mode actif au démarrage (M5 en P400 et D3, C 63 en C, Ferrari en SPORT, Chiron limitée à 380 km/h hors TOP SPEED…), sans launch control, et le patinage coûte de l'adhérence (voir « Modes de conduite et de boîte »).

| Modèle | 0-100 simulé | 0-100 constructeur | Vitesse après 90 s | Vmax constructeur |
|---|---|---|---|---|
| Alfa Romeo 156 GTA * | 8.5 s | 6.3 s | 253 km/h | 250 km/h |
| Audi RS 3 (8V) | 4.1 s | 4.1 s | 249 km/h | 250 km/h (bridée) |
| BMW 330d (E46) | 8.6 s | 6.9 s | 248 km/h | 250 km/h (bridée) |
| BMW M5 (E60) | 5.1 s | 4.7 s | 250 km/h | 250 km/h (bridée) |
| Bugatti Chiron | 2.7 s | 2.4 s | 379 km/h | 420 km/h (bridée) |
| Citroën 2CV 6 | 41.2 s | 32 s | 109 km/h | 115 km/h |
| Dodge Viper GTS | 5.8 s | 4.1 s | 297 km/h | 296 km/h |
| Ferrari 458 Speciale * | 3.2 s | 3.0 s | 324 km/h | 325 km/h |
| Ferrari 812 Superfast * | 3.6 s | 2.9 s | 341 km/h | 340 km/h |
| Ferrari F40 | 5.2 s | 4.1 s | 318 km/h | 324 km/h |
| Ferrari Testarossa | 6.2 s | 5.8 s | 286 km/h | 290 km/h |
| Fiat 500 * | 13.9 s | 12.9 s | 161 km/h | 160 km/h |
| Ford Mustang GT (S550) | 6.2 s | 4.6 s | 249 km/h | 250 km/h (bridée) |
| Honda Civic Type R (EP3) * | 8.9 s | 6.8 s | 235 km/h | 235 km/h |
| Honda S2000 (AP1) * | 7.7 s | 6.2 s | 243 km/h | 240 km/h |
| Lamborghini Aventador LP 780-4 Ultimae * | 3.5 s | 2.8 s | 355 km/h | 355 km/h |
| Lamborghini Huracán Performante * | 3.6 s | 2.9 s | 327 km/h | 325 km/h |
| Lancia Delta HF Integrale Evoluzione II * | 7.1 s | 5.7 s | 223 km/h | 220 km/h |
| Lexus LFA * | 4.1 s | 3.7 s | 330 km/h | 325 km/h |
| Mazda RX-8 * | 7.5 s | 6.4 s | 235 km/h | 235 km/h |
| Mercedes-Benz C 63 AMG (W204) | 5.0 s | 4.5 s | 250 km/h | 250 km/h (bridée) |
| Nissan 350Z | 7.2 s | 5.9 s | 249 km/h | 250 km/h (bridée) |
| Nissan Skyline GT-R (R34) | 6.1 s | 4.9 s | 180 km/h | 180 km/h (bridée) |
| Peugeot 208 * | 10.9 s | 9.6 s | 192 km/h | 190 km/h |
| Porsche 911 GT3 RS (992) * | 3.2 s | 3.2 s | 294 km/h | 296 km/h |
| Porsche 911 Turbo S (992) * | 3.1 s | 2.7 s | 328 km/h | 330 km/h |
| Porsche Carrera GT | 4.7 s | 3.9 s | 321 km/h | 330 km/h |
| Renault Clio III * | 13.4 s | 12.6 s | 175 km/h | 174 km/h |
| Renault Clio III RS * | 8.9 s | 6.9 s | 219 km/h | 215 km/h |
| Renault Mégane III RS * | 8.5 s | 6.0 s | 256 km/h | 255 km/h |
| Smart Fortwo (451) | 13.3 s | 13.3 s | 144 km/h | 145 km/h (bridée) |
| Subaru Impreza WRX STI (GD) * | 6.5 s | 5.2 s | 257 km/h | 255 km/h |
| Toyota Supra (A80) Turbo | 7.4 s | 4.6 s | 249 km/h | 250 km/h (bridée) |
| Volkswagen Golf IV | 11.1 s | 9.0 s | 200 km/h | 205 km/h |
| Volkswagen Golf IV R32 | 7.2 s | 6.6 s | 241 km/h | 247 km/h |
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
- Antipatinage simplifié : glissement longitudinal des roues motrices seulement (pas de dynamique latérale, donc pas de différence réelle entre CT OFF et ESC OFF hors du témoin). Pas de surface de route : les modes WET/Snow adoucissent la pédale et durcissent l'antipatinage, mais le sol reste sec.
- Pas encore testé sur un appareil réel. Selon le téléphone, la latence audio et le rendu peuvent demander des réglages (taille du tampon dans `AudioEngine.kt`).
- Clé de signature de débogage : pour une diffusion publique, signer avec votre propre clé.

## Licences

- Code : à la discrétion du propriétaire du dépôt (aucune licence n'est imposée ici).
- Photos : licences libres de Wikimedia Commons, auteur et licence de chaque fichier dans [`CREDITS.md`](CREDITS.md) et affichés dans le menu.
- Polices : polices système Android.
- Sons : aucun fichier audio tiers ; tout est généré par le code de l'application.
- Les noms et marques des constructeurs servent uniquement à identifier les véhicules simulés. L'application n'est ni affiliée à ces constructeurs ni approuvée par eux.
