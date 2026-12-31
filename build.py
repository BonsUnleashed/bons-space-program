"""Build Bons Space Program from this repository. See BUILDING.md.

  py build.py --jdk <JDK folder> --libraries <Minecraft folder>/libraries --mods <folder with the compile mods>
              [--client-libraries DIR] [--compare released.jar]

Generated from the release build's own compile functions; standard library only.
"""
import argparse
import hashlib
import json
import os
import subprocess
import sys
import tomllib
import zipfile
from pathlib import Path

BASE = Path(__file__).resolve().parent
LIBS = CLIENT_LIBS = JDK = None   # set from the arguments in main()
COMPILE = {}                      # name -> (path, sha1 of the jar the release was compiled against)
COMPILE_FILES = {
    'valkyrienskies': ('valkyrienskies-120-2.4.11.jar', 'bd3478fcd43d4168950dfa7e77188d7bb12fd43e'),
    'kotlinforforge': ('kotlinforforge-4.12.0-all.jar', '962fdb760409d6d71cbf079235f1ca94e3863a22'),
    'cosmos': ('Cosmic_Horizons_0.0.7.3-forge-1.20.1.jar', '74398b1a08d38baf2645c93bf0db50a93c9334d2'),
    'create': ('create-1.20.1-6.0.8.jar', 'b13d912b9247a38d66d11598c121442585a1c1e9'),
    'computercraft': ('cc-tweaked-1.20.1-forge-1.117.0.jar', 'ac55aeb61eb0da16467145208d719ddcd4e9bdf3'),
    'curios': ('curios-forge-5.14.1+1.20.1.jar', '452175b95ad3db6ff58bb8968f6bf7a9d1e0f480'),
    'jade': ('Jade-1.20.1-Forge-11.13.3.jar', 'd08e64e66521d69e083c8525f1fc507f1c202384'),
    'jei': ('jei-1.20.1-forge-15.71.0.224.jar', 'f76e977e5faa9962cc96f72242ac9dc51b5eb3d7'),
    'ad_astra': ('ad_astra-forge-1.20.1-1.15.21.jar', '562b28ad84cde481f857562c7991a8750b814e24'),
    'botarium': ('botarium-forge-1.20.1-2.3.4.jar', 'a6928cb03b7c5f81900d3d3c8e8c8f6a89a51a5b'),
    'resourcefullib': ('resourcefullib-forge-1.20.1-2.1.29.jar', '6fc590a7c56a720fec57e290cbb0a106efbb3ffa'),
    'resourcefulconfig': ('resourcefulconfig-forge-1.20.1-2.1.2.jar', '46825dc0adc36c4b19591bb99f7d856bc2953749'),
    'distanthorizons': ('DistantHorizons-3.3.2-1.20.1-fabric-forge.jar', '558f68866e29de192fd4d03097a81d4373826f69'),
    'mekanism': ('Mekanism-1.20.1-10.4.13.69.jar', '6bc9fc9bb1fc5859d9d569ce8a1d9746476c1b3c'),
    'mekanismgenerators': ('MekanismGenerators-1.20.1-10.4.13.69.jar', '427b3aa78d1e06f54937c4fbe39b6929b273ef2f'),
    'ad_astra_giselle_addon': ('Ad-Astra-Giselle-Addon-forge-1.20.1-6.20.jar', 'ce565f1dca2cb257b5ff089fc59755c714762424'),
    'friendsandfoes': ('friendsandfoes-forge-mc1.20.1-3.0.6.jar', 'f7279bf3afc605815f69b901809c4fadb00c0b7c'),
    'fowlplay': ('fowlplay-1.1.2+1.20.1-forge.jar', 'b486b036091fd7ba6317af9796aedccd39af4815'),
    'vs_clockwork': ('clockwork-0.5.6.jar', '725fbcf11619ecc206cf6f98cd10c6b4cd1db5d4'),
    'trackwork': ('trackwork-1.20.1-1.2.3.jar', '458e00fcd2afb2fabf634edc118f8d651c8857f5'),
    'geckolib': ('geckolib-forge-1.20.1-4.8.4.jar', '50e1407869ef0e909e3bdda9328b8bd7db03fdc0'),
    'alexsmobs': ('alexsmobs-1.22.9.jar', 'dbf93d2f1da19e16739e91e8ea0fc6f4bc2f228f'),
    'born_in_chaos_v1': ('born_in_chaos_[Forge]1.20.1_1.7.5.jar', '4d616e1ccef4c55e14b04ca63228d826f4fdda5e'),
    'biomancy': ('biomancy-neoforge-1.20.1-2.9.8.1-alpha.0.jar', '1bd1a270f9c974296ff4000fabe117eafd3fa6f2'),
}


MOD_ID = 'bons_space_program'


EPOCH = (2026, 10, 25, 0, 0, 0)


