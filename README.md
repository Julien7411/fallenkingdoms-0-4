# FallenKingdoms (Paper 1.21.11)

Plugin Fallen Kingdoms : 4 royaumes (rouge, bleu, vert, jaune), chacun défend un cœur.
Le dernier royaume debout gagne.

## Compiler avec GitHub
1. Créer un dépôt GitHub et y envoyer tout ce dossier.
2. Onglet **Actions** > workflow **Build** > attendre le ✔ vert.
3. Télécharger l'artefact **FallenKingdoms** (contient `FallenKingdoms.jar`).
4. Mettre le .jar dans le dossier `plugins/` du serveur Paper 1.21.11 et redémarrer.

## Mise en place
/fk setbase <royaume>   (placez-vous au centre de la base)
/fk setheart <royaume>  (regardez le bloc qui sera le cœur)
/fk random              (ou /fk join <royaume>)
/fk start

## Modes
- **FK Normal** : sans cœur, avec **salle des coffres**. Jours de 20 min, PvP jour 2, Nether jour 3, assauts jour 5, End jour 7.
  Un royaume tombe quand tous les coffres de sa salle sont détruits (par un ennemi, pendant les assauts).
  Mise en place : `/fk addchest <royaume>` en regardant chaque coffre (les coffres collés sont ajoutés ensemble).
- **FK Rapide** : avec cœur (`/fk setheart`). Jours de 5 min, PvP jour 2, Nether jour 3, assauts jour 4, End jour 5.
/fk mode <normal|rapide>  ou  /fk start rapide
Tout est modifiable dans plugins/FallenKingdoms/config.yml

## Map (500 x 500)
1. Mettre le dossier de la map (ex. `andhora_violette`) à la racine du serveur, à côté de `world`.
2. Vérifier `map.world` et `map.size` dans config.yml (500 = zone de 500 x 500 blocs).
3. En jeu : `/fk map tp`, aller au centre de la map, `/fk map center`.
4. Poser les bases et coffres/cœurs DANS ce monde (`/fk setbase`, `/fk addchest`...).
La bordure est appliquée au démarrage du serveur et à chaque `/fk start`.

## Générer la map 500 x 500 (aucun téléchargement)
`/fk map generate` crée le monde `map.world` (s'il n'existe pas déjà) avec :
- terrain à collines, lacs, plages, arbres chêne + cerisiers roses, fleurs violettes, minerais (pas de grottes) ;
- 4 châteaux aux coins (rouge, bleu, vert, jaune) avec salle des coffres souterraine (10 coffres), cœur et spawn ;
- une arène centrale violette et des chemins reliant les châteaux ;
- la bordure 500 x 500 appliquée automatiquement.
Tout est enregistré : il reste `/fk random` puis `/fk start`.

## Utiliser une map existante (ex. Fallen Kingdoms IX)
Dossier de la map à la racine du serveur, `map.world` = nom du dossier, `map.size` adapté à sa taille,
puis `/fk map tp`, `/fk map center`, et poser bases/coffres/cœurs avec les commandes /fk.

## Portail depuis le spawn du FFA vers la map FK (même serveur)
1. Se placer 4 blocs devant l'endroit voulu, face à lui, puis `/fk portal set`.
   (7x7 blocs sont dégagés et remplacés : choisir un endroit libre.)
2. Marcher dans le portail : téléportation immédiate au spawn de la map FK.
3. `/fk hub` ramène au spawn du FFA. `/fk portal remove` retire le portail.
Les règles FK (PvP, scoreboard, Nether/End) ne s'appliquent que dans le monde `map.world`,
le FFA n'est donc pas impacté. Pas de portail pendant une partie FK en cours (sauf admins).

## Bases "vrai FK" : zones 25 x 25 (sans château) ou château + cœur
- `/fk map generate zone` (par défaut) : bases simplement délimitées (ligne de blocs de la couleur du royaume + 4 bornes),
  petit socle pour le cœur, salle des coffres souterraine scellée.
- `/fk map generate chateau` : château complet avec cœur.
- Sur une map déjà générée : `/fk map rebuild zone` (retire les châteaux) ou `/fk map rebuild chateau`.
- Protection : hors partie les bases sont verrouillées ; en partie les membres construisent chez eux.
  Un ennemi ne peut JAMAIS casser un bloc à la main dans une base : seule la **TNT** la détruit,
  et il ne peut y poser que de la TNT, à partir du jour des assauts (avant : base totalement protégée, explosions comprises).
  Le cœur et les coffres de la salle des coffres résistent aux explosions : on les détruit à la main (coffres) ou en frappant (cœur).
- La taille se règle avec `base-size` (25 par défaut) dans config.yml.

## Se téléporter sans portail du Nether
- Le portail du FFA (`/fk portal set`) n'utilise plus de portail du Nether : cadre en obsidienne qui pleure + particules.
  Si vous aviez l'ancien, faites `/fk portal remove` puis `/fk portal set`.
