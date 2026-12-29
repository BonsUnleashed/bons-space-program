package bons.spaceprogram.ships.space;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import net.minecraft.world.entity.Entity;

/**
 * 2.14.0 (bug sweep T28): each tick Valkyrien Skies walks along the game's own list of a world's entities and moves whoever
 * stands on a ship by what the ship moved. A body that comes into a chunk which is not loaded yet makes the game load it there
 * and then (Forge's Entity.setPosRaw), and what lives in that chunk goes into the very list that is being walked along. When
 * the list has to grow for them, the walk goes on at a place of the new table where nobody is, and never ends: the server stands
 * still until its watchdog stops it. So the walk goes along a copy; whoever leaves the world meanwhile is passed over, as in the
 * list itself, and whoever came has not stood on a ship yet.
 */
public final class DragList {
    private DragList() {
    }

    public static Iterable<Entity> of(Iterable<? extends Entity> live) {
        List<Entity> now = new ArrayList<>();
        for (Entity e : live) {
            now.add(e);
        }
        return () -> new Walk(now);
    }

    private static final class Walk implements Iterator<Entity> {
        private final List<Entity> all;
        private int at;

        Walk(List<Entity> all) {
            this.all = all;
        }

        @Override
        public boolean hasNext() {
            while (at < all.size() && all.get(at).m_213877_()) {   // isRemoved
                at++;
            }
            return at < all.size();
        }

        @Override
        public Entity next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            return all.get(at++);
        }
    }
}