FORGE = '1.20.1-47.4.16'


MC_SRG = '1.20.1-20230612.114412'


NESTED_FROM = ('valkyrienskies', 'kotlinforforge', 'create', 'computercraft', 'vs_clockwork')


def nested_jars(jar, out_dir, depth=3):
    """Jar-in-jar libraries (META-INF/jars and META-INF/jarjar), up to 3 levels, cached by name."""
    out_dir.mkdir(parents=True, exist_ok=True)
    found = []
    with zipfile.ZipFile(jar) as z:
        for n in z.namelist():
            if (n.startswith('META-INF/jars/') or n.startswith('META-INF/jarjar/')) and n.endswith('.jar'):
                dest = out_dir / n.rsplit('/', 1)[1]
                if not dest.exists():
                    dest.write_bytes(z.read(n))
                found.append(dest)
    if depth > 1:
        for inner in list(found):
            found += [p for p in nested_jars(inner, out_dir, depth - 1) if p not in found]
    return found


def compile_access_jar():
    """Forge's access transformer makes BlockEntityType$BlockEntitySupplier and CriteriaTriggers.register (m_10595_)
    public at run time; mirror that for javac only (from the ships and logistics builds). Never packaged or installed."""
    sys.path.insert(0, str(BASE / 'tools'))
    from classpatch import ClassFile, u2, u4, p2
    universal = LIBS / f'net/minecraftforge/forge/{FORGE}/forge-{FORGE}-universal.jar'
    with zipfile.ZipFile(universal) as z:
        at = z.read('META-INF/accesstransformer.cfg').decode()
    flat = ' '.join(at.replace('\r', '').split())
    for needle in ('public net.minecraft.world.level.block.entity.BlockEntityType$BlockEntitySupplier',
                   'public net.minecraft.advancements.CriteriaTriggers m_10595_'):
        if needle not in flat:
            raise SystemExit(f"Forge's access transformer no longer has: {needle}")
    original = CLIENT_LIBS / f'net/minecraft/client/{MC_SRG}/client-{MC_SRG}-srg.jar'
    jar = BASE / 'build/compile-access.jar'
    jar.parent.mkdir(parents=True, exist_ok=True)
    names = ['net/minecraft/world/level/block/entity/BlockEntityType.class',
             'net/minecraft/world/level/block/entity/BlockEntityType$Builder.class',
             'net/minecraft/world/level/block/entity/BlockEntityType$BlockEntitySupplier.class',
             'net/minecraft/advancements/CriteriaTriggers.class']
    with zipfile.ZipFile(original) as source, zipfile.ZipFile(jar, 'w') as dest:
        for name in names:
            raw = source.read(name)
            cf = ClassFile(raw)
            data = bytearray(raw)
            if name.endswith('$BlockEntitySupplier.class'):
                data[cf.body_off:cf.body_off + 2] = p2((u2(data, cf.body_off) & ~6) | 1)
            if name.endswith('CriteriaTriggers.class'):
                hits = [m for m in cf.methods if m[0] == 'm_10595_']
                if len(hits) != 1:
                    raise SystemExit(f'CriteriaTriggers: {len(hits)} m_10595_ methods')
                start = hits[0][2]
                data[start:start + 2] = p2((u2(data, start) & ~6) | 1)
            p = cf.tail_off + 2
            for _ in range(u2(raw, cf.tail_off)):
                if cf.utf(u2(raw, p)) == 'InnerClasses':
                    q = p + 8
                    for _ in range(u2(raw, p + 6)):
                        ci = u2(raw, q)
                        entry = cf.cp[ci] if ci else None
                        cname = cf.utf(u2(entry[1], 0)) if entry else ''
                        if cname.endswith('$BlockEntitySupplier'):
                            data[q + 6:q + 8] = p2((u2(raw, q + 6) & ~6) | 1)
                        q += 8
                p += 6 + u4(raw, p + 2)
            dest.writestr(name, bytes(data))
        for name, (make_public, fields) in SURFACE_ACCESS.items():
            dest.writestr(name, open_surface_access(source.read(name), make_public, fields))
    return jar


SURFACE = 'net/minecraft/world/level/levelgen/SurfaceRules'