- `/fk spawn` téléporte n'importe quel joueur au spawn de la map FK, `/fk hub` le ramène.

## Règles inspirées des Fallen Kingdoms de Siphano
- **Victoire (mode normal)** : toute l'équipe attaquante doit se trouver dans la salle des coffres ennemie pendant
  `capture-seconds` (60 s) ; le décompte se remet à zéro si un attaquant sort/meurt ou si un défenseur vivant est dedans.
  La salle est détectée automatiquement autour des coffres enregistrés (`/fk addchest`). Les coffres ne se cassent pas
  (ni à la main, ni à la TNT) ; en assaut on peut les ouvrir pour piller.
- **Salle enterrée** : de 1 à 20 blocs sous le spawn du royaume (vérifié au `/fk start`).
- **Pose de blocs** : hors de sa base, uniquement TNT, torches, panneaux, seaux d'eau/lave (pas d'eau/lave chez l'ennemi).
  Dans une base ennemie : on ne casse rien à la main, on y pose seulement TNT (à partir des assauts), torches, panneaux.
- **Perles de l'Ender** interdites pour entrer dans une base ennemie.

## Caverne géante + salle des coffres construite par les équipes
- **Une seule caverne immense** sous toute la map (de -238 à +238), comme dans les FK de Siphano : **aucune entrée en surface**,
  on y accède en creusant (ou à la TNT). Sol vallonné (y ~12-23), plafond irrégulier (y ~35-50) toujours sous la surface,
  piliers et masses rocheuses, lacs de lave dans les creux. `/fk map caves` indique la hauteur de la caverne sous vos pieds.
- **Ressources** : la roche autour de la caverne, piliers compris, contient ~12 % de minerais (charbon, fer, cuivre, redstone,
  or, lapis, diamant, émeraude), bien visibles dans les parois.
- Plus de salle préconstruite sous les bases : **chaque équipe construit la sienne** (comme dans les vrais FK de Siphano).
  Il suffit de poser des coffres/tonneaux sous terre dans sa base (1 à 20 blocs sous le spawn) : ils sont enregistrés
  automatiquement. On peut les déplacer jusqu'aux assauts. Sans salle construite, la capture se fait sur le spawn.
  La caverne s'arrête à y=50 maximum, sous la zone où les équipes cachent leur salle.
- Il faut régénérer la map (supprimer le dossier du monde puis `/fk map generate`) pour en profiter.

## Utiliser la map téléchargée Fallen Kingdoms IX (dossiers FK9, FK9_nether, FK9_the_end)
1. Serveur arrêté, envoyer les TROIS dossiers à la racine du serveur (à côté de `world` et `plugins`), sans les renommer.
2. config.yml : `map.world: FK9` et `map.size` = taille réelle de la map.
3. Redémarrer. Le plugin charge FK9, puis FK9_nether et FK9_the_end s'ils existent, et relie leurs portails
   (Nether : coordonnées /8 ou x8 ; End : plateforme d'obsidienne en x=100, z=0). Les règles FK (PvP, jours du Nether/End,
   scoreboard) s'appliquent aux trois mondes.
4. `/fk map tp`, `/fk map center`, puis `/fk setbase <royaume>` au centre de chaque base.

## Phases, scoreboard et bases 30 x 30
- Mode normal : PvP jour 2, Nether jour 4, assauts jour 7, End jour 7 (modifiable dans config.yml, section `modes`).
  Le scoreboard d'attente affiche ces jours ; une fois la partie lancée il indique ON ou le jour d'ouverture de chaque phase,
  et `/fk start` les annonce dans le chat.
- `/fk setbase <royaume>` : la base est un carré de 30 x 30 blocs centré sur votre position (c'est aussi le spawn du royaume).
  Son contour est affiché en particules de la couleur du royaume aux joueurs proches (`base-outline` pour désactiver).
  La taille se change avec `base-size`.

## Pause, reprise et remise à zéro
- `/fk stop` met la partie en PAUSE (chrono figé, PvP et bases verrouillés) ; l'état (jour, royaumes, cœurs, joueurs éliminés)
  est enregistré, même si le serveur redémarre. `/fk start` reprend là où on s'était arrêté.
  Après une partie terminée, `/fk stop` ramène simplement au salon.
- `/fk backup` : sauvegarde la map (FK9 + Nether + End) dans plugins/FallenKingdoms/backups. Une sauvegarde est faite
  automatiquement au premier `/fk start` si aucune n'existe : c'est l'état "du début".
- `/fk reset confirm` : tout recommencer. Les joueurs sont sortis de la map, la partie est effacée et la map est restaurée
  depuis la sauvegarde (constructions perdues). Équipes et bases (/fk setbase) sont conservées.
  `/fk reset confirm sansmap` ne remet à zéro que la partie, sans toucher à la map.
- Tables de craft : posables partout hors des bases ennemies. Mode normal : PvP jour 2, Nether jour 3, End jour 5, assauts jour 7.
