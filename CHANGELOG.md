# Changelog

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
