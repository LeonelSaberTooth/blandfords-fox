package net.fareastplus.mixin;

import com.chickendesigner.fareast.entity.Elk;
import com.chickendesigner.fareast.entity.ai.ElkFightGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Reaches Far East's elk fight: makes a bout between two elk, and checks the ground it needs. */
@Mixin(value = ElkFightGoal.Bout.class, remap = false)
public interface ElkBoutAccess {
    @Invoker(value = "<init>", remap = false)
    static ElkFightGoal.Bout fareastplus$create(Elk owner, Elk partner) {
        throw new AssertionError();
    }

    @Invoker(value = "isLevelGround", remap = false)
    boolean fareastplus$isLevelGround(double radius);
}