SURFACE_ACCESS = {
    SURFACE + '.class': (False, ()),
    SURFACE + '$Condition.class': (True, ()),
    SURFACE + '$SurfaceRule.class': (True, ()),
    SURFACE + '$Context.class': (True, ('f_189546_', 'f_189547_', 'f_189557_', 'f_189540_', 'f_224614_', 'f_189548_',
                                         'f_189560_', 'f_189559_', 'f_189544_', 'f_189535_')),
    # lane mars_a3 (third cost pass): bons_space_program:compiled reads vanilla's rule records (their accessors are
    # public; the records are package-private) and interior / compiled read stoneDepthBelow (f_189559_); compiled resolves
    # y anchors with the context's WorldGenerationContext (f_189544_)
    SURFACE + '$SequenceRuleSource.class': (True, ()),
    SURFACE + '$TestRuleSource.class': (True, ()),
    SURFACE + '$BlockRuleSource.class': (True, ()),
    SURFACE + '$NotConditionSource.class': (True, ()),
    SURFACE + '$StoneDepthCheck.class': (True, ()),
    SURFACE + '$YConditionSource.class': (True, ()),
    # lane mars_a3 (the giants task): compiled reads noise thresholds and the vertical gradient's anchors (record
    # accessors), and the surface pass's default block (Context f_189535_ system -> SurfaceSystem f_189904_ defaultBlock)
    SURFACE + '$NoiseThresholdConditionSource.class': (True, ()),
    SURFACE + '$VerticalGradientConditionSource.class': (True, ()),
    'net/minecraft/world/level/levelgen/SurfaceSystem.class': (False, ('f_189904_',)),
}


SURFACE_INNER = (SURFACE + '$Condition', SURFACE + '$Context', SURFACE + '$SurfaceRule', SURFACE + '$SequenceRuleSource',
                 SURFACE + '$TestRuleSource', SURFACE + '$BlockRuleSource', SURFACE + '$NotConditionSource',
                 SURFACE + '$StoneDepthCheck', SURFACE + '$YConditionSource', SURFACE + '$NoiseThresholdConditionSource',
                 SURFACE + '$VerticalGradientConditionSource')


def open_surface_access(raw, make_public, fields):
    from classpatch import ClassFile, u2, u4, p2
    at_file = BASE / 'src/resources/META-INF/accesstransformer.cfg'
    at = ' '.join(at_file.read_text(encoding='utf-8').replace('\r', '').split()) if at_file.is_file() else ''
    cf = ClassFile(raw)
    data = bytearray(raw)
    this_name = cf.utf(u2(cf.cp[u2(raw, cf.body_off + 2)][1], 0))
    dotted = this_name.replace('/', '.')
    if make_public:
        if f'public {dotted}' not in at:
            raise SystemExit(f'access transformer lacks: public {dotted}')
        data[cf.body_off:cf.body_off + 2] = p2((u2(raw, cf.body_off) & ~6) | 1)
    p = cf.fields_off
    count = u2(raw, p)
    p += 2
    seen = set()
    for _ in range(count):
        name = cf.utf(u2(raw, p + 2))
        if name in fields:
            if f'public {dotted} {name}' not in at:
                raise SystemExit(f'access transformer lacks: public {dotted} {name}')
            data[p:p + 2] = p2((u2(raw, p) & ~6) | 1)
            seen.add(name)
        p = cf._skip_member(p)
    if seen != set(fields):
        raise SystemExit(f'{this_name}: fields not found: {sorted(set(fields) - seen)}')
    p = cf.tail_off + 2
    for _ in range(u2(raw, cf.tail_off)):
        if cf.utf(u2(raw, p)) == 'InnerClasses':
            q = p + 8
            for _ in range(u2(raw, p + 6)):
                ci = u2(raw, q)
                entry = cf.cp[ci] if ci else None
                cname = cf.utf(u2(entry[1], 0)) if entry else ''
                if cname in SURFACE_INNER:
                    data[q + 6:q + 8] = p2((u2(raw, q + 6) & ~6) | 1)
                q += 8
        p += 6 + u4(raw, p + 2)
    return bytes(data)


def javac(sources, out, cp):
    if out.exists():
        for p in sorted(out.rglob('*'), reverse=True):
            p.unlink() if p.is_file() else p.rmdir()
    out.mkdir(parents=True, exist_ok=True)
    lint = 'all,-processing,-classfile,-options,-removal,-serial,-deprecation,-this-escape,-rawtypes,-unchecked'
    args = ['--release', '17', '-encoding', 'UTF-8', '-proc:none', '-Xlint:' + lint, '-Xmaxerrs', '500',
            '-cp', os.pathsep.join(map(str, cp)), '-d', str(out), *map(str, sources)]
    argfile = out.parent / (out.name + '.args')
    argfile.write_text('\n'.join('"' + a.replace('\\', '/') + '"' for a in args), encoding='utf-8')
    r = subprocess.run([str(JDK / ('javac.exe' if os.name == 'nt' else 'javac')), '@' + str(argfile)], capture_output=True, text=True)
    log = (r.stdout + r.stderr).strip()
    (BASE / 'build/javac.log').write_text(log + '\n', encoding='utf-8')
    if r.returncode:
        print(log[-20000:])
        raise SystemExit(f'javac failed ({r.returncode}); full log build/javac.log')
    if log:
        print(f'javac: {len(log.splitlines())} warning line(s), see build/javac.log')


