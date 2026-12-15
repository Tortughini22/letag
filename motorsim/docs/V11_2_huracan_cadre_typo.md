# MotorSim 0.11.2 : Huracán, cadre noir, chiffres Lamborghini, transitions

La base de la 0.11.1 est conservée : la vue CORSA est rendue avec le maillage et les textures du mod BeamNG que
l'utilisateur importe sur l'appareil. Cette version ne touche ni à la simulation mécanique, ni au son, ni aux
commandes. Seul le combiné de la Huracán change (`HuracanCluster`, `HuracanBeamCorsa`, nouveau `HuracanDigits`).

**Rappel sur les droits.** Aucun fichier du mod, aucun rendu ni aucune vidéo faits avec ces fichiers n'est versionné
ni livré dans l'APK. Les formes dérivées (chiffres, halos, images précalculées) sont recalculées sur l'appareil à
partir des fichiers importés.

**Comparaison annoncée.** La comparaison « vraie Huracán, ancienne version, nouvelle version » n'a pas été
reçue : aucun fichier de ce type n'était dans les pièces jointes. Les corrections suivent donc la liste écrite.

## Corrections demandées

| Demande | Ce qui a été fait | Statut |
|---|---|---|
| Agrandir le combiné | Proportions 2,70 au lieu de 2,9, soit celles de la zone du combiné dans l'écran de conduite. La façade occupe environ 90 % de la largeur, au lieu d'environ 72 %. | fait |
| Vrai encadrement noir, courbes et profondeur | Le gros cadre gris anguleux est supprimé. La visière noire épouse désormais la forme de l'écran. Elle comprend quatre couches : un bandeau d'Alcantara noir, une paroi intérieure (noire sous la visière, plus claire en bas), une lèvre de plastique noir brillant avec un reflet fin, et une ombre portée. La forme de l'ouverture est décrite juste après le tableau. | fait, forme = hyp. |
| Typographie Lamborghini, chiffres de vitesse | Voir « Chiffres Lamborghini » plus bas. | fait, voir limites |
| Luminosité des segments métalliques | Les tuiles éteintes sont éclaircies (×1,42 et léger décalage) et l'éclairage des tuiles allumées est rééquilibré (×2,05). | fait, réglage = hyp. |
| Contour orange lumineux du rapport engagé | Le liseré rouge de la texture devient orange : G' = 0,5·R + 0,5·G, le gris et le noir sont inchangés. Un halo s'y ajoute : l'alpha vient de la saturation, il est flouté par réduction puis agrandissement filtrés et ajouté en mode additif. À l'engagement, une bouffée dure 0,35 s. | fait |
| Lisibilité des jauges latérales | Sur la façade, une courbe par pixel relève seulement les tracés clairs (libellés, graduations, hachures). Le fond reste noir, sans rectangle visible. | fait |
| Superpositions à 11,8 s et 13,2 s | La transition alvéolaire se fait désormais en deux temps de 0,4 s. D'abord, des alvéoles noires recouvrent l'ancienne vue. Ensuite, la nouvelle vue se découvre sur fond noir. Les deux vues ne sont jamais visibles ensemble. De plus, toutes les pièces du mod sont précalculées en images : le rendu se fait par drawBitmap, qui respecte toujours la découpe. Sur Robolectric, drawVertices ne la respectait pas, ce qui faisait déborder le bandeau. | fait, vérifié image par image |
| Changement de rapport (vérifié image par image) | L'ancien et le nouveau chiffre se superposaient pendant environ 0,1 s. Désormais, l'ancien s'éteint en 0,07 s, puis le nouveau apparaît en 0,13 s avec un léger zoom. | corrigé |
| Bandeau CORSA qui masque le rapport | Supprimé. Il cachait le rapport pendant 1,6 s à chaque retour en CORSA, et le mot « CORSA » est déjà imprimé en rouge à côté du 10 dans la façade du mod. | retiré |

### Forme de l'ouverture

Elle est relevée sur la texture de référence de l'archive (`Huracan_compteur_circulaire_texture_originale.png`) :

- partie centrale haute ;
- épaules obliques ;
- ailes latérales plus basses ;
- coins inférieurs chanfreinés.

Elle est élargie juste assez pour contenir la façade CORSA. Cette forme reste une hypothèse : elle vient d'une texture de jeu, pas d'une photo cotée.

## Chiffres Lamborghini (`HuracanDigits`)

L'atlas CORSA ne contient les chiffres 0 à 10 qu'à environ 19 px de haut, trop peu pour un tracé net. Les grands
chiffres de rapport du mod (`huracan_display.png`, environ 80 px, masque `huracan_display_opo.png`) sont dans la
même écriture : italique anguleuse à pans coupés.

