# MotorSim 0.11.1 — Combiné CORSA de la Huracán à partir des ressources BeamNG fournies par l'utilisateur

Cette version ne change que l'affichage du combiné de la Huracán Performante, dans la vue CORSA (mode ANIMA 3).
La simulation mécanique, le moteur audio, les autres véhicules et les commandes sont inchangés. Il y a une seule
exception : un lien d'import sur la fiche Huracán du menu.

## 1. Ce que l'utilisateur a fourni

L'utilisateur a fourni `Huracan_transfert_Claude.txt`, qui contient une archive ZIP encodée en Base64. Une fois
décodée, l'archive contient 43 fichiers : des extraits d'un mod Huracán pour BeamNG.drive, avec les notes
`A_LIRE_EN_PREMIER.txt` et `LISEZ_MOI_Claude.md`. Les fichiers exploités sont les suivants.

| Fichier | Contenu | Usage dans MotorSim |
| --- | --- | --- |
| `gauge.dae` (COLLADA, Z vers le haut) | 18 nœuds : façade `huracan_gauge` (195 triangles), aiguille `huracan_needle_rpm` (48), quadrilatères des rapports `huracan_display{P,R,N,1…7,D,L}`, témoins `huracan_decals_gauges_2`, variante MPH, écran éteint | Géométrie de la vue CORSA, sans la variante MPH ni l'écran éteint |
| `INT_Display.png` + `gauge_opcaity_new2.png` | Atlas 1024² : façade, tuiles en relief, treillis des tuiles, bandeau CORSA, avec leur masque d'opacité | Façade, tuiles et treillis |
| `INT_Display_new.png` | Variante de l'atlas : bande de l'aiguille et bandeau bleu des voyants | Aiguille et voyants bleus |
| `rpm_red.png` | Bandeau des voyants en rouge | Voyant de régime maximal |
| `gauge_opcaity.png` | Masque des pictogrammes essence et feux | Pictogrammes |
| `huracan_display.png` + `huracan_display_opo.png` | Une rangée par rapport : « PRN1234567A » avec le rapport engagé en grand | Chiffres de rapport |
| `decals_gauges_*.png` | Pictogrammes des témoins : batterie, frein, moteur, ESC, feux de route, pneus, clignotants | Témoins |
| `main.materials.json`, `materials.cs` | Correspondance matériaux → textures, émissivité, seuils d'alpha | Lus pour l'analyse, non embarqués |
| Extrait JBeam `scintilla_interior_extrait_compteurs.jbeam.txt` | Aiguille du compte-tours : `baseRotation x 112,7`, `rotation y −0,011`, `offset −3500`. `glowMap` des voyants `huracan_rpm_1…4` | Analyse (voir § 3) |
| `display.lua` (bCDDL 1.1) | Rapport engagé → nœud `disp_*` affiché | Même logique réécrite en Kotlin : une rangée de texture par rapport |
| `rpmlight.lua` (crédité RAIDERSKY) | Voyants allumés à 4 500, 7 500, 8 000 et 8 500 tr/min | Mêmes seuils, réécrits en Kotlin ; aucun code Lua n'est embarqué |

Les fichiers web `gauges_screen.*` servent l'écran générique de BeamNG (navigation, etc.). Ils ne sont pas
utilisés. L'écran « éteint » (`gauge_off.*`) n'est jamais lu, car il porte le logo de la marque.

## 2. Licences et diffusion : pourquoi les fichiers ne sont pas dans le dépôt

Le README de l'archive indique ceci :

> « Aucune licence générale de réutilisation n'a été identifiée… Vérifier les droits sur les graphismes et le
> modèle avant intégration ou publication, y compris si le dépôt MotorSim est public. Cette extraction est
> destinée à l'inspection, non à une redistribution publique du mod. »

Le dépôt MotorSim est public. En conséquence :

- **Rien de l'archive n'est versionné ni livré dans l'APK** : ni texture, ni maillage, ni coordonnées extraites,
  ni script.
