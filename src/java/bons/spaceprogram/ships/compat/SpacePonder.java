package bons.spaceprogram.ships.compat;

import bons.spaceprogram.ships.BonsSpaceShips;
import bons.spaceprogram.ships.ModContent;
import bons.spaceprogram.ships.ShipsConfig;
import com.simibubi.create.content.redstone.analogLever.AnalogLeverBlockEntity;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.WorldSectionElement;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.createmod.ponder.api.scene.OverlayInstructions;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.createmod.ponder.foundation.PonderIndex;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Create's Ponder: Starlance's four scenes (thrusters, thruster modes, drag inducer, rocket assembler) on its own
 * schematics, rewritten to our block ids, under our own tag, which now lists the rocket assembler too. Starlance got its
 * Ponder handles by registering its five blocks a second time through Registrate (Forge logged "registered twice" for
 * each at every start); this plugin uses the registry names directly.
 *
 * <p>2.1.0 (EXPLAIN / JOURNEY-05): the thrusters scene says they need Forge Energy as well as a signal (the server's
 * thruster_energy_consume_rate), and a fifth scene, Thruster Power, on the thrusters schematic shows the Thruster Fuel
 * Injector making that energy from fuel; it is listed for the three thrusters and for the injector itself.
 *
 * <p>2.6.2 (the owner 2026-10-28: the thrusters that ran on electricity alone are gone): the four schematics hold powerful
 * thrusters where Starlance put thrusters (tools/swap_template_block.py), the flames are their blue ones and the
 * thrusters scene names fuel instead of energy; Thruster Power swaps in an air thruster, the one thruster left that
 * runs on the injector's energy, and is listed for it and the injector. The heavy nuclear thruster joins the thrusters and
 * modes scenes.
 */
public final class SpacePonder implements PonderPlugin {
    private static final ResourceLocation TAG = new ResourceLocation(BonsSpaceShips.MOD_ID, "space_ships");
    private static final ResourceLocation INJECTOR = new ResourceLocation(BonsSpaceShips.MOD_ID, "fuel_injector");

    /** Client setup, when Ponder and Create are both installed. */
    public static void register() {
        PonderIndex.addPlugin(new SpacePonder());
    }

    @Override
    public String getModId() {
        return BonsSpaceShips.MOD_ID;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(id("air_thruster_block"), id("powerful_thruster_block"), id("heavy_nuclear_thruster_block"),
                id("launch_engine"), id("jet_engine"), id("heavy_rocket_engine"))   // 2.17.0
                .addStoryBoard("thrusters", SpacePonder::thrusters);
        // the thrusters schematic again, as a scene of its own (scene id thruster_power)
        helper.forComponents(id("air_thruster_block"), INJECTOR).addStoryBoard("thrusters", SpacePonder::power);
        helper.forComponents(id("air_thruster_block"), id("powerful_thruster_block"), id("heavy_nuclear_thruster_block"),
                id("launch_engine"), id("jet_engine"), id("heavy_rocket_engine"), id("solid_booster"))
                .addStoryBoard("thruster_modes", SpacePonder::modes);
        helper.forComponents(id("drag_inducer_block")).addStoryBoard("drag_inducer", SpacePonder::dragInducer);
        helper.forComponents(id("gas_scoop")).addStoryBoard("gas_scoop", SpacePonder::scoop);
        helper.forComponents(id("rocket_assembler")).addStoryBoard("rocket_assembler", SpacePonder::rocketAssembler);
    }

