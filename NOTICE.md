Bons Space Program - GPL-3.0-only

Source, wiki and issues: https://github.com/BonsUnleashed/bons-space-program

This mod merges our earlier space mods (ships, life support, round planets, planet terrain, planet life and sites,
cargo and stations, the alien creatures) into one jar.

The ships part replaces Starlance (https://github.com/jcm236/Starlance, GPL-3.0, by Jcm, Brickyboy and Ckupen) and the
library it bundles, vtil (https://github.com/LiterMC/Vtil, GPL-3.0-or-later, by zyxkad). Its Java code was written new; its behaviour follows those mods, and these files come from Starlance 2.0.1 under GPL-3.0: block and item
textures, block and item models and blockstates, particle definitions, Create Ponder schematics, the Patchouli guide text
and the translations. The thruster particle textures are our own (Starlance's were Cosmic Horizons' frames).

Ad Astra (Terrarium Earth, "Terrarium License": files under data/ are MIT, everything else All Rights Reserved): this jar
modifies some of its data files (planet biomes, advancements, loot tables, recipes, tags, the Moon dungeon and Venus
structure templates incl. a correctly named copy of dungeon/moon/libary.nbt); MIT notice: Copyright (c) Terrarium Earth,
permission granted under the MIT License, provided "as is", without warranty of any kind. builtin/no_ad_astra, read only when
Ad Astra is not installed, is written from the same data files (biomes, features, loot tables, recipes, tags), with this mod's
blocks in place of Ad Astra's. The code, block models, textures and names that go with it are our own; none of Ad Astra's are in this jar.

FastNoiseLite (https://github.com/Auburn/FastNoiseLite, MIT License): the crater fields of a game without Ad Astra
(bons/spaceprogram/standin/Craters) compute the same noise. Copyright (c) 2020 Jordan Peck (jordan.me2@gmail.com), Copyright (c)
2020 Contributors, under the MIT text at the end of this file.

Cosmic Horizons and Ad Astra: More Structures are All Rights Reserved. This jar contains none of their code, models,
textures, sounds or structure templates. To change their worlds it replaces some of their data files with its own
versions at the same paths, as a data pack does. Those versions keep what the game needs of the originals: for Cosmic
Horizons the dimensions and dimension types, the sky data (cosmic_data), a block tag and a block loot table; for
Ad Astra: More Structures its structure definitions and loot tables. The textures at Cosmic Horizons' paths (Earth by
day and night, the Earth block, Moon sand) are our own drawings. The black hole shader at its path is rewritten and
keeps the inputs and a few helper lines of the original. Their planet biomes are changed through biome modifiers,
their dungeon templates through run-time template extras (data/bons_space_program/template_extras), their loot also
through loot modifiers of ours.

Lithostitched (https://github.com/Apollounknowndev/lithostitched, MIT License) by Apollo: the worldgen edits (remove
structure set entries, set pool element processors, add template pool elements), the delegating structure and its
placement conditions, the block swap, condition and set block structure processors and the codec helpers in
bons/spaceprogram/worldedit are ported from Lithostitched 1.4.11, under this licence:
MIT License
Copyright (c) 2023 Apollo
Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated
documentation files (the "Software"), to deal in the Software without restriction, including without limitation the
rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit
persons to whom the Software is furnished to do so, subject to the following conditions:
The above copyright notice and this permission notice shall be included in all copies or substantial portions of the
Software.
THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE
WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR
COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR
OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

Code, data, art and text were made with AI assistance.
