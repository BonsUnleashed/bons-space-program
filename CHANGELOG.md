# Changelog

## 2.21.0 (beta), 2026-12-31

Ad Astra is optional now. Your ships get an engine for every stage, a nuclear drive that runs in a closed loop, airlocks, a garden deck and rovers. The Moon has caves, nineteen more rare places wait out there, and on some of the derelict ships somebody is still aboard.

Make a backup of your world first, then update the server and every client together.

### Check before you fly

- **Keep Cosmic Horizons at 0.0.7.3,** and Create: Clockwork at 0.5.6 if you use it. The newer 0.1 versions of Cosmic Horizons are a rewrite that this mod does not support yet, and Clockwork 0.5.7 is not supported yet either. An app that updates every mod at once fetches them, and then Forge stops at the start.
- **The small Nuclear Thruster is gone.** Placed ones turn into air, and the item disappears from chests. The big one, the Heavy Nuclear Thruster, stays.
- **The Heavy Nuclear Thruster has all its ports at its back now.** Steam goes in at the white port in the middle, spent steam comes out at the blue ports at the corners, and liquid oxygen goes in at the green ports at the edges. A ship that fed it from another side needs new pipes.
- **Ad Astra's rockets carry people only between a planet and its own moon, and to the space stations of the two.** To the other planets of Cosmic Horizons you fly a ship of your own. Cargo rockets go everywhere as before. The setting `ad_astra_crews_to_other_planets` brings the old menu back.
- The Moon's caves and the new places appear only in chunks that nobody has visited yet.

### Ad Astra is optional

- With it, everything else plays as before. Without it, this mod keeps the air itself and brings its own Oxygen Distributor, ores and building blocks, and every ship part and machine has a recipe without it. Space stations, cargo rockets with their pads and flight cards, and Lunarian trades need Ad Astra.
- Ad Astra goes on the server and on every client, or on none of them. Botarium, Resourceful Lib and Resourceful Config were only needed by Ad Astra.
- A world can go from one to the other, after a backup. Without Ad Astra its blocks, items and machines become this mod's or Cosmic Horizons' own. Its rockets, landers and creatures are gone then, and what you built on Ad Astra's own planets is out of reach until you put it back.

### New: engines

- **Launch Engine.** 300 kN from liquid fuel and liquid oxygen. There is no titanium in it, so you can build it before your first trip to the Moon.
- **Jet Engine.** 150 kN for very little fuel, and no oxygen to carry. It needs air: it works on Earth, on Dark Earth and in the Nether, not in space or on the other planets.
- **Maneuvering Thruster.** Four small jets on one block, for turning and docking.
- **Solid Booster.** 900 kN from one nozzle, with up to eight casings behind it. Once it is lit, nothing stops it.
- **Heavy Rocket Engine.** A 3×3×3 engine with 10,000 kN from hydrogen and oxygen, without a reactor.
- The Helm also flies the propellers and gas thrusters of Create: Clockwork.

### New: a nuclear drive in a closed loop

These need Mekanism and Mekanism Generators.

- **Steam Regulator.** It sits on a port of a fission or fusion reactor. The engines get their steam first, a turbine gets the rest, and the spent steam flows back into the reactor. An idle ship hardly burns fuel.
- The Helm and the Bridge Consoles show the reactor's heat, burn rate, water, waste and fuel. An alarm sounds aboard when something is wrong, and a fission reactor can be stopped from the bridge.
- **Overdrive.** With liquid oxygen the Heavy Nuclear Thruster pushes half as hard again.

### New: living on board

- **Fuel for the way home.** The Regolith Furnace melts oxygen out of the dust of the Moon and Mercury. The Sabatier Unit makes methane and oxygen on Mars and Venus. The Ice Melter brings up water from frozen ground, and the Electrolyser splits water into hydrogen and oxygen.
- **Garden deck.** The plants in a cabin give oxygen. An Algae Tank gives much more, and a Water Recycler wins water back from the crew's breath.
- **Airlocks.** Pressure Doors shut by themselves when a room springs a leak. With an Airlock Panel, two doors and a small room become an airlock. The Safety Line holds you while you work outside.
- **Rovers,** with the mod Trackwork. The Helm drives a ship on wheels or tracks, a Rover Drive gives it power, and Headlights light the way. Dock a rover in the hold and take it along.
- **Bearing Antenna and Bearing Scope.** They show the direction a signal comes from: something adrift in deep space, a landing pad or another ship. Take two bearings, and the lines cross where it is.

### New: out there

- **Caves under the Moon.** Six kinds, with six animals of their own. One rare hunter lives down there too.
- **Nineteen more rare places** to find: on the Moon, Venus, Mars, Europa, Saturn, Pluto, Glacio, J-1900 and Dark Earth, and in open space. Three of them are derelict ships.
- Nearly every older site was rebuilt: the havens, the stations of the night post, the research balloons and fuel decks, the wrecks, and the twelve rare places of the last version. What already stands in your world stays as it is.

### Repaired

