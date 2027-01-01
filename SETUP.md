# Setup

How to install the game files, run the server with fortified plates, and connect a game client to it. These steps are for Windows and for anyone who has access to this repository.

Three separate things have to work together:

| Part | What it does | Where it comes from |
| --- | --- | --- |
| Game files | The map, items, monsters, sounds and menus. The server and the client both read them. | The install step downloads them. |
| Server | Runs the world and its rules, including the plates. It has no window to play in. | The code in this repository. |
| Game client | The window that the player plays in. It draws the world and sends the player's clicks to the server. | RSProx downloads and starts it. |

## 1. Get Java and the code

Install Java 21 in PowerShell, then open a new PowerShell window:

```powershell
winget install --id=EclipseAdoptium.Temurin.21.JDK -e
```

Then get the code. `OWNER/REPOSITORY` stands for the address of this repository on GitHub. While the repository is private, git asks for a GitHub account that has access to it.

```powershell
git clone https://github.com/OWNER/REPOSITORY.git RSMod
cd RSMod
```

Every command from here on is run inside the `RSMod` folder.

Some copies of this folder have their own Java in `.gradle\mod-tools`. If that folder exists, this line makes the current PowerShell window use it:

```powershell
$env:JAVA_HOME = "$PWD\.gradle\mod-tools\jdk-21.0.13.1+2"
```

## 2. Install the game files

This is needed once per copy of the code:

```powershell
.\gradlew.bat install --console=plain
```

Download time and disk space depend on the game files and build tools. It does four things:

1. Copies the server log settings.
2. Downloads the game files for revision 233 from OpenRS2, an archive of old game versions, into `.data\cache`.
3. Adds the new items, fortified item names and mage orbits to those files. This is called packing.
4. Makes a pair of keys that protect the login. `.data\game.key` is the secret one and stays with the server. `.data\client.key` is the public one, and the client needs it.

None of these files are in the repository. `.data\game.key` should never be shared.

## 3. Run the server

```powershell
.\gradlew.bat run --console=plain
```

The server is ready when it prints `Bound to ports: 43594`. Its window has to stay open while anyone plays. Ctrl+C stops it.

> Players should log out before the server is stopped. A new character that is still logged in at that moment is never saved, and its name can't be used again.

What the owner of the server should know:

- In development mode, the server can skip password checks and gives new characters admin access. These settings come from the realm config. Use a made-up password.
- New login names can create characters. Existing names use their saved character.
- Other computers on the same network can join if Windows Firewall lets them. If Windows asks whether to allow Java, refusing still leaves the game playable on the same PC.

### After changing the mod

Most changes only need the server to be stopped and started again. Changes to these files also change the game files: `SmithingLocs.kt`, `ShardObjs.kt`, `ShardModels.kt`, `PlateSounds.kt`, `PlateClientScripts.kt`, `FortifiedObjs.kt`, `FortifiedLook.kt`, and the ones that draw the worn looks. After editing one of them, stop the server, pack again, and then start both the server and the client:

```powershell
.\gradlew.bat packCache --console=plain
```

## 4. Connect with RSProx

These notes are for Windows 11, RSProx 1.0.6 and RuneLite 1.11.19. Client versions and download links may change.

### What RSProx is

RSProx is a free, open-source program that starts the Old School RuneScape client and sits between it and a server. A program in that position is called a proxy.

It is needed here because the normal client only connects to the official game. RSProx downloads the client version that matches this server, changes the address and the key inside it, and passes everything between the two.

It also shows each message that the client and the server send. That helps when something doesn't work, because it shows whether a click reached the server and what came back.

What it does online: it downloads the client and its own updates, and it sends map keys to OpenRS2. Its recordings of each session stay on the player's PC.

### Install it

