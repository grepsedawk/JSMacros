package xyz.wagyourtail.jsmacros.client.api.helper.world.entity.specialized.mob;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.illager.Pillager;
import xyz.wagyourtail.jsmacros.client.util.Mc;

/**
 * @author Etheradon
 * @since 1.8.4
 */
@SuppressWarnings("unused")
public class PillagerEntityHelper extends IllagerEntityHelper<Pillager> {

    public PillagerEntityHelper(Pillager base) {
        super(base);
    }

    /**
     * @return {@code true} if this pillager is a captain, {@code false} otherwise.
     * @since 1.8.4
     */
    public boolean isCaptain() {
        return base.getItemBySlot(EquipmentSlot.HEAD).is(Mc.whiteBanner());
    }

}
