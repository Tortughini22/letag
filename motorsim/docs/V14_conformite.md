# MotorSim 0.10.0 : état de la consigne V14 (graphismes), véhicule par véhicule

Ce document compare l'application à la consigne « MotorSim V14 — Graphismes, matériaux et animations ».
Il ne prétend pas que les 36 véhicules sont conformes : la plupart des points de la consigne demandent de
**documenter d'abord** (photo de la variante exacte, vidéo de démarrage), et ces références n'ont pas été
obtenues. Les statuts sont :

- **fait** : réalisé dans cette version et visible sur la planche du véhicule ;
- **hérité** : déjà présent avant la V14, non modifié ;
- **hyp.** : présent, mais forme, couleurs ou durées supposées faute de référence ;
- **à faire** : non réalisé ou non conforme, en général faute de référence.

Les planches `docs/captures/v14/<véhicule>.jpg` montrent, pour chaque véhicule, OFF, contact, moteur tournant
de jour et de nuit, chaque position du mode principal et l'extinction. Ce sont des **rendus JVM**
(Robolectric), pas des captures d'appareil, et des images fixes : comme le dit la consigne, une photo fixe ne
prouve pas une animation. Aucune vidéo n'a été filmée pour cette version.

## Points communs aux 36 véhicules

| Exigence | Statut |
|---|---|
| Combiné centré en haut | **fait** : le combiné occupe 20 à 80 % de la largeur, centré. |
| Frein en bas à gauche, accélérateur en bas à droite, sans embrayage fictif | **fait** : le pédalier est scindé en deux vues. Embrayage puis frein en bas à gauche, accélérateur seul en bas à droite. Les automatiques n'ont pas d'embrayage. |
| Commande de transmission au-dessus de l'accélérateur | **fait** : levier, grille ou console dans la colonne droite, au-dessus de l'accélérateur. |
| Palettes isolées, sans volant | **fait** : palettes de part et d'autre du combiné ; aucun volant n'est dessiné. |
| Aucun élément ne masque un autre | **fait** : contrôle automatique (`FrameCostTest`) sur 5 véhicules, et contrôle visuel des 36 rendus. Le message passager a désormais sa propre bande entre le combiné et les pédales. |
| Aucun halo décoratif | **fait** pour les jauges colorées à côté des pédales, supprimées. **à faire** : relire tous les éclairages des boutons un par un. |
| Pédales de forme et de texture propres | **hérité** : forme, matière, motif et articulation par modèle. Quand la référence manque, les motifs sont supposés. |
| Capturer OFF, contact, jour/nuit, chaque mode, extinction | **fait** en rendus JVM (planches). **à faire** : vidéos des gestes complets. |
| Fluidité à deux doigts | Vérifiée en V12 sur émulateur avec deux doigts sur un même pédalier. Refait en V14 avec deux vues séparées : « doigts posés 2 », pédale 68 % et frein 95 % en même temps ([capture](captures/emulateur/v14_multitouch_frein_accel.jpg)). Émulateur sans accélération : la latence n'est pas jugée. |

## Par véhicule