def write_jar(dest, payload):
    dest.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(dest, 'w', zipfile.ZIP_DEFLATED) as z:
        for name, data in sorted(payload.items()):
            info = zipfile.ZipInfo(name, EPOCH)
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, data)
    blob = dest.read_bytes()
    return {'artifact': str(dest), 'sha256': hashlib.sha256(blob).hexdigest(), 'sha1': hashlib.sha1(blob).hexdigest(),
            'size': len(blob), 'entries': len(payload)}

def classpath():
    first = [compile_access_jar(), CLIENT_LIBS / f'net/minecraftforge/forge/{FORGE}/forge-{FORGE}-client.jar',
             CLIENT_LIBS / f'net/minecraft/client/{MC_SRG}/client-{MC_SRG}-srg.jar',
             LIBS / f'net/minecraftforge/forge/{FORGE}/forge-{FORGE}-universal.jar']
    if CLIENT_LIBS != LIBS:   # the libraries of a server have no LWJGL, and the drawing code calls it
        first += [CLIENT_LIBS / f'org/lwjgl/{n}/3.3.1/{n}-3.3.1.jar' for n in ('lwjgl', 'lwjgl-opengl')]
    for p in first:
        if not p.is_file():
            raise SystemExit(f'missing {p}')
    skip = ('net/minecraft/server/', f'net/minecraftforge/forge/{FORGE}/forge-{FORGE}-server.jar')
    rest = [p for p in sorted(LIBS.rglob('*.jar')) if not p.relative_to(LIBS).as_posix().startswith(skip) and p not in first]
    mods = [path for path, _ in COMPILE.values()]
    nested = []
    for k in NESTED_FROM:
        nested += nested_jars(COMPILE[k][0], BASE / 'build/nested')
    return first + rest + mods + nested


def find_mod(folder, name, filename):
    exact = folder / filename
    if exact.is_file():
        return exact
    stem = filename.split('-')[0].split('_')[0].lower()
    hits = [p for p in sorted(folder.glob('*.jar')) if p.name.lower().startswith(stem)]
    if len(hits) != 1:
        raise SystemExit(f'compile mod {name}: {filename} not found in {folder} ({len(hits)} file(s) start with {stem!r})')
    return hits[0]


def main():
    global LIBS, CLIENT_LIBS, JDK
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument('--jdk', required=True, help='JDK 17 or newer (the folder that holds bin)')
    ap.add_argument('--libraries', required=True, help='libraries folder of a Forge install')
    ap.add_argument('--client-libraries', default='', help='where the SRG client jar and the Forge client jar are, if elsewhere')
    ap.add_argument('--mods', required=True, help='folder with the mods listed in COMPILE_FILES')
    ap.add_argument('--compare', default='', help='a released jar to compare the result with')
    a = ap.parse_args()
    JDK = Path(a.jdk) / 'bin'
    LIBS = Path(a.libraries)
    CLIENT_LIBS = Path(a.client_libraries) if a.client_libraries else LIBS
    mods = Path(a.mods)
    for name, (filename, sha1) in COMPILE_FILES.items():
        p = find_mod(mods, name, filename)
        got = hashlib.sha1(p.read_bytes()).hexdigest()
        if got != sha1:
            print(f'note: {p.name} differs from the jar the release was compiled against ({name})')
        COMPILE[name] = (p, sha1)
    classes_dir = BASE / 'build/classes'
    javac(sorted((BASE / 'src/java').rglob('*.java')), classes_dir, classpath())
    payload = {p.relative_to(classes_dir).as_posix(): p.read_bytes() for p in sorted(classes_dir.rglob('*.class'))}
    res = BASE / 'src/resources'
    for p in sorted(res.rglob('*')):
        if p.is_file():
            rel = p.relative_to(res).as_posix()
            if rel in payload:
                raise SystemExit(f'resource {rel} collides with a class')
            payload[rel] = p.read_bytes()
    version = tomllib.loads(payload['META-INF/mods.toml'].decode('utf-8'))['mods'][0]['version']
    m = write_jar(BASE / f'build/dist/{MOD_ID}-{version}.jar', payload)
    print(json.dumps({k: m[k] for k in ('artifact', 'sha256', 'size', 'entries')}, indent=1))
    if a.compare:
        with zipfile.ZipFile(a.compare) as z:
            theirs = {n: z.read(n) for n in z.namelist() if not n.endswith('/')}
        diff = sorted(n for n in payload if n in theirs and payload[n] != theirs[n])
        print(f'compare: {len(payload)} entries here, {len(theirs)} there; only here {sorted(set(payload) - set(theirs))[:10]}; '
              f'only there {sorted(set(theirs) - set(payload))[:10]}; different content {len(diff)} {diff[:20]}')
        return 1 if diff or set(payload) != set(theirs) else 0
    return 0


if __name__ == '__main__':
    sys.exit(main())
