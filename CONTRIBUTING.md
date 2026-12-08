# Contributing to Cubism

Read [DESIGN.md](DESIGN.md) first. It gives the core model of the cube that every system obeys.

## What we accept

This is a fork of Cubism. It accepts pull requests for fixes, new features, support for other mods and shader packs, and corrections to the documentation.

- For a large feature, open an issue first so that the design can be talked over.
- Ask before you add a dependency. This includes libraries, test frameworks, Gradle plugins and Maven repositories. A mod that you add support for needs no question (see "Add support for a mod").
- Keep a pull request to one change, with no new formatting or new names in other files.

AI coding agents must also obey [AGENTS.md](AGENTS.md).

## Report a bug

Open an issue with the **Bug report** template. Attach `logs/latest.log` and a screenshot. Many problems occur only near an edge, so give the F3 position.

## How the cube is stored

Each face is stored upright, in its own region along +X. A face is the pyramid wedge `max(|x|, |z|) <= y - centerY` of its region. As a result, each face is a vanilla world in which the local up is world up. `SeamLayout` changes storage positions to cube positions and back.

Most mod conflicts come from this layout. A mod that reads or draws by storage position gets six wedges in a row, not a cube. The diagonal between two wedges is a seam. Rendering, light, block updates and entities cross a seam with a 90 degree turn.

## Where the code is

The mod is built for Fabric and for NeoForge. The code is in three Gradle projects and one shared source tree:

| Project | Contents |
|---|---|
| `common` | All code that needs only Minecraft, Mixin and MixinExtras: the features, their mixins, the assets and data, and the mixin configs `cubism.mixins.json` and `cubism.client.mixins.json`. It compiles against vanilla Minecraft, so a class of a loader cannot slip in. `src/main` holds the code of both sides and `src/client` the code of the client only. |
| `compat` | The support for other mods. It is not a Gradle project: each loader compiles it against its own builds of those mods, which are other jars. |
| `fabric` | The Fabric entrypoints, all code that uses Fabric API, the Indigo mixins and `fabric.mod.json`. Its jar also holds the compiled common and compat code. |
| `neoforge` | The NeoForge entrypoints, all code that uses NeoForge, its data (the biome modifier that adds the core cavern) and `neoforge.mods.toml`. Its jar also holds the compiled common and compat code. |

The common code reaches the loader through small interfaces in `dev.cubism.platform` and `dev.cubism.client.platform`: `Platform` for registration, networking and paths, `ClientPlatform` for the client network, and `CompatLinks` for the calls into the support for other mods. Each loader implements them and lists its classes in `META-INF/services`. Events go the other way: the entrypoint of each loader calls the hooks of `CubismMod`, `CubeNetworking` and `CubismClient`. Put new code in `common` unless it needs a loader.

The mixins of `common` apply to vanilla Minecraft on Fabric and to the Minecraft that NeoForge patches. Choose injection points that exist in both, and test a new mixin on both loaders. Where NeoForge moves the vanilla code, for example into the fluid types of NeoForge, a NeoForge-only mixin in `cubism.neoforge.mixins.json` does the same work there.

Each package holds one feature. The mixins of a feature are in a subpackage of `mixin` with the same name, for example `mixin.structure`.

| Package | Contents |
|---|---|
| `dev.cubism.cube` | The shape of the cube (`SeamLayout`), its gravity (`CubeGravity`), the paths over edges and the sizes |
| `dev.cubism.seam` | Blocks, light, updates and entities across a seam |
| `dev.cubism.system` | The solar system: the orbits, the seed of each planet, rockets in space and the flight between planets |
| `dev.cubism.worldgen` | Terrain, biomes, pregeneration and the Customize settings |
| `dev.cubism.worldgen.structure` | Structures and features that meet an edge |
| `dev.cubism.gravity` | Steadfast, the gravity of entities and the Floor and Roof Nether |
| `dev.cubism.core` | The bedrock cube at the center and its heavy cores |
| `dev.cubism.time` | The local time of each face |
| `dev.cubism.loot` | Other sources for the loot of structures that can be missing |
| `dev.cubism.client` | The camera and the movement of the player over an edge |
| `dev.cubism.client.render` | Seam rendering, sky, clouds, weather and the planet view |
| `dev.cubism.client.gui` | The Solar System and Customize screens |
| `dev.cubism.client.compat` | Support for other mods, one package for each mod id |
| `dev.cubism.debug`, `dev.cubism.client.debug` | Debug commands and load traces |

