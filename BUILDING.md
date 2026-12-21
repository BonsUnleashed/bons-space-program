# Building Bons Space Program

The repository holds everything that goes into the released jar:

- `src/java`: the Java sources. They use Minecraft's SRG names (the names a Forge production install runs with), so no mapping step is needed. Mixins are written without a refmap (`remap = false`).
- `src/resources`: every other file of the jar as it ships (assets, data, mixin configs, `META-INF`, the built-in resource pack). Worldgen data and creature art are stored in their final form.
- `tools/classpatch.py`: a small class-file reader the build uses to prepare one compile-only jar (see below).
- `build.py`: compiles the sources and writes the jar. Python 3.11 or newer, standard library only.

## What you need

1. A JDK 17 or newer (the release is compiled with JDK 21 and `--release 17`).
2. A Minecraft folder with Forge 1.20.1-47.4.16 installed for the client. Its `libraries` folder provides Minecraft's SRG client jar and Forge's jars.
3. A folder with the mods the code compiles against. The file names and versions are listed in `build.py` (`COMPILE_FILES`). Most are optional at run time; all are needed to compile.

## Build

```
py build.py --jdk "C:\Program Files\Java\jdk-21" --libraries "%APPDATA%\.minecraft\libraries" --mods path\to\compile-mods
```

The jar is written to `build/dist`. Add `--compare path\to\released.jar` to list every entry that differs from a released jar.

## Access for the compiler

Forge opens a few Minecraft classes at run time through access transformers (Forge's own and this mod's `src/resources/META-INF/accesstransformer.cfg`). `javac` does not read access transformers, so `build.py` writes `build/compile-access.jar`, a copy of those few classes with the same members made public, and puts it first on the class path. The build stops if it would open anything the access transformers do not. That jar is never packaged.