- Two ships docked to each other got a hard knock at full speed in space when the server stood still for a moment, for example while it saved the world. They fly on calmly now, and no ship is held back any more where space has not loaded yet.
- When the server stood still for a little more than a second while a ship flew at full speed, whoever walked its deck could be left behind in space. The crew stays aboard now.
- On a ship at full speed a click on a chest, the Helm or any other block was lost now and then, mostly in creative mode and at the rear end of the ship. Those clicks arrive now.
- The launch pads of the havens were nine pads on top of each other. In new chunks each one is a single pad.
- The buckets of the liquid gases were all white. Each one shows the colour of its gas now.
- The Explorers' Manual showed two empty recipes when Mekanism was not installed.
- With `removed_dimension_namespaces` set, a ship parked on one of the removed planets stopped the server at every start. The ship waits there now, and players who logged out there wake up at their bed or at the world spawn.
- The deep rock of the Moon shone in the dark. It is as dark as the cave around it now.
- At the black hole the lamps of your own ship left bright scratches across the glowing disc. The bent light shows only the sky now.

This is a beta. Please report problems on the [issue tracker](https://github.com/BonsUnleashed/bons-space-program/issues).

## 2.14.0 (beta), 2026-12-29

You can sit down and fly now. This update adds a pilot's seat with an autopilot, engine flames and sounds, and twelve rare places to find. It also repairs many faults of the first release.

Make a backup of your world first, then update the server and every client together.

### Check your ships

- In the first release every thruster of a ship pushed like the last one: in the same direction and at the same place. That is repaired, so a ship now flies the way its engines really point. A ship you built before may handle differently, so test it before a long trip.
- In new worlds the planets are four times as far apart, so trips take longer. A world that has already been to space keeps its distances. An operator can change them with `/spaceprogram worlds space_size`, after a backup.

### New: flying

- **Helm.** A pilot's seat with a flight computer. It finds the thrusters and gyroscopes of the ship by itself, and you fly with the movement keys and the mouse, without redstone. Ships without a Helm work as before.
- **Navigator** (N at the Helm). Pick a planet, a Landing Beacon or a Docking Port, and the ship flies there by itself while you walk around on board.
- **Rocket mode** (R at the Helm). For ships with one big engine, with a ball on the screen that shows which way the ship points.
- **Landing Beacon and Docking Port.** Mark a landing pad by name, or join two ships.
- **Parts for your own cockpit.** Flight Stick, Throttle Lever, Cockpit Switch, Cockpit Gauge, Channel Adapter and Channel Tuner.

### New: to see and to hear

- Engine flames that change with the air around them and light up the hull and the ground.
- Sounds for engines and machines, music and a quiet background in space, and an alarm when the fuel runs low. Each has its own setting.
- Without a shader pack, every world with air has its own sky colours now.
- Bridge Consoles side by side join into one large display, and the Star Map Table shows the star system with your ship in it.

### New: out there

- Twelve rare places to find: on the Moon, Mercury, Mars, Europa, Saturn and Pluto, and in open space.
- **Alien Planter.** Grows the plants of other worlds under glass.
- **Weather Mast.** Counts down to the next storm and gives a redstone signal.
- The gases of the gas scoop have uses without Create: rocket fuel, cryo fuel, steel, glowstone, blue ice and bone meal.
- Gilded Plating, a new building block.

### Repaired

- After a trip to another world, crew standing on deck could arrive below the deck or outside the hull, or stay behind.
- Walking around in a steeply tilted ship could push you out through the hull.
- The server could stop responding, or the game could crash, while someone stood on a moving ship.
- The server could crash when certain creatures of Mowzie's Mobs or Ice and Fire appeared.
- A gravity inducer removed all of Create's super glue on its ship.
- In a sealed cabin, someone seated without a suit could lose health when the ship leaned far over.
- A Veilkit on its owner's shoulder was lost when the server stopped.
- Tame fighters could attack their owner's own horse.
- Acid Skimmers stood still.
- Grovewalkers never appeared on Dark Earth when Respawning Animals was installed.
- Some pages of the Explorers' Manual began with "Format error".
- With a shader pack, the preparation of the space worlds at the title screen started over when the game was closed before it was done. It keeps its progress now.

This is a beta. Please report problems on the [issue tracker](https://github.com/BonsUnleashed/bons-space-program/issues).

## 2.8.7.5 (beta), 2026-12-21

First public release.

- Ships: Valkyrien Skies ships as spacecraft, with the rocket assembler, thrusters, gyroscope, drag inducer, magnets, gravity inducer, magnetic boots and the Bridge Console.
- Worlds: new terrain for all thirteen Cosmic Horizons worlds, the Martian Hollows under Mars, and the new world Dark Earth.
- Life: more than 80 creatures with their own models, voices and behaviour, herds, taming, companions and mounts.
- Places: havens, launch sites, research balloons, fuel decks, the trail under Europa's ice, the six stations of the night post, meteor fields.
- Survival: Ad Astra's air and temperature rules in Cosmic Horizons' worlds, space stations, cargo rockets, the gas scoop, planet weather and gravity.
