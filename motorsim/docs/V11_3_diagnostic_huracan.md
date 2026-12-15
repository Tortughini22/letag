# MotorSim 0.11.3 : vérification du combiné Huracán (preuves avant toute retouche graphique)

Cette note répond à une remarque : après installation de la 0.11.2 sur un téléphone, aucune amélioration
visible du combiné Huracán. **Cette version ne change aucun graphisme.** Elle ajoute un diagnostic et
supprime les replis silencieux, puis vérifie point par point la chaîne APK → code → import → rendu.

Légende : **fait** = constaté par une commande ou une capture ; **hyp.** = hypothèse non vérifiée.

## 1. L'APK 0.11.2 livré correspond-il au commit 38bb1d5 ? — oui (fait)

- `git archive 38bb1d5` a été exporté dans un dossier vierge, puis compilé (`assembleRelease --offline`).
- On a comparé le SHA-256 de chaque fichier des deux APK, hors `META-INF` (la signature) :
  103 fichiers de chaque côté, **aucune différence**.
- Empreinte de `classes.dex` : `e632e7aa…68fc` dans les deux APK.
- `dexdump` de l'APK livré : les classes `HuracanDigits`, `HuracanBeamCorsa` et `HuracanCluster` de la 0.11.2 sont présentes.
- **0.11.3** : le commit est désormais inscrit dans l'APK (`BuildConfig.GIT_COMMIT`) et affiché en mode diagnostic.
  L'APK de contrôle compilé depuis une copie propre du commit `05266ef` contient la chaîne `"05266ef044"`
  (`dexdump`), sans le suffixe `-modifié`.

## 2. Le code HuracanCluster est-il utilisé sur Android ? — oui (fait)

- `vehicles/lambo_huracan_performante/vehicle.json` déclare `"cluster": "huracan"`.
- La Huracán n'est pas dans la table `Designs` de PhotoCluster, et `ClusterRenderer.create` associe `"huracan"` à `HuracanCluster`.
- Sur l'émulateur, le panneau de diagnostic affiche `combiné HuracanCluster` (capture 08).

## 3. L'archive BeamNG importée est-elle détectée ? — oui, par le menu (fait sur émulateur)

