"""One-time fix-up of the GeckoLib animation files (already applied; don't run it twice).

GeckoLib plays every animation of an entity at one controller speed, and changing that speed
while an animation runs makes it jump to another point of its loop (a limb snaps to a new
pose). So instead of switching speeds in code:

- the fox's walk and run, which played at 1.10x and 1.15x, are retimed to play at 1x;
- the caracal and lynx get "sneak_hold": the creeping pose, held, for when they stop while
  creeping (they used to freeze the sneak by setting the speed to 0).
"""
import copy, json, os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
A = os.path.join(ROOT, 'src', 'main', 'resources', 'assets', 'blandfordsfox', 'animations', 'entity')


def retime(anim, factor):
    anim['animation_length'] = round(anim['animation_length'] / factor, 4)
    for bone in anim['bones'].values():
        for ch, keys in bone.items():
            if isinstance(keys, dict) and all(k.replace('.', '').isdigit() for k in keys):
                bone[ch] = {str(round(float(t) / factor, 4)): v for t, v in keys.items()}


def first_pose(anim):
    """The animation's pose at time 0, held."""
    hold = {'animation_length': 0.05, 'loop': True, 'bones': {}}
    for name, bone in anim['bones'].items():
        out = {}
        for ch, keys in bone.items():
            if isinstance(keys, dict) and all(k.replace('.', '').isdigit() for k in keys):
                t0 = min(keys, key=float)
                v = keys[t0]
                out[ch] = {'0': {'vector': v['vector'] if isinstance(v, dict) else v}}
            else:
                out[ch] = copy.deepcopy(keys)
        hold['bones'][name] = out
    return hold


def main():
    p = os.path.join(A, 'blandfords_fox.animation.json')
    d = json.load(open(p))
    retime(d['animations']['animation.blandfords_fox.walk'], 1.10)
    retime(d['animations']['animation.blandfords_fox.run'], 1.15)
    json.dump(d, open(p, 'w'), indent=1)
    for cat in ('caracal', 'lynx'):
        p = os.path.join(A, cat + '.animation.json')
        d = json.load(open(p))
        d['animations'][f'animation.{cat}.sneak_hold'] = first_pose(d['animations'][f'animation.{cat}.sneak'])
        json.dump(d, open(p, 'w'), indent=1)


if __name__ == '__main__':
    main()
