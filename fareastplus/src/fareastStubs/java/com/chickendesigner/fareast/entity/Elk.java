package com.chickendesigner.fareast.entity;

import com.chickendesigner.fareast.entity.ai.ElkFightGoal;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;

/** Stand-in for compiling only (the real class comes with Far East). */
public abstract class Elk extends Animal {
    public ElkFightGoal.Bout bout;
    public int fleeTicks;
    public int sparCooldown;

    protected Elk(EntityType<? extends Animal> type, Level level) {
        super(type, level);
    }

    public boolean hasAntlers() { throw new AssertionError(); }

    public void setAntlers(boolean antlers) { throw new AssertionError(); }

    public int getAction() { throw new AssertionError(); }

    public void setAction(int action) { throw new AssertionError(); }

    public boolean isResting() { throw new AssertionError(); }

    public void setResting(boolean resting) { throw new AssertionError(); }
}