**Construction sur l'appareil, à chaque chargement :**
1. **Chiffres 1 à 7 et lettres P, R, N, A.** Pour chaque rangée, on prend la plus grande composante connexe du masque dans la colonne centrale, puis on la dilate d'un pixel pour garder l'antialiasing.
2. **Inclinaison.** Elle est mesurée sur le bord gauche du « 1 » (moindres carrés) : environ 0,30 px par pixel de hauteur. Tous les glyphes sont redressés.
3. **9** : le 6 tourné de 180°. Une rotation conserve l'inclinaison d'un italique.
4. **8** : la boucle du 6 retournée verticalement, posée sur la boucle du 6 (barre médiane commune), puis ramenée à la hauteur des autres chiffres.
5. **0** : le bas de la boucle du 6 retourné en haut, avec les fûts prolongés.
6. **« : », « . », « - »** : des parallélogrammes de la graisse et de l'inclinaison mesurées.
7. Les glyphes sont réinclinés, avec une chasse fixe comme sur un affichage de vitesse.

**Limites.** Le 0, le 8 et le 9 sont une reconstruction (hyp.) : le mod ne les contient pas en grand. Sans les
fichiers du mod, MotorSim revient à la police libre Exo 2 italique.

Ces chiffres servent pour :

- **en CORSA** : vitesse, odomètre, autonomie, heure, température, chrono, V MED, V MAX et g ;
- **en SPORT et STRADA** : graduations du compte-tours, rapport (lettres comprises), vitesse, heure, autonomie, température et odomètre.

## SPORT et STRADA

L'écart de qualité avec le CORSA vient du fait que la vue CORSA s'appuie sur une vraie façade texturée, alors
qu'aucune ressource équivalente n'a été trouvée pour SPORT et STRADA. Voir la recherche ci-dessous.

Ce qui a été repris des ressources disponibles :

- le même cadre noir ;
- les mêmes chiffres Lamborghini ;
- les pictogrammes des témoins du mod (`decals_gauges_*` : frein de stationnement, batterie, moteur, ESC) à la
  place des pictogrammes vectoriels, quand le pack est importé.

La disposition reste celle des photos de référence V6 (img002, img003). La texture de référence circulaire de l'archive
montre une variante de SPORT (heure à gauche, voiture vue de dessus à droite). Elle ne fait qu'environ 110 px de
diamètre pour le compte-tours, donc elle est trop petite pour être utilisée telle quelle, et on n'a pas basculé
la disposition sur cette seule image.

## Recherche de ressources de jeux (SPORT, STRADA, Aventador Ultimae)

| Source | Contenu | Utilisable ? |
|---|---|---|
| [modland : Aventador (BeamNG) v5.80](https://www.modland.net/beamng.drive-mods/cars/lamborghini-aventador-30.html), [version bêta](https://www.modland.net/beamng.drive-mods/cars/lamborghini-aventador-beta.html) | Variantes Ultimae / SVJ annoncées avec des « compteurs différents » | Licence inconnue. La page est protégée par un contrôle anti-robot (non lisible d'ici). À importer par l'utilisateur s'il possède le mod, comme pour la Huracán. |
| [RaceDepartment : SimHub Huracán GT3 EVO2](https://www.racedepartment.com/threads/sim-hub-dashboard-lamborghini-huracan-gt3-evo2.258796/), [ACC CDS](https://www.racedepartment.com/downloads/acc-cds-complete-dash-set.24736/updates) | Écrans de la voiture de course GT3 | Ce n'est pas l'écran STRADA/SPORT de la voiture de route. |
| [Assetto Corsa : Huracán Performante (Kunos)](https://xgamingserver.com/tools/assetto-corsa/car/ks_lamborghini_huracan_performante) | Contenu officiel du jeu | Non redistribuable. |
| [GTA V : Huracán Performante](https://www.gta5-mods.com/vehicles/2018-lamborghini-huracan-performante-add-on-replace) | Mod de véhicule | Modèle probablement extrait d'un autre jeu : écarté. |

Aucune ressource SPORT, STRADA ou Ultimae à la fois fidèle et de licence claire n'a été trouvée. Rien n'a été
téléchargé depuis ces pages.

## Vérifications faites

- **Rendus Robolectric** à 1920 px de large (`VisualTest.huracanBeam`) :
  - contact ;
  - ralenti ;
  - montée à 8 600 tr/min ;
  - passage de rapport ;
  - nuit à 4 200 tr/min ;
  - CORSA → SPORT à 0,2 s et 0,5 s, puis SPORT établi ;
  - SPORT → CORSA à 0,3 s et 0,6 s, puis CORSA établi ;
  - STRADA.
- **Vidéo pleine définition** (1920 × 710, 30 images/s) et **planches de toutes les images** des deux transitions et
  du passage de rapport, regardées une à une. Elles restent hors du dépôt, car elles contiennent les textures du mod.
- **Compilation et tests JVM.**
- **Non fait :** aucun essai sur un appareil réel. Le rendu Robolectric n'est pas représentatif du filtrage des textures sur un vrai GPU.