## Add support for a mod

Each integration has its own package and its own mixin config. Fabric and NeoForge compile the same sources of an integration against the Fabric and the NeoForge jars of the mod, so the integrations are in `compat`:

| Part | Location |
|---|---|
| Mixins | `compat/src/client/java/dev/cubism/client/compat/<mod id>/mixin/` |
| Helper classes | `compat/src/client/java/dev/cubism/client/compat/<mod id>/` |
| Mixin config | `compat/src/client/resources/cubism.compat.<mod id>.mixins.json` |

The integrations with Chunky and Lithostitched act on the server, so they are in `compat/src/main` instead. Code that differs between the Fabric and the NeoForge build of a mod goes into the loader project, in the same package. For example, Chunky has `FabricWorldMixin` in `fabric` and `NeoForgeWorldMixin` in `neoforge`, so each loader has its own `cubism.compat.chunky.mixins.json`. When the common code must call an integration, add the call to `CompatLinks` and `LoadedCompatLinks`.

`CompatMixinPlugin` applies a config only when the mod with that id is loaded. Each loader has its own plugin with this name. It takes the id from the package name, so the package name must be the exact mod id, which must be the same on both loaders.

To add an integration:

1. Make the two packages for the mod id.
2. Copy `cubism.compat.sodium.mixins.json` to a new file for the mod. Change `package` and the list of mixins.
3. Add the new config to `mixins` in `fabric/src/main/resources/fabric.mod.json`, with `"environment": "client"`, and as a `[[mixins]]` entry to `neoforge/src/main/resources/META-INF/neoforge.mods.toml`.
4. Add the mod to `fabric/build.gradle` as `modClientCompileOnly` and to `neoforge/build.gradle` as `compileOnly`, both from the Modrinth Maven. Put the versions in `gradle.properties`. NeoForge runs with the names of Mojang, so its jars need no remapping.

Obey these rules:

- Do not refer to a class in a `mixin` package from outside that package. Mixin does not permit it. Put shared code in the helper package. Accessor interfaces are the exception.
- Load a class that refers to the classes of another mod only when that mod is loaded.
- Use `"defaultRequire": 1` in the config. If an injection point does not match, the game crashes when the target class loads. Thus a new version of the mod that changes the target shows at once.

## Add support for a shader pack

`IrisFaceUniforms` gives every shader pack the turned matrices of each folded face. Without more work, a pack draws the faces correctly but lights them with a tilted sun.

`CubeShaderPatch` edits the source of Complementary Unbound r5.9.3 as Iris reads it. It adds the sun, sky and clouds of the cube. Each edit replaces an exact piece of text. If a pack does not contain that text, the edit does nothing.

To support another pack:

1. Find the files of the pack that compute the sun angle, the up direction, fog and clouds.
2. Add edits for those files in `CubeShaderPatch.patch`. Use the uniforms and helper functions that the Complementary edits use.
3. Make sure that the Complementary edits do not match the new pack by accident.

Give the pack name and version in the pull request. Add screenshots of an edge at day and at night.

## Test

Do a test in game before you open a pull request. Look at an edge, walk over it, and look at the faces across it. Most bugs show at the seams, not in the middle of a face.

`./gradlew build` also runs the unit tests in `common/src/test`. Run them alone with `./gradlew test`. They cover the code that needs no running game: the orbits and the flight between planets, the rockets in space, the edge rounding of each planet, and the formats that the mod saves and sends. `GameBootstrap` starts the registries of the game for a test. The mixins do not apply in a test, so a test calls the mod's own code. When you change math that a test covers, or fix a bug in it, add a test that fails without the change.

Commit messages are plain sentences that tell what changed and why.

If your change makes a statement in README.md, DESIGN.md or this file wrong, correct the statement in the same commit. For example, update the table of other mods when you add support for a mod.
