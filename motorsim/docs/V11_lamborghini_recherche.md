# MotorSim 0.11 — Huracán Performante et Aventador LP 780-4 Ultimae : recherche, réutilisation, refonte

Ce document résume la recherche de code et de ressources graphiques menée avant de redessiner les deux
Lamborghini, ce qui a pu être réutilisé (presque rien), puis ce qui a été redessiné et sur quelle base.
Les faits documentés sont accompagnés de leur source. Les hypothèses sont marquées **(hyp.)**.

## 1. Sources officielles

| Source | Ce qu'on y trouve | Réutilisable ? |
|---|---|---|
| [lamborghini.com — Software licenses](https://www.lamborghini.com/it-en/software-licenses) | Avis générique sur les logiciels libres embarqués. Le code source se demande par formulaire, sur support physique, à prix coûtant. Aucun composant, aucun modèle nommé, pas de mention de Qt ni de NVIDIA. | Non |
| [License and copyright information](https://www.lamborghini.com/it-en/software-licenses/license-and-copyright-information) | Listes de licences pour Revuelto MY24/25, Urus MY26 et Temerario MY27 seulement. Rien pour la Huracán ni pour l'Aventador. Les liens de téléchargement n'étaient pas visibles depuis cet environnement. | Non |
| [erWin (Lamborghini)](https://lamborghini.erwin-store.com/erwin/showHome.do) | Licences ODIS payantes pour ateliers, abonnement serviceinformation.lamborghini.com requis. Pas de manuel public. Le service ferme le 16/12/2026. | Non |
| [TweakTown](https://www.tweaktown.com/news/35970/lamborghini-huracan-digital-dash-is-powered-by-nvidia/index.html), [Jalopnik](https://jalopnik.com/the-lamborghini-huracan-is-the-real-first-use-of-audis-1570346055) | Le combiné Huracán est un TFT de 12,3" piloté par un NVIDIA Tegra 3, dérivé du « virtual cockpit » Audi. | Information seulement |
| [Huracán Performante (lamborghini.com)](https://lamborghini.com/en-en/history/huracan-performante) | « In CORSA mode, the tachometer and gear indicator are clearly visible in the center. » | Information seulement |
| [Aventador LP 780-4 Ultimae (lamborghini.com)](https://www.lamborghini.com/en-en/history/aventador-lp-780-4-ultimae) | Modes STRADA, SPORT et CORSA, plus EGO personnalisable. | Information seulement |

**Conclusion :** aucun code, aucun fichier graphique et aucune séquence d'animation officiels ne sont publiés pour ces deux combinés.

## 2. Reproductions et projets tiers

| Source | Constat | Licence / réutilisation |
|---|---|---|
| [RealDash gallery](https://realdash.net/gallery.php) : « Supercar 1 » (vidéo [zuo6h7RMSuA](https://www.youtube.com/watch?v=zuo6h7RMSuA)) | Tableau « inspiré » Aventador/Huracán, payant. | Propriétaire : les [conditions RealDash](https://realdash.net/terms_of_use.php) interdisent la copie. Non réutilisé. |
| Vidéo [YAGxdYbQ5C0](https://www.youtube.com/watch?v=YAGxdYbQ5C0) (« RealDash - Lamborghini Aventador SV custom dashboard ») | Arc jaune de type CORSA. Aucun téléchargement trouvé. | Non réutilisé |
| [OverTake 75938](https://www.overtake.gg/downloads/lamborghini-inspired-simhub-dash.75938/) | Page refusée (HTTP 403) depuis cet environnement : contenu non lu. | Inconnue |
| [GitHub topic « lamborghini »](https://github.com/topics/lamborghini) | Aucun dépôt de combiné ou d'IHM. On y trouve des visionneuses 3D (beztao01/gallardo, apuroop-busetty/threejslambo, sans licence affichée) et un SVG de profil de SVJ (ctimothe/lamborghini-svj-svg). | Rien d'utile pour un combiné |
| Tableaux de course : [Huracán GT3 EVO2 SimHub](https://www.racedepartment.com/threads/sim-hub-dashboard-lamborghini-huracan-gt3-evo2.258796/), [OverTake GT3 pack](https://overtake.gg/downloads/simhub-dash-studio-gt3-dashboard-pack.18845) | Écrans de voitures de course, pas les combinés de route. | Non pertinents |
| QML / Qt | Aucun tableau Lamborghini en QML trouvé. Il n'existe que les [démonstrations génériques de Qt](https://doc.qt.io/QtForMCUs/quickultralite-automotive-example.html). | Non |
| 3D : [Sketchfab « Centenario interior (SDC) »](https://sketchfab.com/3d-models/lamborghini-centenario-interior-sdc-8cbb2e5e456542f582ef20d9df37fa89) | Habitacle dérivé de l'Aventador, sous licence CC-BY, mais le téléchargement demande un compte. | Non téléchargé |
| 3D : [Blender Market — Aventador](https://blendermarket.com/products/lamborghini-aventador) | Le modèle a une pièce « Start button cover » séparée. | Payant : non utilisé |

**Analyse des vidéos image par image : pas faite.** Le téléchargement des vidéos YouTube a été refusé dans cet
environnement, et les pages de lecture renvoient une page anti-robot. Seules les miniatures publiques et les
métadonnées (oEmbed) ont été lues. Les chronologies d'animation ci-dessous sont donc des **hypothèses**.

**Ressources réutilisées :** seulement les polices libres déjà présentes, sous licence OFL : Michroma, Exo 2 Italic et Barlow.
Aucun logo n'est dessiné. Les noms de modèles apparaissent en texte simple.

## 3. Références visuelles utilisées

Ce sont les photographies du dossier V6 fourni par l'utilisateur. Elles ne sont pas publiées dans ce dépôt public, faute de licence connue :

- **Huracán**
  - Habitacle Performante Spyder en carbone forgé : palette R, touches P/M, ANIMA, clapet.
  - Vue SPORT (interface japonaise).
  - Vue CORSA.
  - Clapet START ENGINE STOP dans son entourage en aluminium.
- **Aventador Ultimae**
  - Vue CORSA (deux clichés).
  - Bandeau STRADA/SPORT/EGO/CORSA et clapet.
  - Vue STRADA.
  - Écran d'accueil AVENTADOR ULTIMAE.

Toutes les proportions ont été **estimées à l'œil** sur ces photos. Aucune cote constructeur n'a été utilisée.

## 4. Ce qui a été redessiné en 0.11

### Aventador Ultimae — combiné (`ui/cluster/AventadorCluster.kt`)

- **STRADA / SPORT / EGO**
  - Bague « crénelée » : cercle interrompu de redans réguliers, comme sur les photos.
  - Bande graduée : graduation bleue fine, hachures rouges serrées dans la zone rouge.
  - Chiffres en Michroma (police libre proche du dessin réel, pas la police d'origine).
  - Rapport en Exo 2 italique, en contour.
  - Index rouge, ailes lumineuses qui s'estompent vers les bords, halo bleu et tunnel en perspective.
- **CORSA**
  - Grand arc crénelé avec le « 5 » au sommet, et lueur ambre jusqu'à l'index.
  - Grand rapport rouge en contour, « A »/« M », « ESC CORSA ».
  - Croix d'accéléromètre en trapèzes autour de « G ».
  - Odomètre souligné d'un trait terminé en biais.
- **Accueil** — image fixe de référence ; chronologie **(hyp.)** :
  - le tunnel s'éclaire depuis le point de fuite ;
  - la couronne se trace depuis le bas des deux côtés ;
  - les ailes s'étirent ;
  - AVENTADOR se resserre ;
  - le liseré tricolore part du centre ;
  - ULTIMAE apparaît.
- **Changement de mode** (animation originale, **hyp.**) :
  - l'ancienne vue grossit et s'efface pendant que la nouvelle arrive de plus petit ;
  - le tunnel accélère, avec un éclair bleu au point de fuite.

### Aventador Ultimae — console (`ui/LamboTunnel.kt`)

- **Bandeau de modes** : laqué noir en hexagone allongé, incliné comme sur la photo. Les noms sont placés comme sur la photo :
  - STRADA en bas à gauche ;
  - SPORT en haut ;
  - EGO en bas au milieu ;
  - CORSA en haut à droite.
- **Mode actif** : rétroéclairé en rouge, avec un bref éclat au changement.
- **Touches d'extrémité** : anguleuses, gauche = mode précédent, droite = mode suivant. Elles s'enfoncent avec un ressort.
- **Ce qui disparaît** : les quatre touches de mode génériques de la version 0.10, ainsi que le petit basculeur dessiné à côté du clapet (il faisait doublon).
- **R et A/M** : deux touches de la console, comme le rapportent les essais [Parkers](https://parkers.co.uk/lamborghini/aventador/review/interior) et [Carsales](https://www.carsales.com.au/editorial/details/lamborghini-aventador-s-2017-review-108001/). Leur forme et leur position ne sont pas visibles sur les photos reçues **(hyp.)**.
- **P** : la touche est conservée pour la simulation **(hyp. : non confirmée sur l'Aventador)**.

### Huracán Performante — combiné (`ui/cluster/HuracanCluster.kt`)

- **SPORT**
  - Fond noir.
  - Lunette blanche à reflet lavande.
  - Chiffres en Exo 2 italique, rapport jaune en contour.
  - Panneau gauche bleu clair avec la voiture vue de dessus (dessin d'interprétation).
  - Panneau « Car » avec un profil en coin d'interprétation : ce n'est pas l'image d'origine.
- **CORSA**
  - Tuiles en relief, environ 2,5 par millier de tr/min : anthracite éteintes, argent allumées, rouges dans la zone rouge.
  - Filet intérieur cranté autour de chaque chiffre.
  - Grand rapport orange étroit, en contour.
  - Emblème G ailé, avec les valeurs 0.0 autour.
  - Panneaux latéraux bleu clair, jauges à traits obliques avec zone rouge et index rouge oblique.
- **Changement de mode ANIMA** (animation originale, **hyp.**) : la nouvelle vue se découvre par alvéoles hexagonales qui naissent au centre, avec un liseré de la couleur du mode sur le front de l'onde (0,7 s).

### Huracán Performante — commandes (`ui/LamboTunnel.kt`, `ui/LamboStartView.kt`)

- **Palette R**
  - Lame facettée, pliée en pale, flancs chromés, lettre R sur la face supérieure inclinée.
  - Elle sort d'une fente cerclée de chrome, dans un cadre laqué noir bordé de deux rails chromés qui convergent vers le pare-brise.
  - On la tire : elle bascule vers le conducteur (la face supérieure se présente, l'ombre s'allonge), puis revient seule sous son ressort.
- **Touches P et M** : en quinconce (P en haut à gauche, M en bas à droite), capuchons anguleux biseautés, lettre rétroéclairée et témoin ambre.
- **ANIMA** : basculeur rouge laqué dans son boîtier, sur la branche basse du volant en carbone forgé, avec la jante en Alcantara à surpiqûres jaunes. Le nom du mode gravé à côté est une **aide d'interface**, absente de la voiture.
- **Clapet START**
  - Cache affiné : plus haut que large.
  - Rouge métallisé à paillettes.
  - Entourage en aluminium satiné clair (il était gris foncé auparavant).

## 5. Ce qui n'est pas vérifié

- Les chronologies exactes des animations : accueil, changements de mode, extinction. Aucune vidéo n'a pu être analysée.
- Les vues EGO et SPORT de l'Ultimae : aucune photo reçue. Elles reprennent la composition STRADA avec un autre accent **(hyp.)**.
- La vue STRADA de la Huracán : seule une description d'essai a été trouvée.
- La forme exacte des touches R/A/M/P de l'Aventador.
- La disposition des menus des panneaux centraux.

## 6. Contrôle

- **Rendus JVM (Robolectric)**, pas des captures d'appareil :
  - `docs/lamborghini/*.jpg` ;
  - vidéos `docs/videos/combine_huracan.mp4` et `docs/videos/combine_aventador.mp4` (séquences éteint → accueil → contact → modes → régime → extinction, 20 images/s).
- **Tests** : `ConsoleTest.aventadorTunnelStripAndKeys` et `ConsoleTest.huracanTunnelLeverKeysAndAnima` vérifient que chaque commande dessinée envoie la bonne commande à la simulation.
- **Pas d'essai sur appareil réel.** Le rendu sur téléphone n'est pas vérifié.
- Les planches de comparaison photo / rendu existent en local mais ne sont pas publiées, car les photos ne sont pas sous licence libre.
