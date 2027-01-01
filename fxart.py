# writes every effect texture and item model; run by port.py during the build
import json, math, pathlib, random, struct, zlib
COLORS = {'light': 16774848, 'dark': 8003536, 'chaos': 16715824, 'volt': 16770560, 'storm': 3186943, 'ice': 10479871, 'water': 3046399, 'fire': 16738816, 'wind': 14221296, 'nature': 4259680, 'earth': 12615744, 'gravity': 9067775, 'time': 16762928, 'aura': 4259824, 'death': 10502399, 'sky': 13213951, 'spirit': 4249855, 'ruby': 16719952, 'sapphire': 2117887, 'emerald': 2162560, 'jade': 6348976, 'topaz': 16754720, 'amethyst': 12607743, 'metal': 14542576, 'blood': 13635626}
ASSETS = pathlib.Path('src/main/resources/assets/animedraft')
N = 64

def png(path, px):
    raw = b''.join(b'\x00' + bytes(v for x in range(N) for v in px(x, y)) for y in range(N))
    def chunk(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d))
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', N, N, 8, 6, 0, 0, 0))
                     + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))

def clamp(v):
    return max(0.0, min(1.0, v))

def line(d, width):          # soft line: 1 in the middle, fading outwards
    return clamp(1 - abs(d) / width)

rng = random.Random(3)
ZIG = [32] + [32 + rng.randint(-14, 14) for _ in range(6)] + [32]

def shade(kind, x, y):
    u, v = (x - 31.5) / 31.5, (y - 31.5) / 31.5
    r, a = math.hypot(u, v), math.atan2(v, u)
    if kind == 'orb':
        swirl = 0.5 + 0.5 * math.sin(a * 3 + r * 11)
        return clamp((1 - r) * 1.9 + swirl * clamp(1 - r) * 0.8) if r < 1 else 0
    if kind == 'circle':
        star = line(r - 0.62 * math.cos(math.pi / 6) / math.cos((a % (math.pi / 3)) - math.pi / 6), 0.035)
        runes = line(r - 0.8, 0.08) * (1 if int((a + math.pi) * 14) % 2 else 0)
        return max(line(r - 0.94, 0.05), line(r - 0.68, 0.04), runes, star, line(r - 0.2, 0.05))
    if kind == 'ring':
        return max(line(r - 0.82, 0.14), line(r - 0.6, 0.04) * 0.7)
    if kind == 'bolt':
        seg = y / 63 * 7
        i = min(6, int(seg))
        mid = ZIG[i] + (ZIG[i + 1] - ZIG[i]) * (seg - i)
        return max(line(x - mid, 7), line(x - mid - (y % 21 - 6), 2) * 0.8)
    if kind == 'beam':
        return clamp(line(u, 0.75) * (0.8 + 0.35 * math.sin(y / 3 + u * 5)))
    if kind == 'slash':
        outer, inner = math.hypot(u, v - 0.25), math.hypot(u, v - 0.6)
        return clamp((1 - outer) * 9) * clamp((inner - 0.9) * 7)
    if kind == 'spike':
        half = y / 63 * 0.85
        return clamp((half - abs(u)) * 7) * (0.65 + 0.35 * line(u, 0.18))
    if kind == 'shard':
        return clamp((1 - (abs(u) * 2.4 + abs(v))) * 3)
    # panel: hexagon shield
    h = max(abs(u) * 0.866 + abs(v) * 0.5, abs(v))
    return max(line(h - 0.88, 0.08), line(h - 0.6, 0.03), 0.28 if h < 0.88 else 0)

def pixel(kind, color):
    base = ((color >> 16) & 255, (color >> 8) & 255, color & 255)
    def px(x, y):
        k = shade(kind, x, y)
        white = clamp((k - 0.6) * 2.2)          # hot white core, coloured rim
        return [int(c + (255 - c) * white) for c in base] + [int(255 * clamp(k * 1.35))]
    return px

def plane(axis):
    lo, hi, faces = {'z': ([0, 0, 8], [16, 16, 8], ('north', 'south')),
                     'x': ([8, 0, 0], [8, 16, 16], ('east', 'west')),
                     'y': ([0, 8, 0], [16, 8, 16], ('up', 'down'))}[axis]
    return {'from': lo, 'to': hi, 'shade': False, 'light_emission': 15,
            'faces': {f: {'uv': [0, 0, 16, 16], 'texture': '#t'} for f in faces}}

PLANES = {'orb': 'xyz', 'circle': 'y', 'ring': 'y', 'slash': 'y', 'bolt': 'zx', 'beam': 'zx',
          'spike': 'zx', 'shard': 'zx', 'panel': 'x'}

def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data))

for element, color in COLORS.items():
    for kind, axes in PLANES.items():
        name = element + '_' + kind
        png(ASSETS / 'textures/item/fx' / (name + '.png'), pixel(kind, color))
        write(ASSETS / 'models/fx' / element / (kind + '.json'),
              {'textures': {'t': 'animedraft:item/fx/' + name, 'particle': 'animedraft:item/fx/' + name},
               'elements': [plane(x) for x in axes]})
        write(ASSETS / 'items/fx' / element / (kind + '.json'),
              {'model': {'type': 'minecraft:model', 'model': 'animedraft:fx/' + element + '/' + kind}})
