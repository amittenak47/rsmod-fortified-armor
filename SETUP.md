# Setup

How to install the game files, run the server with fortified plates, and connect a game client to it. These steps are for Windows and for anyone who has access to this repository.

Three separate things have to work together:

| Part | What it does | Where it comes from |
| --- | --- | --- |
| Game files | The map, items, monsters, sounds and menus. The server and the client both read them. | The install step downloads them. |
| Server | Runs the world and its rules, including the plates. It has no window to play in. | The code in this repository. |
| Game client | The window that the player plays in. It draws the world and sends the player's clicks to the server. | RSProx downloads and starts it. |

## 1. Get Java and the code

The server needs Java 21. After installing it, open a new PowerShell window:

```powershell
winget install --id=EclipseAdoptium.Temurin.21.JDK -e
```

Then get the code. `OWNER/REPOSITORY` stands for the address of this repository on GitHub. While the repository is private, git asks for a GitHub account that has access to it.

```powershell
git clone https://github.com/OWNER/REPOSITORY.git RSMod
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

It took about 5 minutes in a test and needs roughly 1 GB of free space. It does three things:

1. Downloads the game files for revision 233 from OpenRS2, an archive of old game versions, into `.data\cache`.
2. Adds the shards, plates and studs to those files. This is called packing.
3. Makes a pair of keys that protect the login. `.data\game.key` is the secret one and stays with the server. `.data\client.key` is the public one, and the client needs it.

None of these files are in the repository. `.data\game.key` should never be shared.

## 3. Run the server

```powershell
.\gradlew.bat run --console=plain
```

The server is ready when it prints `Bound to ports: 43594`. Its window has to stay open while anyone plays. Ctrl+C stops it.

What the owner of the server should know:

- It accepts any name and password, and makes a new character for each new name. Players should make up a password, and not use one from another account.
- Everyone who logs in can use the admin commands.
- Other computers on the same network can join if Windows Firewall lets them. If Windows asks whether to allow Java, refusing still leaves the game playable on the same PC.

### After changing the mod

Most changes only need the server to be stopped and started again. Changes to these files also change the game files: `SmithingLocs.kt`, `ShardObjs.kt`, `ShardModels.kt` and `PlateClientScripts.kt`. After editing one of them, stop the server, pack again, and then start it:

```powershell
.\gradlew.bat packCache --console=plain
```

## 4. Connect with RSProx

> These steps come from RSProx's own instructions. They have not been tried with this server yet.

### What RSProx is

RSProx is a free, open-source program that starts the Old School RuneScape client and sits between it and a server. A program in that position is called a proxy.

It is needed here because the normal client only connects to the official game. RSProx downloads the client version that matches this server, changes the address and the key inside it, and passes everything between the two.

It also shows each message that the client and the server send. That helps when something doesn't work, because it shows whether a click reached the server and what came back.

What it does online: it downloads the client and its own updates, and it sends map keys to OpenRS2. Its recordings of each session stay on the player's PC.

### Install it

1. Open the [RSProx releases page](https://github.com/blurite/rsprox/releases).
2. Download `RSProxSetup.exe` (about 50 MB) and run it. It brings its own Java.

### Tell it about this server

RSProx calls a server a "proxy target". It learns about this one from a small settings file. Make a file named `.data\rsprox-target.yaml` with this text, unless it is already there:

```yaml
config:
  - name: RS Mod
    jav_config_url: https://client.blurite.io/jav_local_233.ws
    revision: 233.1
    modulus: PASTE_THE_MODULUS_HERE
```

Replace `PASTE_THE_MODULUS_HERE` with the long value after `Modulus:` in `.data\client.key`. The address in the file is run by the maker of RSProx. It holds standard client settings that point to the player's own PC.

Then, in RSProx:

1. On the **New** screen, press **+** next to **Proxy Target**.
2. Pick the settings file.
3. Restart RSProx.

### Play

1. Start the server and wait for `Bound to ports: 43594`.
2. In RSProx, choose **RS Mod** as the **Proxy Target**, **Default** as the **Account** and **Native** as the **Client Type**. Native is the plain Windows client.
3. Press **Launch Session**. The first start takes longer, because it downloads the client.
4. Log in with any name and password. New characters start in Lumbridge.

### RuneLite and its plugins

> **Anyone who also plays the official game with RuneLite should not pick RuneLite in RSProx.** RuneLite started that way uses the same settings folder as the normal RuneLite, `.runelite` in the user's own folder. It can change the settings and the plugin list used for the official game. The Native client does not use that folder.

RuneLite can work with this server on a PC, or a separate Windows account, where nobody uses it for the official game. The plugins come with RuneLite and work on the player's side. The server has none of its own.

RuneLite is updated together with the official game, and this server runs an older version of it. This extra line in the settings file picks RuneLite 1.11.19, the last version before the official game moved on from revision 233:

```yaml
    runelite_bootstrap_commithash: cea91b9921a3647683ba8a5c22ec75c752c91b07
```

- The plugins that are built into RuneLite should load.
- The Plugin Hub only offers this version the plugins that existed for it. Newer ones, such as 3D Replay Recorder, are not in its list.
- Plugins that look up prices or the wiki don't know the shards, plates and studs.

## 5. Try the plates

A player can type these in the game's chat box to get what one enchanted runite plate takes:

```
::invadd runite_bar 28
::invadd dragonstone 1
::invadd chisel 1
::invadd earthrune 18
::invadd waterrune 18
::invadd cosmicrune 2
::master
```

The inventory has 28 slots, so the bars have to become shards before the rest is added. `::master` sets every skill to 99, because the spell for runite plates needs Magic 68. `START-HERE.txt` lists every step and all the rules.

## If something goes wrong

| Problem | What to try |
| --- | --- |
| `Address already in use` | The server is already running in another window. Use that one, or stop it first. |
| The client can't connect | Check that the server window still shows `Bound to ports: 43594`. |
| The login fails at once | The key in the settings file may be wrong. Compare it with `.data\client.key`, then import the file again. |
| An error about the Java version | Set `JAVA_HOME` as in part 1, in the same window. |
| Items are missing or look wrong | Stop the server, pack again, and start it. |

If none of that helps, the last lines of the server window and the messages in RSProx usually show where it stopped.
