# Stray KDR - Clan War Tracker (Fabric, Minecraft 26.3, Lunar Client compatible)

Requirements: JDK 25, Gradle 9.6+, Fabric Loader 0.19.5+, Fabric API 0.165.0+26.3 (or newer for 26.3)

Build:   gradle wrapper   (once)   then   ./gradlew build   ->   build/libs/straykdr-1.0.0.jar
Check https://fabricmc.net/develop for the newest loader / Fabric API / Loom versions and edit gradle.properties.

Install on Lunar Client:
  1. Lunar launcher -> add profile -> choose Fabric -> Minecraft 26.3 (Lunar Client option ON).
  2. Profile gear icon -> Mods tab -> drag the straykdr jar in (and Fabric API if Lunar does not add it).
  3. Launch, join eu.stray.gg / na.stray.gg.

Keys / commands (all English):
  K                      open War Tracker GUI
  /kdr                   open GUI
  /kdr ally <clan>       mark clan as ALLY
  /kdr enemy <clan>      mark clan as ENEMY
  /kdr remove <clan>     clear side
  /kdr reset             reset war stats
  /kdr hud               toggle HUD overlay
  /kdr debug             print raw chat lines (to find the real death-message format)
  /kdr reload            reload config/straykdr.json
  /kdr template add <text>   add a custom death message, e.g.
                             /kdr template add {killer} ate {victim} like a carrot
  /kdr template list|remove <n>
  /kdr last              show the last death-looking line that matched no template
  /kdr setclan <player> <clan>   manually tell the mod a player's clan
  /kdr whois <player>    show what the mod can see about a player (team prefix, tab name, nametag)

If nothing is counted: /kdr debug, kill someone, then adjust "killRegex" in config/straykdr.json
(required named groups: victim, killer; optional: victimClan, killerClan).

If a future MC version breaks the build: all version-sensitive calls are in Compat.java,
GUI drawing is in WarScreen.java (GuiGraphicsExtractor API).

Clan lookup (the server shows clans only in the /guild who GUI):
  /kdr lookup <nick>     runs "/guild who <nick>", reads "Guild <Clan>" from the GUI title, closes the GUI
  /kdr lookupall         look up every player whose clan is still unknown (one every ~1.5 s)
  /kdr autolookup        toggle automatic lookups after kills (OFF by default; GUI flashes on your screen)
  /kdr dumpgui           print the item names/lore of the last guild GUI (used to find the member count)
Clans found this way are cached, and earlier kills of that player are added to his clan retroactively.
