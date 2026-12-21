package bons.spaceprogram.thirdkind;
import java.util.UUID;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;

/** The three strains (carapace, tendon, vital) as permanent attribute modifiers, and their inheritance when two
 *  specimens breed. Plain Minecraft: split out of StrainSerum in 2.5.0 so the Thornback, Bellback and Veilwing breed
 *  without Biomancy (the serum that applies a strain is Biomancy's; the modifiers and their UUIDs are 2.7.3's). */
public final class Strains {
    private static final UUID ARMOR=UUID.fromString("d8368777-9c1b-4dbe-8429-e043a6ab1001"), SPEED=UUID.fromString("d8368777-9c1b-4dbe-8429-e043a6ab1002"), HEALTH=UUID.fromString("d8368777-9c1b-4dbe-8429-e043a6ab1003");
    private Strains(){}
    static void modifier(LivingEntity e,Attribute attribute,UUID id,double value,AttributeModifier.Operation operation){var a=e.m_21051_(attribute);if(a!=null){a.m_22120_(id);if(value!=0)a.m_22125_(new AttributeModifier(id,"Xenobiology strain",value,operation));}}
    public static void apply(LivingEntity e,String strain){
        if(!strain.equals("carapace")&&!strain.equals("tendon")&&!strain.equals("vital"))return;
        modifier(e,Attributes.f_22284_,ARMOR,strain.equals("carapace")?6:0,AttributeModifier.Operation.ADDITION);
        modifier(e,Attributes.f_22279_,SPEED,strain.equals("tendon")?.20:strain.equals("carapace")?-.08:-.10,AttributeModifier.Operation.MULTIPLY_BASE);
        modifier(e,Attributes.f_22276_,HEALTH,strain.equals("vital")?.35:strain.equals("tendon")?-.15:0,AttributeModifier.Operation.MULTIPLY_BASE);
        e.m_21153_(Math.min(e.m_21223_(),e.m_21233_()));
    }
    public static String getStrain(LivingEntity e){var armor=e.m_21051_(Attributes.f_22284_);if(armor!=null&&armor.m_22111_(ARMOR)!=null)return "carapace";var health=e.m_21051_(Attributes.f_22276_);var m=health==null?null:health.m_22111_(HEALTH);return m==null?"":m.m_22218_()>0?"vital":"tendon";}
    public static <T extends AgeableMob> T inherit(AgeableMob a,AgeableMob b,T child){
        if(child==null)return null;
        String left=getStrain(a),right=getStrain(b);
        String selected=left.equals(right)?left:child.m_217043_().m_188499_()?left:right;
        if(!selected.isEmpty())apply(child,selected);
        return child;
    }
}
