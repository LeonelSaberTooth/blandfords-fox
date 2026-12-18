package com.chickendesigner.fareast.entity.ai;

import com.chickendesigner.fareast.entity.Elk;
import net.minecraft.world.entity.ai.goal.Goal;

/** Stand-in for compiling only (the real class comes with Far East). */
public abstract class ElkFightGoal extends Goal {
    public static class Bout {
        public boolean over;
        public Elk loser;

        public Elk partnerOf(Elk elk) { throw new AssertionError(); }

        public int phase() { throw new AssertionError(); }

        public int clashes() { throw new AssertionError(); }
    }
}