    @Override
    public void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
        helper.registerTag(TAG).addToIndex().item(ModContent.POWERFUL_THRUSTER.get(), true, false)
                .title("Space Ships").description("Thrusters, boosters, their fuel injector, drag inducer and rocket assembler").register();
        helper.addToTag(TAG).add(id("air_thruster_block")).add(id("powerful_thruster_block"))
                .add(id("heavy_nuclear_thruster_block")).add(id("launch_engine")).add(id("jet_engine")).add(id("heavy_rocket_engine"))
                .add(id("solid_booster")).add(id("solid_booster_segment")).add(id("maneuvering_thruster")).add(INJECTOR).add(id("drag_inducer_block")).add(id("rocket_assembler")).add(id("gas_scoop"));
    }

    /** Air thruster energy at full signal as the server sets it (synced to clients; the default before a world opens). */
    private static int airEnergy() {
        return ShipsConfig.get(ShipsConfig.AIR_THRUSTER_ENERGY);
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BonsSpaceShips.MOD_ID, path);
    }

    // ---- scenes (Starlance's timing and texts) ------------------------------------------------------------------------

    static void scoop(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("gas_scoop","Collecting gas on Saturn");
        scene.configureBasePlate(0,0,7);
        var scoop=util.grid().at(2,1,3);
        var cloud=util.grid().at(5,1,3);
        var power=util.grid().at(2,1,4);
        var pipe=util.grid().at(1,1,3);
        scene.world().showSection(util.select().fromTo(0,0,0,6,0,6),Direction.UP);
        scene.world().showSection(util.select().position(scoop),Direction.DOWN);
        scene.world().showSection(util.select().position(cloud),Direction.DOWN);
        scene.idle(16);
        scene.overlay().showText(90).text("The arrow points into the cloud. Turn the intake toward the gas.").pointAt(util.vector().centerOf(scoop)).attachKeyFrame().placeNearTarget();
        scene.idle(100);
        scene.world().setBlock(scoop,bons.spaceprogram.logistics.Logistics.GAS_SCOOP.get().m_49966_()
            .m_61124_(net.minecraft.world.level.block.DirectionalBlock.f_52588_,Direction.EAST),false);
        scene.overlay().showText(90).text("The scoop samples up to three blocks straight ahead. Keep the line clear.").pointAt(util.vector().centerOf(cloud)).attachKeyFrame().placeNearTarget();
        scene.idle(100);
        scene.world().showSection(util.select().position(power),Direction.DOWN);
        scene.overlay().showText(90).text("Supply Forge Energy on any face. The lamp marks the power connection.").pointAt(util.vector().centerOf(power)).attachKeyFrame().placeNearTarget();
        scene.idle(100);
        scene.world().showSection(util.select().fromTo(0,1,3,1,1,3),Direction.DOWN);
        scene.overlay().showText(90).text("Drain through any side except the intake. The blue pipe marks the outlet.").pointAt(util.vector().centerOf(pipe)).attachKeyFrame().placeNearTarget();
        scene.idle(100);
        scene.world().setBlock(cloud,net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(new ResourceLocation("cosmos","boron")).m_49966_(),false);
        scene.overlay().showText(90).text("A second gas cannot mix with liquid already in the tank. Inspect it with an empty hand.").pointAt(util.vector().centerOf(scoop)).attachKeyFrame().placeNearTarget();
        scene.idle(100);
        scene.world().hideSection(util.select().position(util.grid().at(0,1,3)),Direction.DOWN);
        scene.idle(15);
        scene.world().setBlock(util.grid().at(0,1,3),net.minecraft.world.level.block.Blocks.f_50205_.m_49966_(),false);
        scene.world().showSection(util.select().position(util.grid().at(0,1,3)),Direction.UP);
        scene.overlay().showText(90).text("Drain the old fluid first. Two full boron cycles give enough for steel at the standard rate.").pointAt(util.vector().centerOf(pipe)).attachKeyFrame().placeNearTarget();
        scene.idle(100);
        scene.markAsFinished();
    }

    static void thrusters(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("thrusters", "Thrusters");
        scene.configureBasePlate(1, 0, 5);
        scene.removeShadow();
        BlockPos middleLever = util.grid().at(2, 2, 2);
        BlockPos leftLever = util.grid().at(3, 2, 2);
        BlockPos rightLever = util.grid().at(1, 2, 2);
        Selection left = util.select().fromTo(3, 1, 1, 3, 2, 2);
        Selection middle = util.select().fromTo(2, 1, 1, 2, 2, 2);
        Selection right = util.select().fromTo(1, 1, 1, 1, 2, 2);
        scene.world().showSection(util.select().fromTo(0, 0, 0, 4, 0, 4), Direction.UP);
        ElementLink<WorldSectionElement> middleLink = scene.world().showIndependentSection(middle, Direction.DOWN);
        scene.idle(40);
        scene.overlay().showText(80).colored(PonderPalette.WHITE)
                .text("Thrusters need a helm or a redstone signal, and their fuel: these powerful thrusters burn hydrogen and oxygen")
                .pointAt(util.vector().centerOf(middleLever)).attachKeyFrame().placeNearTarget();
        scene.idle(100);
        scene.addKeyframe();
        scene.overlay().showControls(util.vector().topOf(middleLever), Pointing.DOWN, 30).rightClick();
        scene.idle(30);
        scene.world().moveSection(middleLink, util.vector().of(0.0, 0.0, 20.0), 30);
        flame(scene, util.vector().of(2.5, 1.5, 3.5), new Vec3(0.0, 0.0, -10.0), 2.0F, 10);
        scene.idle(60);
        ElementLink<WorldSectionElement> leftLink = scene.world().showIndependentSection(left, Direction.DOWN);
        ElementLink<WorldSectionElement> rightLink = scene.world().showIndependentSection(right, Direction.DOWN);
        scene.idle(40);
        scene.overlay().showText(65).colored(PonderPalette.WHITE).text("Redstone level can control strength")
                .pointAt(util.vector().centerOf(leftLever)).attachKeyFrame().placeNearTarget();
        scene.idle(85);
        scene.overlay().showControls(util.vector().topOf(leftLever), Pointing.DOWN, 30).rightClick();
        scene.overlay().showControls(util.vector().topOf(rightLever), Pointing.DOWN, 30).rightClick();
        scene.idle(20);
        scene.addKeyframe();
        scene.world().modifyBlockEntityNBT(util.select().position(leftLever), AnalogLeverBlockEntity.class, nbt -> nbt.m_128405_("State", 1));
        scene.world().toggleRedstonePower(util.select().fromTo(rightLever, rightLever));
        scene.idle(20);
        scene.world().moveSection(leftLink, util.vector().of(0.0, 0.0, 20.0), 70);
        scene.world().moveSection(rightLink, util.vector().of(0.0, 0.0, 20.0), 30);
        flame(scene, util.vector().of(3.5, 1.5, 3.5), new Vec3(0.0, 0.0, -10.0), 2.0F, 10);
        flame(scene, util.vector().of(1.5, 1.5, 3.5), new Vec3(0.0, 0.0, -10.0), 2.0F, 10);
        scene.idle(10);
        flame(scene, util.vector().of(3.5, 1.5, 6.5), new Vec3(0.0, 0.0, -10.0), 2.0F, 10);
        scene.idle(15);
        flame(scene, util.vector().of(3.5, 1.5, 9.0), new Vec3(0.0, 0.0, -10.0), 2.0F, 10);
        scene.idle(50);
        scene.markAsFinished();
    }

    /**
     * Thruster Power (2.1.0), on the thrusters schematic: a signal alone leaves the thruster cold; a Thruster Fuel
     * Injector, set where the left thruster stands in the schematic, makes the energy from fuel and the ship moves. The
     * injector's block entity only ticks on the server, so it is safe in Ponder's client-side world. 2.6.2: the middle
     * thruster becomes an air thruster (same facing and mode as the schematic's), the one thruster left that runs on
     * energy; it blows air, not flame.
     */
    static void power(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("thruster_power", "Thruster Power");
        scene.configureBasePlate(1, 0, 5);
        scene.removeShadow();
        BlockPos thruster = util.grid().at(2, 1, 1);
        BlockPos lever = util.grid().at(2, 2, 2);
        BlockPos injector = util.grid().at(1, 1, 1);
        scene.world().setBlock(thruster, ModContent.AIR_THRUSTER.get().m_49966_()
                .m_61124_(net.minecraft.world.level.block.DirectionalBlock.f_52588_, Direction.SOUTH), false);
        scene.world().showSection(util.select().fromTo(0, 0, 0, 4, 0, 4), Direction.UP);
        ElementLink<WorldSectionElement> ship = scene.world().showIndependentSection(util.select().fromTo(2, 1, 1, 2, 2, 2), Direction.DOWN);
        scene.idle(25);
        scene.overlay().showText(80).colored(PonderPalette.WHITE)
                .text("An air thruster draws Forge Energy while it thrusts: %s FE/t at full power", airEnergy())
                .pointAt(util.vector().centerOf(thruster)).attachKeyFrame().placeNearTarget();
        scene.idle(90);
        scene.overlay().showControls(util.vector().topOf(lever), Pointing.DOWN, 30).rightClick();
        scene.idle(10);
        scene.world().toggleRedstonePower(util.select().position(lever));
        scene.idle(15);
        scene.overlay().showText(60).colored(PonderPalette.RED).text("With a signal but no energy it stays cold")
                .pointAt(util.vector().centerOf(thruster)).placeNearTarget();
        scene.idle(70);
        net.minecraft.world.level.block.Block block = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(INJECTOR);
        ElementLink<WorldSectionElement> feed = null;
        if (block != null && block != net.minecraft.world.level.block.Blocks.f_50016_) {
            scene.world().setBlock(injector, block.m_49966_(), false);
            feed = scene.world().showIndependentSection(util.select().position(injector), Direction.DOWN);
            scene.idle(20);
            scene.overlay().showText(90).colored(PonderPalette.GREEN)
                    .text("A Thruster Fuel Injector beside it burns liquid fuel into that energy")
                    .pointAt(util.vector().centerOf(injector)).attachKeyFrame().placeNearTarget();
            scene.idle(100);
        }
        scene.overlay().showText(80).colored(PonderPalette.WHITE)
                .text("It feeds every air thruster and gyro it touches; any Forge Energy cable or generator works too")
                .pointAt(util.vector().centerOf(thruster)).placeNearTarget();
        scene.idle(30);
        scene.world().moveSection(ship, util.vector().of(0.0, 0.0, 20.0), 30);
        if (feed != null) {
            scene.world().moveSection(feed, util.vector().of(0.0, 0.0, 20.0), 30);
        }
        scene.effects().emitParticles(util.vector().of(2.5, 1.5, 3.5),
                scene.effects().simpleParticleEmitter(ModContent.THRUST_AIR.get(), new Vec3(0.0, 0.0, -3.0)), 4.0F, 10);
        scene.idle(70);
        scene.markAsFinished();
    }

    static void modes(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("thruster_modes", "Thruster Modes");
        scene.configureBasePlate(1, 0, 5);
        scene.removeShadow();
        Selection ship = util.select().fromTo(3, 1, 1, 1, 2, 2);
        BlockPos thruster = util.grid().at(3, 1, 1);
        scene.world().showSection(util.select().fromTo(0, 0, 0, 4, 0, 4), Direction.UP);
        scene.idle(5);
        ElementLink<WorldSectionElement> shipLink = scene.world().showIndependentSection(ship, Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(60).text("By default, thrusters are in POSITION mode").pointAt(util.vector().centerOf(thruster)).attachKeyFrame();
        scene.idle(80);
        scene.overlay().showText(60).text("This means they will apply force based on where they are").pointAt(util.vector().centerOf(thruster))
                .attachKeyFrame();
        scene.idle(30);
        scene.overlay().showOutline(PonderPalette.RED, 1, util.select().position(thruster), 60);
        scene.idle(5);
        arrow(scene.overlay(), util.vector().centerOf(thruster), util.vector().centerOf(3, 1, 5), PonderPalette.RED, 55);
        scene.idle(65);
        scene.world().configureCenterOfRotation(shipLink, new Vec3(1.0, 1.0, 4.0));
        scene.world().rotateSection(shipLink, 0.0, -60.0, 0.0, 20);
        scene.world().moveSection(shipLink, new Vec3(-2.0, 0.0, 9.0), 20);
        flame(scene, util.vector().centerOf(3, 1, 2), new Vec3(0.0, 0.0, -10.0), 10.0F, 7);
        scene.idle(7);
        flame(scene, util.vector().centerOf(3, 1, 5), new Vec3(3.0, 0.0, -7.0), 10.0F, 5);
        scene.idle(5);
        flame(scene, util.vector().centerOf(3, 1, 8), new Vec3(5.0, 0.0, -5.0), 10.0F, 5);
        scene.idle(18);
        scene.world().hideIndependentSection(shipLink, Direction.DOWN);
        shipLink = scene.world().showIndependentSection(ship, Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(60).text("However, this can cause unwanted rotation").pointAt(util.vector().centerOf(2, 1, 2));
        scene.idle(80);
        scene.addKeyframe();
        scene.overlay().showControls(util.vector().topOf(thruster), Pointing.DOWN, 30).rightClick().withItem(new ItemStack(ModContent.WRENCH.get()));
        scene.idle(40);
        scene.overlay().showText(60).text("Using a wrench, a thruster can be changed to GLOBAL mode").pointAt(util.vector().centerOf(thruster));
        scene.idle(80);
        scene.overlay().showText(60).text("In GLOBAL mode it applies force without position").pointAt(util.vector().centerOf(thruster)).attachKeyFrame();
        scene.idle(30);
        scene.overlay().showOutline(PonderPalette.GREEN, 1, ship.substract(util.select().layer(2)), 60);
        scene.idle(5);
        arrow(scene.overlay(), util.vector().centerOf(2, 1, 2), util.vector().centerOf(2, 1, 5), PonderPalette.GREEN, 55);
        scene.idle(65);
        scene.world().moveSection(shipLink, new Vec3(0.0, 0.0, 10.0), 20);
        flame(scene, util.vector().centerOf(3, 1, 2), new Vec3(0.0, 0.0, -10.0), 10.0F, 10);
        scene.idle(10);
        flame(scene, util.vector().centerOf(3, 1, 7), new Vec3(0.0, 0.0, -10.0), 10.0F, 10);
        scene.idle(20);
        scene.world().hideIndependentSection(shipLink, Direction.DOWN);
        scene.world().showIndependentSection(ship, Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(60).text("This prevents unwanted rotation").pointAt(util.vector().centerOf(2, 1, 2)).attachKeyFrame();
        scene.idle(80);
        scene.markAsFinished();
    }

    static void dragInducer(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("drag_inducer", "Drag inducer");
        scene.configureBasePlate(0, 0, 5);
        scene.removeShadow();
        BlockPos button = util.grid().at(2, 2, 2);
        BlockPos lever = util.grid().at(3, 2, 2);
        BlockPos inducer = util.grid().at(3, 1, 2);
        Selection rocketNoInducer = util.select().fromTo(1, 1, 2, 2, 2, 2);
        Selection rocketWithInducer = util.select().fromTo(1, 1, 2, 3, 2, 2);
        ElementLink<WorldSectionElement> rocket = scene.world().showIndependentSection(rocketNoInducer, Direction.DOWN);
        ElementLink<WorldSectionElement> plate = scene.world().showIndependentSection(util.select().fromTo(0, 0, 0, 4, 0, 4), Direction.UP);
        scene.idle(20);
        scene.overlay().showText(70).colored(PonderPalette.WHITE).text("Sometimes, it can be hard to slow down in space")
                .pointAt(util.vector().centerOf(util.grid().at(2, 1, 2)));
        scene.idle(70);
        scene.overlay().showControls(util.vector().topOf(button), Pointing.DOWN, 30).rightClick();
        scene.idle(20);
        scene.world().toggleRedstonePower(util.select().fromTo(button, button));
        scene.idle(10);
        scene.world().toggleRedstonePower(util.select().fromTo(button, button));
        scene.world().moveSection(plate, util.vector().of(-20.0, 0.0, 0.0), 50);
        flame(scene, util.vector().of(1.5, 1.5, 2.5), new Vec3(-10.0, 0.0, 0.0), 2.0F, 10);
        scene.idle(50);
        scene.world().hideIndependentSection(rocket, Direction.UP);
        scene.idle(20);
        scene.world().moveSection(plate, util.vector().of(20.0, 0.0, 0.0), 0);
        rocket = scene.world().showIndependentSection(rocketWithInducer, Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(70).colored(PonderPalette.WHITE).text("This is where the drag inducer comes in")
                .pointAt(util.vector().centerOf(inducer)).placeNearTarget().attachKeyFrame();
        scene.idle(80);
        scene.overlay().showControls(util.vector().topOf(lever), Pointing.DOWN, 30).rightClick();
        scene.idle(20);
        scene.world().toggleRedstonePower(util.select().fromTo(lever, lever));
        scene.overlay().showControls(util.vector().topOf(button), Pointing.DOWN, 30).rightClick();
        scene.idle(20);
        scene.world().toggleRedstonePower(util.select().fromTo(button, button));
        scene.idle(10);
        scene.world().toggleRedstonePower(util.select().fromTo(button, button));
        flame(scene, util.vector().of(1.5, 1.5, 2.5), new Vec3(-10.0, 0.0, 0.0), 2.0F, 10);
        for (int i = 0; i < 20; i++) {
            scene.world().moveSection(plate, util.vector().of(-0.5, 0.0, 0.0), i / 2);
            scene.idle(i / 2);
        }
        scene.idle(20);
        scene.world().hideIndependentSection(rocket, Direction.UP);
        scene.idle(20);
        scene.world().moveSection(plate, util.vector().of(10.0, 0.0, 0.0), 0);
        scene.world().showIndependentSection(rocketWithInducer, Direction.DOWN);
        scene.idle(20);
        scene.overlay().showText(80).colored(PonderPalette.WHITE)
                .text("When powered with redstone, the drag inducer will try to slow you down in all directions")
                .pointAt(util.vector().centerOf(inducer)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    static void rocketAssembler(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("rocket_assembler", "Rocket Assembler");
        scene.configureBasePlate(0, 0, 5);
        scene.removeShadow();
        BlockPos button = util.grid().at(2, 3, 3);
        BlockPos lever = util.grid().at(2, 2, 1);
        BlockPos assembler = util.grid().at(2, 2, 3);
        Selection rocket = util.select().fromTo(3, 1, 2, 1, 3, 2).add(util.select().position(lever));
        scene.showBasePlate();
        scene.idle(20);
        scene.world().showSection(util.select().fromTo(2, 1, 4, 2, 2, 4), Direction.DOWN);
        scene.world().showSection(util.select().position(assembler), Direction.DOWN);
        scene.world().showSection(util.select().position(button), Direction.DOWN);
        scene.idle(20);
        ElementLink<WorldSectionElement> rocketLink = scene.world().showIndependentSection(rocket, Direction.DOWN);
        scene.idle(20);
        scene.overlay().showText(65).colored(PonderPalette.WHITE).text("Rocket Assemblers can give a section of the world physics")
                .pointAt(util.vector().blockSurface(assembler, Direction.WEST)).attachKeyFrame();
        scene.idle(85);
        scene.overlay().showText(50).colored(PonderPalette.WHITE).text("When powered by redstone, it will look for blocks on its green face")
                .pointAt(util.vector().blockSurface(button, Direction.DOWN)).attachKeyFrame();
        scene.idle(60);
        scene.overlay().showOutline(PonderPalette.GREEN, "select_1", util.select().position(assembler.m_122012_()), 10);
        scene.idle(10);
        scene.overlay().showOutline(PonderPalette.GREEN, "select_2", rocket.copy().substract(util.select().position(lever)), 10);
        scene.idle(10);
        scene.overlay().showOutline(PonderPalette.GREEN, "select_3", util.select().fromTo(1, 1, 1, 3, 3, 2), 20);
        scene.idle(25);
        scene.overlay().showText(40).colored(PonderPalette.WHITE).text("These blocks will be assembled into a 'ship'")
                .pointAt(util.vector().centerOf(2, 2, 2)).attachKeyFrame();
        scene.idle(50);
        scene.overlay().showText(30).colored(PonderPalette.WHITE).text("And will have physics").pointAt(util.vector().centerOf(2, 2, 2));
        scene.idle(40);
        scene.overlay().showControls(util.vector().blockSurface(button, Direction.DOWN), Pointing.DOWN, 20).rightClick();
        scene.idle(10);
        scene.world().toggleRedstonePower(util.select().position(button));
        scene.idle(10);
        scene.overlay().showOutline(PonderPalette.GREEN, "select_4", util.select().fromTo(1, 1, 1, 3, 3, 2), 10);
        scene.idle(10);
        scene.world().toggleRedstonePower(util.select().position(button));
        scene.idle(30);
        scene.overlay().showControls(util.vector().topOf(lever), Pointing.DOWN, 10).rightClick();
        scene.world().toggleRedstonePower(util.select().position(lever));
        scene.idle(15);
        scene.world().moveSection(rocketLink, new Vec3(0.0, 10.0, 0.0), 20);
        scene.idle(20);
        scene.markAsFinished();
    }

    /** A powerful thruster's flame (2.6.2: the schematics hold powerful thrusters, so the flame is their blue one). */
    private static void flame(SceneBuilder scene, Vec3 at, Vec3 motion, float amount, int ticks) {
        scene.effects().emitParticles(at, scene.effects().simpleParticleEmitter(ModContent.THRUST_BLUE.get(), motion), amount, ticks);
    }

    private static void arrow(OverlayInstructions overlay, Vec3 start, Vec3 end, PonderPalette color, int duration) {
        overlay.showLine(color, start, end, duration);
        float head = 0.5F;
        Vector3f dir = new Vector3f(end.m_252839_()).sub(start.m_252839_()).normalize();
        Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F);
        if (Math.abs(dir.dot(up)) > 0.99F) {
            up.set(1.0F, 0.0F, 0.0F);
        }
        Vector3f side = new Vector3f(dir).cross(up).normalize().mul(head);
        Vector3f left = new Vector3f(end.m_252839_()).add(new Vector3f(side).sub(dir).normalize().mul(head));
        Vector3f right = new Vector3f(end.m_252839_()).add(new Vector3f(side).negate().sub(dir).normalize().mul(head));
        overlay.showLine(color, end, new Vec3(left), duration);
        overlay.showLine(color, new Vec3(right), end, duration);
    }
}