- On a déposé le fichier de transfert (4 128 291 octets, Base64 d'un ZIP) dans *Téléchargements*.
- Chemin suivi : menu → Huracán → « importer… » → sélecteur Android.
- Résultat journalisé :
  `menu : 4128291 octets lus, 15 fichiers écrits (8/8 indispensables)`.
- Dans `/data/user/0/fr.motorsim/files/huracan_beamng/`, on trouve les 15 fichiers plus `import.txt`.
- Après chargement, le diagnostic indique :
  `chargé · 8 images, 7 pictogrammes, 34 pièces / 353 triangles`.
- Le combiné CORSA rapporte `BeamNG actif`, avec des chiffres en `glyphes du mod`.
- Incident hors MotorSim : à la première ouverture, le sélecteur de fichiers système (`com.android.documentsui`)
  a planté sur l'émulateur (`StaleDataException`). La seconde ouverture a fonctionné.

## 4. Les ressources persistent-elles après mise à jour et redémarrage ? — oui (fait sur émulateur)

| Étape | Constat |
|---|---|
| Mise à jour 0.11.2 → 0.11.3 (`adb install -r`, sans désinstaller) | acceptée : même certificat, `versionCode` 13 → 14 |
| Import par le menu (15 h 49) | 15 fichiers + `import.txt` dans le dossier privé |
| Arrêt forcé du processus, puis relance | menu « chargé » (nouveau processus) |
| Redémarrage complet de l'émulateur (`adb reboot`) | 16 fichiers toujours présents ; simulation : `chargé`, `BeamNG actif`, trace `importé le 2026-12-15 15:49` |
| Mise à jour par l'APK final (commit `85d4a3246f`) par-dessus l'import | menu « chargé » ; diagnostic : `commit 85d4a3246f`, `BeamNG actif`, même trace d'import, aucun réimport |

- Les fichiers sont copiés dans le dossier privé de l'application. Android le conserve lors d'une mise à jour signée
  avec le même certificat. Tous les APK 0.1.0 à 0.11.3 partagent le même certificat :
  SHA-256 `9056bac6…8735`.
- Ce dossier est **effacé** par une désinstallation ou par « Effacer les données ». Il faut alors réimporter.
- Le fichier `import.txt` (date, version, origine) prouve qu'un import ancien a survécu à une mise à jour.
- Risque connu : si la clé de signature changeait (environnement de compilation recréé), Android refuserait la mise à jour.
  Il faudrait désinstaller, ce qui effacerait l'import.

## 5. L'application revenait-elle silencieusement à l'ancien compteur ? — oui, en 0.11.2 (fait) ; corrigé

Reproduction sur l'émulateur :

- On installe la 0.11.2 livrée sur une installation vierge, sans import, puis on passe en CORSA.
- C'est **l'ancien combiné CORSA dessiné** qui s'affiche, sans aucun message (capture 05).
- Dans le menu, la seule indication était un petit texte gris : « Combiné CORSA du mod BeamNG : absent · importer… ».

Les replis silencieux trouvés dans le code de la 0.11.2 :

1. Sans import, `HuracanPack.data` vaut `null`, et la vue CORSA dessinée est utilisée sans avertissement.
2. Si un fichier indispensable manque, `load()` rend `null` sans dire lequel.
3. Pendant le chargement en arrière-plan, le combiné de secours est utilisé.
4. Une erreur de chargement n'est écrite que dans le journal.
5. Une erreur pendant la cuisson des images n'était pas interceptée.

**hyp.** C'est la cause la plus probable de la remarque : combiné BeamNG jamais importé sur le téléphone,
ou import perdu par une désinstallation. Le panneau de diagnostic de la 0.11.3 permet de le confirmer sur l'appareil.

Corrections apportées en 0.11.3 (aucun changement graphique du combiné) :

- **Avertissement au démarrage.** Quand la Huracán démarre sans ressources, un message visible s'affiche pendant 6 s :
  « CORSA : combiné de secours (ressources BeamNG non importées) ». Il est aussi écrit dans le journal `MotorSimDiag`.
- **Lien d'import du menu.** Sans ressources, le lien passe en orange et en plus grand. Après un import, le message détaillé indique
  les octets lus, les fichiers écrits et le nombre de fichiers indispensables trouvés.
- **Fichiers manquants.** `load()` enregistre la liste des fichiers manquants ; l'état devient « incomplet : n fichier(s) manquant(s) ».
- **Cuisson.** Une erreur de cuisson est interceptée et affichée comme raison du repli.

## 6. Les rendus Robolectric correspondent-ils au rendu d'un téléphone ? — oui sur émulateur (fait), avec réserves

- **Même chemin de rendu.** Depuis la 0.11.2, le maillage du mod est cuit une fois dans des bitmaps avec un `Canvas` logiciel,
  sur le téléphone comme dans Robolectric.
- **Opérations à l'affichage.** Sur le canevas accéléré, il ne reste que `drawBitmap`, des calques alpha, des modes `DST_IN` / `ADD`,
  `clipPath` et des filtres de couleur.
- **Constat.** Sur l'émulateur, le panneau indique `accélération matérielle`. On a comparé le combiné capturé au rendu Robolectric
  de même taille (1368 × 506 px, capture 14) : tuiles, trame, jauges latérales, chiffres et cartouches sont identiques.
  Les seules différences viennent de l'état simulé (témoins au contact, kilométrage, heure).
- **Auto-contrôle de cuisson** sur l'émulateur : tuiles 17,7 %, trame et face 69,7 %, comète 9,4 % de pixels visibles.
  Une cuisson vide (0 %) révélerait un défaut propre à l'appareil.
- **Réserves.** L'émulateur (Android 11, x86_64, rendu SwiftShader) n'est pas un téléphone réel. Le pilote GPU, la densité d'écran
  et la taille du combiné peuvent différer. **Aucun essai n'a été fait sur un téléphone réel.**
- **Cadence.** L'émulateur sans accélération matérielle tourne à 0,5–2 s par image. Les chiffres de fluidité qu'il donne ne valent rien.

## 7. Panneau de diagnostic (temporaire)

- **Activation :** appui long sur « ◀ Lamborghini » dans la simulation.
- **Emplacement :** pour la Huracán, sous le combiné.
- **Journal :** les mêmes lignes sont écrites toutes les 2 s sous l'étiquette `MotorSimDiag`.

| Ligne | Contenu |
|---|---|
| 1 | version, code de version, **commit**, release ou debug, version d'Android et API, modèle, classe du combiné |
| 2 | `rendu :` vue affichée (accueil, STRADA, SPORT, CORSA BeamNG ou **CORSA de SECOURS**, écran éteint), accélération matérielle ou canevas logiciel, tailles, nombre d'images |
| 3 | `combiné CORSA :` BeamNG actif (taille de cuisson, pixels visibles, sprites, origine des chiffres) ou **SECOURS · raison** |
| 4 | `ressources BeamNG :` état, **images décodées, pictogrammes, pièces et triangles du maillage**, durée du chargement |
| 5 | dossiers examinés et nombre de fichiers utiles trouvés dans chacun |
| 6 | `import :` dernier import de la session, trace `import.txt`, fichiers manquants |

## 8. Captures de la vérification (non versionnées)

Les captures qui montrent le combiné du mod restent hors du dépôt, comme les ressources elles-mêmes :

| Capture | Contenu |
|---|---|
| 05 | 0.11.2 sans import, en CORSA : ancien combiné dessiné, sans message |
| 07 | 0.11.3 sans import : avertissement « combiné de secours » |
| 08 | 0.11.3 sans import : panneau de diagnostic (raison du repli, fichiers manquants) |
| 11 | 0.11.3 après import : CORSA BeamNG sur l'émulateur |
| 14 | comparaison Robolectric / émulateur à 1368 × 506 px |
| 18 | APK final après redémarrage et mise à jour : CORSA BeamNG + diagnostic |

## 9. Défaut trouvé pendant la vérification et corrigé

Après le redémarrage de l'émulateur, le lien du menu restait sur « chargement… ».
Le panneau avait été construit avant la fin du chargement en arrière-plan, qui dure environ 30 s sur cet émulateur lent.
Le lien se met désormais à jour seul (commit `85d4a3246f`).

## 10. Ce qui n'est pas prouvé

- **Téléphone réel.** Aucun essai n'a été fait sur un téléphone réel. Sur l'appareil de l'utilisateur, le panneau de diagnostic
  (appui long sur « ◀ Lamborghini ») indique directement l'état ; l'avertissement de démarrage le signale aussi.
- **Cause sur le téléphone.** Que le téléphone de l'utilisateur affichait le combiné de secours reste une hypothèse.
- **Taille et rendu.** La taille réelle du combiné à l'écran et le rendu du pilote GPU du téléphone n'ont pas été mesurés.