- Les rendus et la vidéo faits avec ces textures sont des œuvres dérivées. Ils ne sont pas versionnés non plus et
  ont été remis à l'utilisateur hors du dépôt.
- **L'application lit les fichiers de l'utilisateur sur son appareil** (`ui/cluster/HuracanPack.kt`), à partir
  de deux sources :
  1. **Import** depuis le menu : fiche Huracán → « Combiné CORSA du mod BeamNG : … · importer… ». Le sélecteur
     de documents d'Android ouvre le ZIP ou le `.txt` Base64. Seuls les fichiers utiles sont extraits, à plat
     (aucun chemin de l'archive n'est suivi), dans le dossier privé de l'application.
  2. **Dépôt manuel** dans `Android/data/fr.motorsim/files/huracan_beamng/`, soit les fichiers eux-mêmes,
     soit le ZIP ou le `.txt`, que l'application importe au lancement.
- Sans ces fichiers, la vue CORSA dessinée par MotorSim en 0.11.0 reste utilisée.
- `display.lua` est sous **bCDDL 1.1**. `rpmlight.lua` ne porte qu'une mention « credits RAIDERSKY », sans
  licence. MotorSim n'en reprend pas le code, seulement deux faits :
  - une rangée de texture par rapport ;
  - quatre seuils de régime.

## 3. Comment le maillage est exploité

**Lecture.** `HuracanPack.parseDae` lit le COLLADA avec l'analyseur XML d'Android :
- positions, jeu d'UV 0 et matrices des nœuds ;
- triangles ramenés dans le repère du cadran, avec pour origine l'axe du nœud `huracan_needle_rpm`.

**Plan du cadran.** Toutes les pièces, sauf l'aiguille, sont dans un plan incliné : `y ≈ −0,43·z + c`, soit
environ 23°.
- Les hauteurs sont « dépliées » par √(1 + a²), avec la pente `a` estimée à chaque chargement sur la façade.
- L'axe X est inversé, puisque le cadran est vu du siège.
- Contrôle : une fois dépliées, les tuiles forment un anneau quasi circulaire, de rayon 0,093 à 0,118 m. Ce sont
  les mêmes rayons que la bande de l'aiguille (0,095 à 0,119 m).

**Rôles des triangles de la façade**, déterminés d'après la zone d'atlas qu'ils échantillonnent :
- façade, avec sa fenêtre en arc transparente au-dessus des tuiles ;
- tuiles en relief ;
- treillis des tuiles ;
- bandeau « CORSA ». Dans le mod, il est posé hors de l'écran (X > 0,2 m).

**Ordre des calques.** Il est lu dans les décalages des pièces le long de la normale du cadran : façade
−3,7 mm, treillis −5,6 mm, tuiles −10,2 mm. Les tuiles sont donc derrière la fenêtre de la façade.

**L'aiguille.**
- C'est une bande de 131°. Son dégradé est radial (blanc au bord extérieur, noir à l'intérieur) et non le long
  de la bande, ce qui a été vérifié sur les pixels.
- Une petite pièce porte le trait rouge.
- Dans le fichier, elle est exportée dans un plan vertical. C'est BeamNG qui la redresse à l'exécution
  (`baseRotation`). Elle est donc projetée sans dépliage.

## 4. Choix et écarts (hypothèses)

- **Éclairage des tuiles (écart assumé).** Dans BeamNG, la bande de l'aiguille est opaque (alpha test) et cache
  les tuiles. MotorSim s'en sert comme **masque de lumière** :
  - les tuiles éclairées sont les tuiles de l'atlas éclaircies ×2,7, découpées par la luminance de la bande
    (relevée ×2,2) ;
  - le relief est conservé et les tuiles rouges restent rouges ;
  - cela correspond à la photo de l'écran réel fournie en V6 (img004), où les tuiles sont blanches de 0 jusqu'à
    l'aiguille.
