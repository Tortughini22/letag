# Contrôle visuel (rendus réels de l'application, version 0.8.0)

Images et vidéos calculées par le code de l'application sur la JVM (Robolectric, moteur graphique Skia natif), pas sur un téléphone. Aucun appareil ni émulateur Android n'était disponible.

- `demarrages/<véhicule>.mp4` : mise en route de chaque combiné dédié (coupé → contact → lancement → ralenti → montée en régime), 30 i/s, 480 px de large. Le contact est maintenu 2,8 s avant le démarreur pour laisser l'autotest se dérouler. `lexus_lfa.mp4` (20 i/s) montre la séquence d'éveil décrite par le dossier de presse Lexus.
- `captures/combines/<véhicule>.jpg` : planche de 6 états du combiné (coupé, contact, ralenti, régime, nuit au ralenti, nuit en régime).
- `captures/commandes/<véhicule>.jpg` : levier (point mort puis rapport engagé, grille éclairée de nuit), pédalier, contact coupé puis mis, frein de stationnement, palettes ; avec les notes de source et d'hypothèses.
- `captures/animations-commandes/<véhicule>.jpg` : pellicules, une image toutes les 50 ms. Lignes : levier relâché qui revient au point mort (ou palette), clé relâchée en DÉMARRAGE, frein qui se serre, pédale relâchée. Véhicules : Golf R32, 2CV, 458, M5.
- `captures/simulateur/<véhicule>.jpg` : écran complet du simulateur, moteur tournant, pour les 36 véhicules (refaites en 0.7.0 pour les 13 véhicules à commandes de mode).
- `captures/boites/` (0.8.0) : roulage en D avec la ligne de télémétrie de boîte sous le combiné (Turbo S : DCT, rapport 5 sur K1, 4 présélectionné ; 458 ; M5 SMG ; C 63 en plein passage 5→6).
- `captures/modes/` : commandes de mode en action (0.7.0) : M5 en P500 et MDM, Mustang en TRACK avec échappement SPORT, Mégane RS en ESP SPORT, manettino 812 en CT OFF, Aventador en EGO, RS 3 en ESC SPORT. Le nom du fichier donne le nombre d'appuis sur MODE et les commandes actionnées.
- `captures/catalogue/` : écran de catalogue et transitions entre véhicules.
- `controle/` : vidéos de la version 0.4.0 (caches START Lamborghini, combinés Huracán, Aventador, LFA).

Régénération : `./gradlew testDebugUnitTest --tests 'fr.motorsim.VisualTest.*' -Dmotorsim.flapframes=1`, puis `--tests 'fr.motorsim.ScreenshotTest.catalog' -Dmotorsim.shots=<ids séparés par des virgules>` (ce test ne rend rien sans liste de véhicules ; `id:n:axe+axe` ajoute n appuis sur MODE puis un appui sur chaque commande nommée).
