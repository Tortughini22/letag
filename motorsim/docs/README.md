# Contrôle visuel (rendus réels de l'application, version 0.5.0)

Images et vidéos calculées par le code de l'application sur la JVM (Robolectric, moteur graphique Skia natif), pas sur un téléphone. Aucun appareil ni émulateur Android n'était disponible.

- `demarrages/<véhicule>.mp4` : mise en route de chaque combiné dédié (coupé → contact → lancement → ralenti → montée en régime), 30 i/s, 480 px de large.
- `captures/combines/<véhicule>.jpg` : planche de 6 états du combiné (coupé, contact, ralenti, régime, nuit au ralenti, nuit en régime).
- `captures/commandes/<véhicule>.jpg` : levier (point mort puis rapport engagé, grille éclairée de nuit), pédalier, contact coupé puis mis, frein de stationnement, palettes ; avec les notes de source et d'hypothèses.
- `captures/simulateur/<véhicule>.jpg` : écran complet du simulateur, moteur tournant, pour les 36 véhicules.
- `captures/catalogue/` : écran de catalogue et transitions entre véhicules.
- `controle/` : vidéos de la version 0.4.0 (caches START Lamborghini, combinés Huracán, Aventador, LFA).

Régénération : `./gradlew testDebugUnitTest --tests 'fr.motorsim.VisualTest.*' -Dmotorsim.flapframes=1` puis `--tests 'fr.motorsim.ScreenshotTest.*'`.
