# Bons Space Program

![Bons Space Program cover, AI-generated promotional concept art](https://github.com/BonsUnleashed/bons-space-program/releases/download/v2.8.7.5/bons-space-program-cover-wide.png)

**Build the ship. Mind the air. Bring the crew home.**

Bons Space Program turns Cosmic Horizons, Ad Astra and Valkyrien Skies into one space game for Minecraft 1.20.1 Forge. You build a ship out of blocks, fly it out of the atmosphere and across the star system, and land it on another world. There you live by Ad Astra's oxygen and temperature rules. Fourteen worlds have their own ground, weather, gravity, ruins and wildlife, and four star systems lie between them.

**This is a beta.** It passes our automated tests on dedicated servers, with only the required mods and inside a large modpack, but it is large and new to the public. Back up your world, and please report what breaks on the [issue tracker](https://github.com/BonsUnleashed/bons-space-program/issues).

- [Wiki](https://github.com/BonsUnleashed/bons-space-program/wiki): installation, ships, every world, every creature, recipes, commands and settings
- [Releases](https://github.com/BonsUnleashed/bons-space-program/releases): the jar, the source archive and checksums

## What is in it

- **Ships**: any Valkyrien Skies ship can be a spacecraft. A rocket assembler, Air and Powerful thrusters, nuclear thrusters with Mekanism and Mekanism Generators, a gyroscope, a drag inducer, docking magnets, a gravity inducer, magnetic boots and a Bridge Console. A ship keeps every block when it lands, and cabin air travels with it.
- **Fourteen worlds**: new terrain for the Moon, Mercury, Venus, Mars and the Martian Hollows under it, Jupiter, Europa, Saturn, Uranus, Neptune, Pluto, Glacio, J-1407b and J-1900, and one new world, Dark Earth.
- **Life**: more than 80 creatures of our own with their own models, voices and behaviour. Herds, hunters, taming, working companions and mounts.
- **Places**: havens, launch sites, research balloons, fuel decks, a trail under Europa's ice, the six stations of the night post, meteor fields between the planets.
- **Survival**: Ad Astra's air and temperature in Cosmic Horizons' worlds, space stations, cargo rockets, a gas scoop, planet weather and gravity.

## Requirements

Minecraft 1.20.1 with Forge 47.4 or newer, on the server and every client.

| Required | Version |
| --- | --- |
| Cosmic Horizons | 0.0.7.3 (below 0.0.8) |
| Ad Astra | 1.15.20 or 1.15.21 |
| Valkyrien Skies | 2.4.11 (2.4.x) |
| GeckoLib | 4.7 or newer, below 5 |

Install what these need as well: Kotlin for Forge (needed by Valkyrien Skies), and Botarium, Resourceful Lib and Resourceful Config (Ad Astra). That makes 8 jars next to this one.

The upper limits are the newest versions we tested, so Forge names a mismatch instead of crashing.

Do not install Starlance or vtil next to this mod: the ships part replaces them.

The optional mods and what each adds are listed on the wiki's Compatibility page.

## Installation

1. Put the jar and its requirements in `mods` on the server and on every client.
2. Start once to write the settings files.
3. Best on a new world. This mod adds one dimension and Cosmic Horizons adds its own: a world saved with them needs both mods to load.

## Building

See [BUILDING.md](BUILDING.md). The repository holds the Java sources and every resource of the released jar.

## Credits and licence

GPL-3.0-only. See [NOTICE.md](NOTICE.md) for the full credits.

The ships part follows Starlance by Jcm, Brickyboy and Ckupen and its library vtil by zyxkad (both GPL-3.0): its block and item textures, models, Ponder scenes, guide text and translations come from Starlance, and its code was written new. Ad Astra data files are modified under the Terrarium License (MIT for data). To change the worlds of Cosmic Horizons and Ad Astra: More Structures, the jar replaces some of their data files (dimension settings, sky data, structure definitions, loot tables) with its own versions, as a data pack does; it contains none of their code, models, textures or structure templates. Everything else, including the creatures, the terrain, the plants and the sites, is our own work.

Code, data, art and text were made with AI assistance. The cover picture is AI-generated promotional concept art.