| # | Véhicule | Fait en V14 | Hérité / hyp. | À faire (références manquantes) |
|---|---|---|---|---|
| 01 | Huracán Performante | Disposition ; cache START en bas au centre, entre les pédales | Écrans SPORT et CORSA d'après les photos V6 ; cache hexagonal rouge ; sélecteur ANIMA rouge | **STRADA reprend la composition SPORT**, ce que la consigne interdit ; aucune source sur l'écran STRADA ([recherche](https://www.tweaktown.com/news/35970/lamborghini-huracan-digital-dash-is-powered-by-nvidia/index.html) sans résultat sur ce point). Écran d'accueil et autotest d'après vidéo ; pédalier exact. |
| 02 | Aventador Ultimae | Disposition | STRADA, CORSA et accueil d'après les photos V6 ; touches STRADA/SPORT/CORSA/EGO | SPORT et EGO non documentés (affichage hyp.) ; vidéo de démarrage ; cache ouvert. |
| 03 | LFA | **La bague ne bouge plus au toucher du cadran.** Elle se déplace par un pavé de commande isolé du volant, comme le décrit la [notice LFA](https://www.manualslib.com/manual/1291566/Lexus-Lfa.html?page=118) : menu affiché, compteur principal décalé à droite | Éveil séquentiel du compte-tours (durées hyp.) ; sélecteur de marche arrière à tirer | Forme exacte du pavé (hyp.) ; vérifier sur vidéo l'ordre de la chorégraphie des jauges. |
| 04 | Carrera GT | **Pommeau en bois lamellé** : plis clairs et foncés d'épaisseur variable, joints de colle, fil orienté, vernis. Ce n'est plus une boule brune. | Clé à gauche ; grille 6 rapports ; trois pédales | Nombre de plis et essence : la consigne parle de bois lamellé ; seul [un vendeur de pièces](https://www.suncoastparts.com/product/SKUCGTKNOB.html) cite du hêtre. Cadrans, pédales et vidéo de départ à documenter. |
| 05 | 458 Speciale | Disposition | Pont LAUNCH/R/AUTO ([Ferrari](https://www.ferrari.com/en-US/auto/genuine/458-italia/carbon-fiber-bridge)) ; manettino ; ENGINE START | Couleur de cadran Speciale, positions exactes du manettino et écrans VDA. |
| 06 | 812 Superfast | Disposition | Manettino WET à ESC OFF | Écrans propres à la 812 (le combiné reprend la structure de la 458) ; menus de performance. |
| 07 | M5 E60 | Disposition | Levier SMG R/N/D-S ±, touche Drivelogic à barres ; POWER, DSC | Échelle km/h et °C confirmée ? Zone de régime variable selon la température (règle non vérifiée) ; EDC et M non dessinés. |
| 08 | 911 GT3 RS (992) | Disposition | Levier PDK spécifique (pas celui de la Turbo S) ; Normal/Sport/Track | Track Screen, rotatifs du volant et leurs menus ; commande de démarrage exacte. |
| 09 | 350Z | Disposition | Trois cadrans ambre, clé dans le Neiman | Graduation européenne et témoin REV à vérifier. |
| 10 | C 63 AMG W204 restylée | Disposition | MCT ; levier et lettres rétroéclairées à côté du soufflet ; C/S/S+/M/RS | Neiman électronique ou KEYLESS-GO : clé conservée (hyp.) ; inscriptions standard vs Edition 507. |
| 11 | Mustang GT S550 2018 | Disposition | Combiné numérique ; modes NORMAL à SNOW/WET ; bouton START | Compositions Normal/Sport/Track du combiné 12 pouces non documentées ; basculeurs métalliques. |
| 12 | Civic Type R EP3 | Disposition | Trois cadrans blancs ; levier manuel 6 rapports | Levier placé haut sur la planche (EP3) non représenté comme tel ; pédales à vérifier. |
| 13 | Clio III RS | Disposition | Compte-tours jaune, afficheurs rouges ; bouton START | Témoin de changement de rapport RS à vérifier. |
| 14 | S2000 AP1 | Disposition | Arc numérique 0–9, jauges C/H et E/F ; clé puis ENGINE START | Aspect allumé exact (la photo V6 est éteinte) ; balayage à confirmer. |
| 15 | Viper GTS 1996 | Disposition | Bloc principal et quatre jauges auxiliaires blanches ; clé, sans bouton START | Disposition réelle du bloc principal (seules les jauges auxiliaires sont photographiées) ; passage imposé 1–4. |
| 16 | 156 GTA | Disposition | Deux puits, éclairage rouge, trois jauges ; clé | Graduations de face ; repose-pied perforé non dessiné. |
| 17 | Testarossa | Disposition | Veglia, chiffres orange ; grille ouverte 5 rapports ; clé | Variante F113 européenne vs 512 TR non tranchée. |
| 18 | Supra A80 | Disposition | Variante manuelle sans PRND ; clé | Pommeau Getrag et graduations turbo à confirmer. |
| 19 | Skyline R34 GT-R | Disposition | Cadrans analogiques, jauge de suralimentation | **Écran MFD séparé, ses pages et ses boutons : non réalisés.** |
| 20 | RS3 8V restylée | Disposition | Virtual Cockpit (composition hyp.) ; levier S tronic ; drive select | Vues RS authentiques de la 8V facelift. |
| 21 | Chiron | Disposition | Grand cadran 500 km/h, écrans latéraux ; EB / HANDLING / TOP SPEED | **Lift et Autobahn absents ; Speed Key non dessinée**, comme sélecteur et console exacts. |
| 22 | Impreza STI GD | Disposition | Combiné, clé | Année exacte, DCCD (commande et indicateur) non réalisés. |
| 23 | Mégane III RS 265 | Disposition | Jaune / vitesse / LCD bleu ; bouton START ; ESP/SPORT | RS Monitor ; finition de base vs Trophy. |
| 24 | 911 Turbo S (992.1) | Disposition | Petit sélecteur PDK et bouton P ; rotatif ; écrans latéraux | **Mode Wet absent** ; commande de démarrage à gauche (forme exacte) ; Sport Response. |
| 25 | F40 | Disposition | Veglia, grille ouverte, pédales percées | Procédure de démarrage exacte (bouton supposé). |
| 26 | Delta HF Integrale Evo II | Disposition | Bloc rectangulaire, aiguilles jaunes ; clé | Graduations de face. |
| 27 | Golf IV TDI 130 | Disposition | Combiné Golf IV diesel, afficheur rouge ; préchauffage ; pédales caoutchouc | Écran central selon finition. |
| 28 | 208 PureTech 110 | Disposition | i-Cockpit 2D, BVM6 | Année et finition exactes ; Stop & Start. |
| 29 | Clio III dCi 85 | Disposition | Cadrans diesel 6 000 ; préchauffage ; BVM5 | Clé ou carte selon finition. |
| 30 | 330d E46 | Disposition | Deux grands cadrans, afficheur orange ; préchauffage | Économètre à confirmer. |
| 31 | Fiat 500 1.2 | Disposition | Compteur concentrique, deux aiguilles | Bouton CITY non dessiné. |
| 32 | Golf IV R32 | Disposition | Bloc R32 sans PRNDS (BVM6) | Pommeau et pédales R32 réels. |
| 33 | RX-8 | Disposition | Compte-tours central, vitesse numérique | Combiné exact de la 231 ch ; pommeau à motif rotatif. |
| 34 | 2CV6 | **Levier « parapluie »** : la tige sort de la planche de bord vers le conducteur. Tirer approche le pommeau, pousser l'éloigne, le côté fait pivoter la tige. Plus de repères sur la planche (le schéma est sur le compteur). | Jaeger rectangulaire avec schéma de grille ; tirette de frein | Cadran français (la photo V6 est en mph) ; **tirette de starter non réalisée**. |
| 35 | Smart Fortwo 451 | Disposition | Cadran blanc 160, LCD ; levier R-N-A/M | Clé sur la console près du levier (elle est dans la colonne gauche). |
| 36 | VéloSoleX 3800 | **Zone centrale redessinée** : roue avant (rayons qui tournent avec la vitesse), fourche, bloc moteur au-dessus de la roue (carter, cylindre à ailettes, réservoir), phare à l'avant, galet strié qui tourne avec le moteur. Le bloc pivote : relevé, galet décollé ; abaissé, galet sur le pneu. **Plus aucun texte dans la vue.** | Décompresseur, pédalage, poignées de frein et de gaz | Proportions sans relevé (hyp.) ; vidéo du relevage. |

## Ce qui n'a pas été fait, globalement

- Aucune nouvelle photo ou vidéo de référence n'a été obtenue : les points « rechercher / documenter » de la
  consigne restent ouverts pour la plupart des véhicules.
- Pas de vidéo des gestes (clapet à 0°, mi-course, butée…) pour cette version.
- Pas d'essai sur téléphone réel.
