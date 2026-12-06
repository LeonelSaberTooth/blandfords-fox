"""Writes the worldgen data for the savanna and desert changes.

- Savannas: three quarters of vanilla's trees.
- Desert: no springs or sugar cane, and a last pass that fills any surface water with sand.

Needs the vanilla 1.21.1 worldgen JSON in ../ref/va/wg (from misode/mcmeta).
"""
import copy, json, os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
D = os.path.join(ROOT, 'src', 'main', 'resources', 'data')
WG = os.path.join(os.path.dirname(ROOT), 'ref', 'va', 'wg')
NS = 'blandfordsfox'


def put(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(obj, f, indent=2)


def vanilla(kind, name):
    return json.load(open(os.path.join(WG, kind, name + '.json')))


def ours(kind, name, obj):
    put(os.path.join(D, NS, 'worldgen', kind, name + '.json'), obj)


def main():
    bm = lambda name, obj: put(os.path.join(D, NS, 'neoforge', 'biome_modifier', name + '.json'), obj)
    # savannas: three quarters of the trees (vanilla averages 1.1 a chunk, windswept 2.1)
    for name, dist in (('trees_savanna', [(0, 11), (1, 25), (2, 4)]), ('trees_windswept_savanna', [(1, 17), (2, 23)])):
        placed = vanilla('placed_feature', name)
        placed['placement'][0]['count']['distribution'] = [{'data': d, 'weight': w} for d, w in dist]
        ours('placed_feature', name, placed)
    bm('savanna_trees', {'type': 'neoforge:remove_features', 'biomes': ['minecraft:savanna', 'minecraft:savanna_plateau', 'minecraft:windswept_savanna'],
                         'features': ['minecraft:trees_savanna', 'minecraft:trees_windswept_savanna'], 'steps': 'vegetal_decoration'})
    bm('savanna_trees_fewer', {'type': 'neoforge:add_features', 'biomes': ['minecraft:savanna', 'minecraft:savanna_plateau'],
                               'features': f'{NS}:trees_savanna', 'step': 'vegetal_decoration'})
    bm('windswept_savanna_trees_fewer', {'type': 'neoforge:add_features', 'biomes': 'minecraft:windswept_savanna',
                                         'features': f'{NS}:trees_windswept_savanna', 'step': 'vegetal_decoration'})
    # desert: anything still wet at the surface (where it meets the sea) is filled with sand, last
    ours('configured_feature', 'desert_dry', {'type': f'{NS}:desert_dry', 'config': {}})
    ours('placed_feature', 'desert_dry', {'feature': f'{NS}:desert_dry', 'placement': []})
    bm('desert_dry', {'type': 'neoforge:add_features', 'biomes': 'minecraft:desert', 'features': f'{NS}:desert_dry',
                      'step': 'top_layer_modification'})
    # desert: no water at all (no springs, no sugar cane by water)
    bm('desert_no_water', {'type': 'neoforge:remove_features', 'biomes': 'minecraft:desert',
                           'features': ['minecraft:spring_water', 'minecraft:patch_sugar_cane_desert']})


if __name__ == '__main__':
    main()
