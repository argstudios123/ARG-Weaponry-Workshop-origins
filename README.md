# MultiLoader Template

This project provides a Gradle project template that can compile Minecraft mods for multiple modloaders using a common project for the sources. This project does not require any third party libraries or dependencies. If you have any questions or want to discuss the project, please join our [Discord](https://discord.myceliummod.network).

## Getting Started

### IntelliJ IDEA
This guide will show how to import the MultiLoader Template into IntelliJ IDEA. The setup process is roughly equivalent to setting up the modloaders independently and should be very familiar to anyone who has worked with their MDKs.

1. Clone or download this repository to your computer.
2. Configure the project by setting the properties in the `gradle.properties` file. You will also need to change the `rootProject.name`  property in `settings.gradle`, this should match the folder name of your project, or else IDEA may complain.
3. Open the template's root folder as a new project in IDEA. This is the folder that contains this README.md file and the gradlew executable.
4. If your default JVM/JDK is not Java 25 you will encounter an error when opening the project. This error is fixed by going to `File > Settings > Build, Execution, Deployment > Build Tools > Gradle > Gradle JVM` and changing the value to a valid Java 25 JVM. You will also need to set the Project SDK to Java 25. This can be done by going to `File > Project Structure > Project SDK`. Once both have been set open the Gradle tab in IDEA and click the refresh button to reload the project.
5. Open your Run/Debug Configurations. Under the `Application` category there should now be options to run NeoForge projects, and under the `Gradle` category there should now be options to run Fabric projects. Select one of the client options and try to run it.
6. Assuming you were able to run the game in step 5 your workspace should now be set up.

### Eclipse
While it is possible to use this template in Eclipse it is not recommended. During the development of this template multiple critical bugs and quirks related to Eclipse were found at nearly every level of the required build tools. While we continue to work with these tools to report and resolve issues support for projects like these are not there yet. For now Eclipse is considered unsupported by this project. The development cycle for build tools is notoriously slow so there are no ETAs available.

## Development Guide
When using this template the majority of your mod should be developed in the `common` project. The `common` project is compiled against the vanilla game and is used to hold code that is shared between the different loader-specific versions of your mod. The `common` project has no knowledge or access to ModLoader specific code, apis, or concepts. Code that requires something from a specific loader must be done through the project that is specific to that loader, such as the `fabric` or `neoforge` projects.

Loader specific projects such as the `fabric` and `neoforge` project are used to load the `common` project into the game. These projects also define code that is specific to that loader. Loader specific projects can access all the code in the `common` project. It is important to remember that the `common` project can not access code from loader specific projects.

## Sustained Recoil Previewer

The in-game developer tool for tuning `sustained_firing_recoil` lives in the common module and is available on both
loaders. Open it with **Ctrl + Alt + K** while a world is loaded, or from the **Sustained Recoil Previewer** button in the
mod's configuration screen.

### Access

Opening the tool always sends an authorization request to the server. The server checks the real player permission level
(default **2**); a singleplayer/LAN host is authorized as the integrated-server owner. A regular multiplayer player, an
unpermissioned administrator and a non-operator are refused. The client never supplies an op flag and the server performs no
preview operation beyond that permission check. The configuration-screen entry stays hidden until the server has authorized
the player.

- The weapon list is built from the registered weapon items, so every loaded content-pack weapon and the development weapon
  can be selected.
- **Follow held** detects the weapon in the player's main hand when the tool opens and switches automatically when the held
  weapon changes. **Manual** keeps any selected weapon until the developer changes it. Empty hands and unsupported items
  leave the current preview untouched.
- The previewer never hardcodes a weapon: the selected weapon's own model, placements, recoil block, firing cadence and ADS
  animation configuration are loaded every time the selection changes.
- The panel edits the six schema properties independently, with both sliders and exact numeric fields.
- **Test fire** simulates a sustained burst at the weapon's own cadence; **Single shot** accepts one shot. Hip-fire and ADS
  modes use the weapon's own transition and easing, and the display reports accumulation, caps, the scaled pose and
  recovery.
- **Reset** restores the selected weapon's original resolved block. **Export JSON** writes only the
  `sustained_firing_recoil` block to `<game directory>/weapon_data/<weapon>.json`; it never modifies a content pack and
  safely replaces an earlier export.
- The window can be dragged from any empty part of its title bar, resized from every edge and corner (the bottom-right
  grip is the visible handle), minimized with `-`, and restored to its default layout with `DEF`. Edge/corner resizing keeps
  the opposite side anchored, clamps to the minimum size and the visible GUI, and highlights the grabbed border. Widgets
  always win over a window gesture, so DEF, minimize, sliders, text fields, buttons and weapon rows never start a drag or
  resize. The rectangle is saved in `config/arg_weaponry_recoil_preview_window.json`; it is clamped safely when the GUI
  scale or resolution changes.
- The vanilla crosshair is hidden for as long as the previewer screen exists, so it never sits behind the live weapon or
  the panel. The rule is tied to the screen itself and never to a setting, so ESC, Close, a screen replacement, a world
  unload or a disconnect restores the normal crosshair on the next frame.
- The preview owns a separate `SustainedRecoilController`, a separate ADS progress and a separate animation controller. It
  never touches the equipped weapon, the visual-weapon registry or the player's real recoil state, and everything is
  released when the screen closes or the world is left. Because the tool tunes the sustained layer, per-shot kickback,
  camera recoil and sway are intentionally not part of the preview.
- Press **H** to hide the panel for an unobstructed view and **Space** to toggle the simulated burst. The compact layout
  automatically condenses the controls and footer on small GUI resolutions while keeping every control inside the window.

## Building the distributions

Three root-level Gradle commands build one distribution each. They reuse the modules' normal `jar` tasks, so the archives
carry exactly the metadata, shared resources and content packs a regular build produces; no second packaging pipeline
exists. The files are collected in `build/distributions/`.

| Command | Output | Contents |
| --- | --- | --- |
| `./gradlew buildFabricJar` | `arg_weaponry-fabric-<minecraft>-<version>.jar` | The Fabric implementation and `fabric.mod.json`. NeoForge classes and metadata are not built or packaged. |
| `./gradlew buildNeoForgeJar` | `arg_weaponry-neoforge-<minecraft>-<version>.jar` | The NeoForge implementation and `META-INF/neoforge.mods.toml`. Fabric classes and metadata are not built or packaged. |
| `./gradlew buildUniversalJar` | `arg_weaponry-universal-<minecraft>-<version>.jar` | Both implementations and both loaders' metadata, with one merged copy of the common classes/resources. |

`buildFabricJar` and `buildNeoForgeJar` depend only on the matching module, so building one loader never packages the
other. `buildUniversalJar` depends on both loader jars and merges them. The two service-provider declarations cannot simply
be concatenated and handed to `ServiceLoader`: it resolves every declared provider class before comparing names, and the
provider of the loader that is not running names classes that do not exist there. The merged files are therefore read by
`LoaderServices`, which instantiates only the provider of the loader that is actually present and skips any candidate it
cannot link, so the one archive loads on either loader. The existing `./gradlew build` and the module-specific tasks
(`:fabric:build`, `:neoforge:build`, …) are unchanged.

Install exactly one of the three files. The universal jar already contains both implementations, so it must not sit next
to a loader-specific jar in the same `mods` directory: both register the same mod id.

The `build` prefix is optional: `./gradlew universalJar`, `./gradlew fabricJar`, `./gradlew neoforgeJar` (or
`neoForgeJar`) are registered aliases for those three commands and run exactly the same tasks, so either spelling
produces the file described above. Both names are listed by `./gradlew tasks --group distribution`.

Run the shared unit tests with `./gradlew :common:test`.


## Removing Platforms and Loaders
While this template has support for many modloaders, new loaders may appear in the future, and existing loaders may become less relevant.

Removing loader specific projects is as easy as deleting the folder, and removing the `include('projectname')` line from the `settings.gradle` file.
For example if you wanted to remove support for `forge` you would follow the following steps:

1. Delete the subproject folder. For example, delete `MultiLoader-Template/forge`.
2. Remove the project from `settings.gradle`. For example, remove `include('forge')`. 
