package net.fareastplus;

/**
 * what we reach in Far East's tiger. Far East's tiger gets this interface
 * from FarEastTigerMixin (only when Far East is installed), so a tiger can be cast to it.
 */
public interface FeTigerAccess {
    void fareastplus$startAction(int action, int ticks);

    boolean fareastplus$isIdle();

    void fareastplus$setActivity(int activity, int ticks);

    int fareastplus$getAction();

    int fareastplus$getActivity();

    int fareastplus$getMood();

    int fareastplus$activityTicks();
}