1. Open the [RSProx releases page](https://github.com/blurite/rsprox/releases).
2. Download `RSProxSetup.exe` and run it. It brings its own Java.

### Tell it about this server

RSProx calls a server a "proxy target". It learns about this one from a small settings file. Make a file named `.data\rsprox-target.yaml` with this text, unless it is already there:

```yaml
config:
  - name: RS Mod
    jav_config_url: https://client.blurite.io/jav_local_233.ws
    revision: 233.1
    modulus: PASTE_THE_MODULUS_HERE
```

Replace `PASTE_THE_MODULUS_HERE` with the long value after `Modulus:` in `.data\client.key`. The address is a client settings service used by RSProx. These local settings are meant to connect to the same PC.

Then, in RSProx:

1. On the **New** screen, press **+** next to **Proxy Target**.
2. Pick the settings file.
3. Restart RSProx.

### Play

1. Start the server and wait for `Bound to ports: 43594`.
2. In RSProx, choose **RS Mod** as the **Proxy Target**, **Default** as the **Account** and **Native** as the **Client Type**. Native is the plain Windows client.
3. Press **Launch Session**. The first start takes longer, because it downloads the client.
4. Log in with a made-up name and password. With the default development settings, new characters start in Lumbridge.

### RuneLite and its plugins

> **Anyone who also plays the official game with RuneLite should give this server its own folder first**, as described below. RSProx keeps its RuneLite settings and plugins in a folder of its own, `.rlcustom`. But it also uses `.runelite`, the folder of the normal RuneLite, for program files and logs.

RuneLite is updated together with the official game, and this server runs an older version of it. This extra line in the settings file picks a RuneLite build for revision 233:

```yaml
    runelite_bootstrap_commithash: cea91b9921a3647683ba8a5c22ec75c752c91b07
```

- The plugins that are built into RuneLite load.
- The Plugin Hub only offers this version the plugins that existed for it. Newer ones are not in its list.
- Plugins that look up prices or the wiki don't know the new items.

### A separate folder for RuneLite

RSProx and RuneLite save everything in the user's home folder. A small start script can give them another home folder, so that the normal RuneLite is never touched.

1. Make an empty folder, for example `RuneLite-RSMod`.
2. Put `rsprox-launcher.jar` from the [RSProx releases page](https://github.com/blurite/rsprox/releases) in it, inside a folder named `rsprox`.
3. Save this text as `Play-RSMod.cmd` in the new folder. Replace `PATH_TO_A_JDK` with the folder of a full JDK. The smaller kind of Java, a JRE, is not enough.

```bat
@echo off
set "HERE=%~dp0"
set "HERE=%HERE:~0,-1%"
set "JAVA_HOME=PATH_TO_A_JDK"
set "USERPROFILE=%HERE%"
set "OPENS=--add-opens=java.base/java.lang.reflect=ALL-UNNAMED --add-opens=java.base/java.lang=ALL-UNNAMED --add-opens=java.base/java.net=ALL-UNNAMED --add-opens=java.desktop/sun.awt=ALL-UNNAMED --add-opens=java.desktop/sun.awt.windows=ALL-UNNAMED --add-opens=java.desktop/sun.java2d=ALL-UNNAMED"
set "JAVA_TOOL_OPTIONS=-Duser.home="%HERE%" %OPENS%"
cd /d "%HERE%"
"%JAVA_HOME%\bin\java.exe" -jar "%HERE%\rsprox\rsprox-launcher.jar" --profile=rsmod
```

4. Start RSProx with that script from now on, add the proxy target as above, and pick **RuneLite** as the **Client Type**.

Nobody should sign in to a Jagex account in this copy. Use a made-up name for this server.

## 5. Try the plates

A player can type these in the game's chat box to get what one enchanted runite plate takes:

```
::invadd hammer 1
::invadd runite_bar 3
::invadd dragonstone 1
::invadd chisel 1
::invadd earthrune 18
::invadd waterrune 18
::invadd cosmicrune 2
::master
::tele 0 49 53 52 33
```

`::master` sets every skill to 99, because runite needs Smithing 85 and the spell for runite plates needs Magic 68. `::tele 0 49 53 52 33` goes to an anvil. Click a finished plate in the inventory to put it on the best armor the character is wearing. To choose the piece, right-click the armor and pick Fortify. Unfortify takes a plate off again. `START-HERE.txt` lists every step and all the rules.

For metal fabric, these are the materials of one runite fabric for black dragonhide:

```
::invadd runite_shards 10
::invadd dragon_leather_black 3
::invadd needle 1
::invadd thread 1
```

Blighted plates and fabric only work in the Wilderness. `::tele 0 48 55 15 15` goes to its edge.

## If something goes wrong

| Problem | What to try |
| --- | --- |
| `Address already in use` | The server is already running in another window. Use that one, or stop it first. |
| The client can't connect | Check that the server window still shows `Bound to ports: 43594`. |
| The login fails at once | The key in the settings file may be wrong. Compare it with `.data\client.key`, then import the file again. |
| An error about the Java version | Set `JAVA_HOME` as in part 1, in the same window. |
| Items are missing or look wrong | Stop the server, pack again, and start it. |

If none of that helps, the last lines of the server window and the messages in RSProx usually show where it stopped.