- **Loi angle / régime (mesurée).** Elle est relevée sur les chiffres de l'atlas, dans le rendu déplié :
  - « 0 » à 149,8°, « 5 » à 90,5°, « 10 » à 31,3°, soit −11,85° par 1 000 tr/min ;
  - le JBeam donne −0,011°/tr/min (soit −11°), autour d'un axe que BeamNG redresse : la valeur n'a pas été
    reprise telle quelle ;
  - le trait rouge est corrigé de +1,5°, mesuré sur un rendu, car il n'est pas exactement centré dans son
    quadrilatère.
- **Odomètre figé.** L'atlas porte un odomètre « 000350 » figé. Il est recouvert par un morceau de plaque
  brossée vierge, prélevé à droite du pictogramme essence, et le vrai kilométrage est écrit par-dessus.
- **Valeurs vivantes** ajoutées par MotorSim, en italique Exo, sur les plaques et dans les champs laissés vides :
  - vitesse, odomètre, heure, autonomie, température extérieure ;
  - chrono « GIRO ATTUALE » (temps depuis le démarrage) ;
  - V MED, V MAX et g longitudinal.

  Le champ « GIRO MIGLIORE » reste vide : il n'y a pas de tours chronométrés dans MotorSim. Les emplacements ont
  été relevés sur le rendu déplié de référence.
- **Jauges hachurées** (huile, pression, essence, eau). Dans le mod, les hachures sont statiques. Ici, elles
  s'éclaircissent jusqu'à la valeur. Les sens sont ceux des graduations : eau de 130 à 50, de droite à gauche.
- **Voyants de régime.** Seuils de `rpmlight.lua` ; le bandeau rouge clignote au-delà de 8 500 tr/min. *Hyp.* :
  ce bandeau est une idée du mod, sa présence sur la voiture réelle n'est pas vérifiée.
- **Rapport.** Une rangée de `huracan_display` par rapport, comme `display.lua`. Le changement de rapport se fait
  en fondu-zoom de 0,18 s. *Hyp.* : l'animation réelle n'a pas été relevée image par image.
- **Bandeau CORSA.** Pièce du mod placée hors de l'écran. Il apparaît 1,6 s à la place du rapport quand on passe
  en CORSA. *Hyp.* : animation de MotorSim, non relevée sur la voiture.
- **Témoins.** Contrôle des ampoules contact mis : batterie et moteur jusqu'au démarrage ; ESC, pneus, feux de
  route et clignotants pendant 4,5 s. Ensuite, chaque témoin suit l'état simulé (frein à main, ESC coupé ou
  antipatinage actif, réserve, feux).
- **Inchangé.**
  - vues STRADA et SPORT : l'archive ne fournit que des captures de référence, pas de géométrie ;
  - accueil « HURACÁN » ;
  - transition alvéolaire entre modes ;
  - balayage de l'aiguille au contact (la comète fait le tour 0 → 10 → 0).

## 5. Contrôle effectué

- Rendus Robolectric (`VisualTest.huracanBeam`, avec `-Dmotorsim.huracanDir=<dossier des fichiers>`) :
  - contact avec contrôle des ampoules ;
  - ralenti ;
  - montée en 1re jusqu'à 8 600 tr/min ;
  - passage en 2e ;
  - nuit à 4 200 tr/min ;
  - retour en CORSA (bandeau) ;
  - séquence à 20 images/s.
- Position mesurée sur un rendu : le trait rouge à 4 200 tr/min tombe à 1,5° de la cible avant correction, puis
  sur la cible.
- Sans les fichiers, le test ne fait rien : ils ne sont pas dans le dépôt.
- **Non testé sur un appareil réel.** L'import par le sélecteur de documents n'a pas été exercé hors de la
  compilation.
- Le rendu matériel d'Android (`drawVertices` avec `BitmapShader`, `saveLayer` + `DST_IN`) relève d'API
  standard, mais n'a été vérifié qu'avec le rendu logiciel de Robolectric.
