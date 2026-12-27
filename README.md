# Origins

Origins lets players choose a species when they join a world. Each origin comes with its own strengths, weaknesses, and playstyle. You can play as a wall-climbing Arachnid, a Nether-immune Blazeborn, an aquatic Merling, or one of several other species. Every origin is built entirely from [Apoli](https://github.com/0vergrown/Apoli) powers and data.

> This branch is `NeoForge-1.21.1`, for NeoForge on Minecraft 1.21.1. It requires [Apoli](https://github.com/0vergrown/Apoli).

## Branches

Each Minecraft version and mod loader combination has its own branch:

| Branch                                                                         | Loader   | Minecraft |
|--------------------------------------------------------------------------------|----------|-----------|
| [`Fabric-1.20.1`](https://github.com/0vergrown/Origins/tree/Fabric-1.20.1)     | Fabric   | 1.20.1    |
| [`Fabric-1.21.1`](https://github.com/0vergrown/Origins/tree/Fabric-1.21.1)     | Fabric   | 1.21.1    |
| [`NeoForge-1.21.1`](https://github.com/0vergrown/Origins/tree/NeoForge-1.21.1) | NeoForge | 1.21.1    |

## Origins

Origins includes 12 species by default. Each one is defined through Apoli data, so data packs can easily change their theme, add to them, or replace them entirely.

| Origin        | Flavor                                                                             |
|---------------|------------------------------------------------------------------------------------|
| Human         | A regular human. Your ordinary Minecraft experience.                               |
| Merling       | A natural inhabitant of the ocean, not built for long stretches on land.           |
| Arachnid      | Climbs walls and traps foes in webbing, making it a natural hunter.                |
| Blazeborn     | A descendant of the Blaze, naturally immune to the dangers of the Nether.          |
| Avian         | Lost the ability to fly long ago, but can still glide gracefully from place to place. |
| Phantom       | Half-human, half-phantom. Can switch between forms.                                |
| Feline        | Cat-like grace: always lands on its feet, and creepers steer clear.                |
| Elytrian      | At home flying through open skies, but uncomfortable in tight, low spaces.         |
| Enderian      | Born of the Ender Dragon. Tall and able to teleport, but takes damage from water.  |
| Shulk         | Related to the Shulker, with shell-like skin for protection.                       |
| Buzzborne     | Half-bee, half-human. Can fly, gather honey and extract the essence of flowers.    |
| Slimekin      | Humanoid slime race. Bounces around and splits in half.                            |

## Features

- Origin layers sort origins into separate layers that players choose from independently, such as a species layer and a class layer. Each layer has its own selection rules, data pack merge and replacement behavior, and conditions for when it can be chosen.
- The choose-origin screen is a grid with search, sort and pages. A classic layout that shows one origin at a time is in the config. The artwork changes with the calendar date and includes seasonal themes by default.
- Badges are small icons on power tooltips that point out things like a bound keybind, a crafting recipe unlock or an extra note.
- The Orb of Origin is a craftable or obtainable item that lets players change their origin whenever they want.
- The built-in randomizer gives a player a new origin on death, after sleeping or through a command, and a lives counter can set how many lives a player gets before it starts. It needs no separate add-on.
- Origin transfer steals, gives or copies origins between players through data packs or commands.
- Origin choices sync to every client when a player joins, including players who connect after a session has started.
- The `/origin` commands get, set, check and randomize origins and layers, or open the choose-origin screen directly.

## License

The A/O License. See [`LICENSE`](LICENSE) for the repository copy. The canonical, always-current version is available on the [Handbook](https://0vergrown.github.io/Handbook/license).
