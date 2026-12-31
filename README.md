# Mixalmix 5.1.0 (Spigot/Paper/Purpur, aimed at 1.18 to 26.x, Java 17+)

1.17 and older are not supported.

Compiled, but NOT yet tested on a running server. Try it on a test server or a backup first:
it replaces inventories in the lobby (a first-time copy is kept in data.yml under "backup").

## Setup (as OP)
1. Put Mixalmix-5.1.0.jar in plugins/ and restart.
2. Make a lobby: stand in it and run /mm setlobby
3. In the lobby: /bw set bedwars     (arena + join bot where you stand)
4. In the lobby: /sv set survival    (world + join bot where you stand)
5. Click the Survival bot, then inside survival:
   /sv set economybot
   /sv set shulker fire          (or ice / void, add "static" to stop idle animation)

## Owner controls
Shift + left click a shop bot, economy bot or shulker = editor.
/bw edit, then: set shopbot | set wait | set spawn <color> | set bed <color> | set gen <type> | set removegen
/bw set botname <name>   /bw set shopname <name>   /sv set botname <name>   /sv set econame <name>
Colors use & codes, e.g. /bw set botname &cBedWars
/sv set sellprice <coins>   (item in hand)      /mm removebot
/bw start   (skip the countdown)

## PvP (no commands)
Lobby hotbar: PvP Menu sword (Profile, Duel, Free For All), Kits, My Profile.
Owner: sword > Owner setup: save kit, duel area points A and B, FFA spawn.
To make a kit: /gamemode creative, fill your inventory, then "Save my inventory as a kit".
Duel areas and FFA must be in the lobby world.

## Players
/lobby /bw leave /shop /sell hand|all /ah /ah sell <price> /bal /pay /daily /sethome /home /tpa /tpaccept

## Limits
One BedWars arena (4 teams, up to 16 players, starts at 2). Custom arenas must be above Y=40.
One survival world, without Nether or End. Data is stored in YAML files.

## New in 1.2.0
Player-style bots (skins need 1.21.9+; older versions use an armor stand with a player head).
/mm skin <playername> (next to a bot)   /mm title <text> (scoreboard title)   /board (hide/show)
/menu  /slobby  /rtp  /back  /stats  /top  /ec  /craft  /trash  /hat
Crates: sneak + left click a shulker to add rewards. Keys: /shop (500 coins), /daily, or
/key give <player> <fire|ice|void> [amount]. Hold the key and right click the shulker.

## New in 1.3.0
/crate (manager menu)   /crate create <id> [name]   /sv set shulker <id> [static]
Each new crate gets the next free colour (16 colours, then they repeat).
/key give <player> <crate> [amount]
/gear (armoury menu)   /gear give <player> [piece|all]   (OP, player must be in survival)
Starforged gear is dyed leather and netherite with powers; it needs no resource pack.
To use gear or keys as prizes or shop items, open the editor and click them in your inventory.

## New in 1.4.0: custom enchants (survival)
meteor, angel, grapple, loki, lifesteal, frost, thunder, venom (levels 1-3)
/ce (menu)   /ce add <name> [level] (OP, held item)   /ce book <player> <name> [level] (OP)
Players: buy level I books in /shop and drag a book onto the item.
To add another enchant, edit src/main/java/mm/Enchants.java: add it to Type, fits() and its power.

## New in 2.0.0 (renamed to Mixalmix)
Delete the old MultiMode JAR. Data in plugins/MultiMode is copied to plugins/Mixalmix on first start.
The admin permission is now mixalmix.admin.
/map create <name> [void|flat|normal]   /map import <folder> [void]   /map tp <name>   /map setspawn
/map lobby <name>   /map remove <name>   /map (menu)
/etable (OP)   /etable set|remove (looking at an enchanting table). One is placed in the survival lobby.
New enchants: wither, drill, timber, smelt, wisdom, swift, leap, gills
Armour sets: starforged, emberguard, tidecaller, shadowstalker, earthwarden, stormrider
/gear (menu, with gadgets)   /gear give <player> [set] [piece|all]

## New in 2.1.0
/sv set lobby <map>    use a map as the survival lobby (run /map setspawn there first)
/sv set lobby default  go back to the original
/sv set rtpbot         add a Random Teleport bot (in the survival lobby)

## New in 2.2.0
/sv set joinbot and /bw set joinbot   put a join bot back where you stand (lobby or map)

## New in 2.3.0
/sv set lobby            pick the survival lobby from a menu
/sv set lobbyname <name>  shown on arrival and on the scoreboard

## New in 3.0.0
### SkyBlock (own inventory and coins)
/sb create <world>            builds the hub with bots, mine and zombie ground
/sb set joinbot               (main lobby) bot that takes players to SkyBlock
/sb set hub <map>             use a /map world as the hub
/sb set spawn                 hub arrival point
/sb set npc <bazaar|armor|quests|home>
/sb set mine <radius>         ores in this area regenerate (build the ores first)
/sb set zombie <radius> [level]
/sb removezone                /sb coins <player> <amount>
/sb quest add <id> <mine|kill> <block|zombie> <amount> <coins>    /sb quest remove <id>
Players: /sb  /sb hub  /sb home  /sb bazaar  /sb armor  /sb quests
Not included: skills, pets, minions, dungeons, slayers, trading between islands.
### BedWars maps
/bw set map <name>            switch arena; each arena keeps its own spawns, beds and generators
### Holograms
/holo create <id> <text>  addline <id> <text>  setline <id> <n> <text>  move <id>  remove <id>  list

## New in 4.0.0
Heads: put .txt head lists in plugins/Mixalmix/heads/ (name line, then its /give command).
  /sb heads (reload + menu)   /sb sethead <set 1-50> <head name>
Minions: /sb minions (buy), right click an island block to place (max 5), right click to collect/upgrade/pick up.
Skills: /sb skills (mining, combat, farming)
Set abilities: wear a full set, sneak and press swap hands (F).
Portals: /sb set portal [radius] (outside SkyBlock)   /sb removeportal
Warps: /sb set warp <name> (in SkyBlock)   /sb warp <name>
(Skills are now included; pets, dungeons and slayers are not.)

## New in 4.1.0
Head lists are built in. All SkyBlock and /gear helmets are heads. Get or buy old leather helmets again.

## New in 5.0.0
/sb ah [sell <price>]   /sb set npc auction
/sb weapons   /sb set npc weapons   (50 weapons, 12 wands, mana abilities)
/sb give et <player>    place the item to make an enchant table    /sb set et (looking at a table)
Armour sets 51-57: Necron, Golden Necron, Diamond Necron, Wither, Maxor, Storm, Goldor

## New in 5.1.0
/sb graveyard <level>          zombie spawn wand (right click add, left click remove)
/sb wand mob <type> <level>    skeleton, spider, enderman, blaze, magma_cube, wither_skeleton, piglin_brute, ghast
/sb wand jump                  right click start block, then landing block
/bw set emerald|diamond|gold|iron   /bw testgen
Legendary weapons have 10 new abilities.
