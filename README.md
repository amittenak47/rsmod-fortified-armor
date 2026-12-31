# Fortified armor

This repo is for testing what fortified armor pieces would feel like in Old School RuneScape.

Players turn metal bars into plates and put them on the armor they are wearing. The plates make that armor stronger, but attacks can break them off again.

## The new items

| Metal | Shards | Armor plate | Fortified plate | Studs | Enchanted plate | Defence | Enchanting adds |
| --- | :---: | :---: | :---: | :---: | :---: | --- | --- |
| Iron | ![Iron shards](docs/images/plates/iron_shards.png) | ![Iron armor plate](docs/images/plates/iron_armor_plate.png) | ![Iron fortified plate](docs/images/plates/iron_fortified_plate.png) | ![Sapphire studs](docs/images/plates/sapphire_studs.png) | ![Iron enchanted fortified plate](docs/images/plates/iron_enchanted.png) | +0.5 | +2 melee accuracy |
| Steel | ![Steel shards](docs/images/plates/steel_shards.png) | ![Steel armor plate](docs/images/plates/steel_armor_plate.png) | ![Steel fortified plate](docs/images/plates/steel_fortified_plate.png) | ![Emerald studs](docs/images/plates/emerald_studs.png) | ![Steel enchanted fortified plate](docs/images/plates/steel_enchanted.png) | +1 | +4 melee accuracy |
| Mithril | ![Mithril shards](docs/images/plates/mithril_shards.png) | ![Mithril armor plate](docs/images/plates/mithril_armor_plate.png) | ![Mithril fortified plate](docs/images/plates/mithril_fortified_plate.png) | ![Ruby studs](docs/images/plates/ruby_studs.png) | ![Mithril enchanted fortified plate](docs/images/plates/mithril_enchanted.png) | +1.5 | +2 melee accuracy, +2 strength |
| Adamantite | ![Adamantite shards](docs/images/plates/adamantite_shards.png) | ![Adamantite armor plate](docs/images/plates/adamantite_armor_plate.png) | ![Adamantite fortified plate](docs/images/plates/adamantite_fortified_plate.png) | ![Diamond studs](docs/images/plates/diamond_studs.png) | ![Adamantite enchanted fortified plate](docs/images/plates/adamantite_enchanted.png) | +2 | +2 melee strength |
| Runite | ![Runite shards](docs/images/plates/runite_shards.png) | ![Runite armor plate](docs/images/plates/runite_armor_plate.png) | ![Runite fortified plate](docs/images/plates/runite_fortified_plate.png) | ![Dragonstone studs](docs/images/plates/dragonstone_studs.png) | ![Runite enchanted fortified plate](docs/images/plates/runite_enchanted.png) | +2.5 | +4 melee strength |

## How it works

1. Use bars on a furnace. Each bar becomes 5 shards.
2. Combine 140 shards into an armor plate.
3. Use the armor plate on an anvil to make a fortified plate.
4. Optional: cut a gem into studs with a chisel, and cast that gem's enchant spell on the plate for an extra bonus.
5. Use the plate on a piece of worn armor. The slot shows how much defence was added.

A piece of armor holds up to 3 plates, and 3 pieces can be fortified at a time. It works on any armor except defenders. Each attack on the player has a 22.5% chance to break a plate. The armor itself stays as it is.

![Walkthrough: 28 bars become 140 shards, an armor plate and a fortified plate, which is enchanted and used on worn armor](docs/images/plates/walkthrough.gif)

_This is a recording of [fortified-plates.html](fortified-plates.html), a page with a small copy of the rules. It is not game footage. To click through it, download that file and open it in a browser._

## Try it in the game

- [SETUP.md](SETUP.md): how to install the game files, run the server and connect a client
- [START-HERE.txt](START-HERE.txt): every step and rule, and which file to change for each

## What it runs on: RS Mod

[![revision][rev-badge]][patch] [![license][license-badge]][isc] [![chat][discord-badge]][discord] [![Github Actions][core-ci-badge]][core-ci] [![Github Actions][nightly-ci-badge]][nightly-ci]

