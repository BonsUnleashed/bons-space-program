package bons.spaceprogram;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraftforge.event.RegisterCommandsEvent;

/**
 * /spaceprogram cargo and /spaceprogram air (the caller's own air, temperature and acid-rain shelter) for every player;
 * the rest for operators, level 2:
 * <pre>
 *   status | station planet [owner]                         stations (logistics; only with Ad Astra)
 *   ships reloadgravity | assemble | assemble-async | delete ship travel and assembly
 *   weather [dimension [storm|clear [ticks]]]                planet weather
 *   gravity at dimension pos | entity target                 gravity bubbles and what an entity feels
 *   fauna cycle | census | despawn | spawnrules              star-system fauna and the spawn rules in force
 * </pre>
 */
public final class SpaceProgramCommands {
    private SpaceProgramCommands() {
    }

    static void register(RegisterCommandsEvent event) {
        // Commands.literal(..), CommandSourceStack.hasPermission(2)
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.m_82127_("spaceprogram");
        root.then(Commands.m_82127_("survey").executes(c->bons.spaceprogram.survey.Fieldwork.journal(c.getSource().m_81375_())));
        bons.spaceprogram.logistics.cargo.CargoCommands.addTo(root);
        bons.spaceprogram.compat.CompatCommands.addPublicTo(root);   // air (self) for every player; air <target> stays level 2
        LiteralArgumentBuilder<CommandSourceStack> admin = Commands.m_82127_("spaceprogram");
        if (bons.spaceprogram.lifesupport.Air.AD_ASTRA) {   // 2.21.0
            bons.spaceprogram.logistics.SpaceCommands.addTo(admin);
        }
        LiteralArgumentBuilder<CommandSourceStack> ships = Commands.m_82127_("ships");
        bons.spaceprogram.ships.ShipsCommands.addTo(ships);
        admin.then(ships);
        bons.spaceprogram.compat.CompatCommands.addTo(admin);
        bons.spaceprogram.worlds.WorldsCommands.addTo(admin);
        for (var child : admin.build().getChildren()) {
            var guarded = child.createBuilder().requires(s -> s.m_6761_(2));
            for (var grandchild : child.getChildren()) guarded.then(grandchild);
            root.then(guarded);
        }
        event.getDispatcher().register(root);
    }
}