The plates are added to [RS Mod](https://github.com/rsmod/rsmod), an open-source RuneScape game server. The rest of this page is RS Mod's own README. Its install steps get RS Mod without the plates, so use [SETUP.md](SETUP.md) for this repo.

### Requirements
This project requires **[Java 21][java] or later**.

_Check out the [Installing Java](#installing-java) section for setup instructions._

### Installation
- #### IntelliJ
    - On the top-left toolbar: _File → New → Project from Version Control_ ([reference](docs/images/setup1.png))
    - In the **Clone Repository** window: _URL → `https://github.com/rsmod/rsmod.git`_ ([reference](docs/images/setup2.png))
    - In the **Open Project** pop-up that appears: _This Window_ or _New Window_ (personal choice) ([reference](docs/images/setup3.png))
    - Once the project loads, you'll see a **Load Gradle Project** option: ([reference](docs/images/setup4.png))
    - Click on **Load Gradle Project** and wait for the process to finish
    - On the top-right **Run / Debug Configurations**: _GameServer_ ([reference](docs/images/setup5.png))
    - Now click on the **_Run 'GameServer'_** button: ([reference](docs/images/setup6.png))
    - The first time running the server will automatically download all the required game files.
    - You will see eventual "progress" output in the console: ([reference](docs/images/setup7.png))
    - Now that your development environment is set up, any following runs will be much faster.
    - _Note: a default "logback" configuration file may have been picked up. To fix the default logging in console, simply restart the server._
- #### CLI
  ```sh
  git clone https://github.com/rsmod/rsmod.git
  cd rsmod
  gradlew install --console=plain && gradlew run --console=plain
  ```

_RS Mod is compatible with [RSProx][rsprox]. It is the most readily-available client to use for the game-server._

_Check out the [Compatible Clients](#compatible-clients) section for more information._

### Installing Java
##### Where to download Java 21:
- **[Adoptium OpenJDK 21 LTS][adoptium-download]** _Recommended option (free & open-source)_
- **[OpenJDK 21][openjdk-download]**
- **[Oracle JDK 21][oracle-download]** _Requires Login_

##### Installing via Package Manager:
- **Linux/macOS:** Using [SDKMAN!][sdkman]
  ```sh
  sdk install java 21.0.7-tem
  ```
- **macOS:** Using [Homebrew][homebrew]
  ```sh
  brew install openjdk@21
  ```
- **Windows**: Using [WinGet][winget]
  ```sh
  winget install --id=EclipseAdoptium.Temurin.21.JDK  -e
  ```

### Compatible Clients
We highly suggest using [RSProx][rsprox] as the client-of-choice:

- Free & open-source
- Actively maintained
- Allows inspection of individual packets sent to/from the server
- Essential for developing and verifying game mechanics

This is an invaluable tool for debugging and ensuring accurate game mechanics.

### Contributing
At this time, the project is still in its early stages and not yet ready for external contributions. Before opening it up to contributions, we want to ensure the codebase and API are well-defined and that clear guidelines are in place for contributors.

Stay tuned for updates as the project matures!

### License
RS Mod is available under the terms of the ISC license, which is similar to the 2-clause BSD license. The full copyright notice and terms are available in the [LICENSE][license] file.

### Links
* [Discord][discord]

[isc]: https://opensource.org/licenses/ISC
[license]: https://github.com/rsmod/rsmod/blob/main/LICENSE.md
[license-badge]: https://img.shields.io/badge/license-ISC-informational
[discord]: https://discord.gg/UznZnZR
[discord-badge]: https://img.shields.io/discord/550024461626114053?color=%237289da&logo=discord
[patch]: https://oldschool.runescape.wiki/w/Update:Doom_Combat_Achievements
[rev-badge]: https://img.shields.io/badge/revision-233-important
[core-ci]: https://github.com/rsmod/rsmod/actions/workflows/core-ci.yml
[core-ci-badge]: https://github.com/rsmod/rsmod/actions/workflows/core-ci.yml/badge.svg?branch=main
[nightly-ci]: https://github.com/rsmod/rsmod/actions/workflows/nightly-ci.yml
[nightly-ci-badge]: https://github.com/rsmod/rsmod/actions/workflows/nightly-ci.yml/badge.svg?branch=main
[java]: https://openjdk.java.net/projects/jdk/21/
[adoptium-download]: https://adoptium.net/temurin/releases/?version=21
[openjdk-download]: https://jdk.java.net/archive/
[oracle-download]: https://www.oracle.com/java/technologies/javase/jdk21-archive-downloads.html
[sdkman]: https://sdkman.io/
[homebrew]: https://brew.sh/
[winget]: https://learn.microsoft.com/en-us/windows/package-manager/winget/
[rsprox]: https://github.com/blurite/rsprox
