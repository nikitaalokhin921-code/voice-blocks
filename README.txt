VOICE BLOCKS - Fabric mod for Minecraft 1.21.4

Say a block's name ("stone", "grass block", "oak log", "water", "deepslate"...)
and every block of that type in the chunk you're standing in vanishes.

INSTALL
  1. Put voice-blocks-1.0.2+1.21.4.jar and Fabric API (1.21.4) in your mods folder.
     install.bat copies it to the normal .minecraft\mods folder for you.
  2. Multiplayer: the server needs the jar + Fabric API too. Every player who
     wants to talk needs it on their client. Players without it can still join
     (they just can't use voice).

FIRST LAUNCH
  The mod downloads a free offline speech model (~40 MB) into
  config\voiceblocks. The top-left corner shows progress. After that,
  everything runs on your PC: your voice is never sent anywhere.
  Only the block name you said goes to the server.

IN GAME
  G                 turn listening on/off (rebind in Controls > Voice Blocks)
  M                 menu: pick your mic, switch Automatic / Push to talk,
                    live volume bar
  V (hold)          push to talk (only in Push to talk mode)
  Language button   in the M menu: English, Polski or Русский (each
                    language downloads a ~45-50 MB speech model the
                    first time)
  Top-left HUD      shows whether it's listening and what it heard
  /gamerule voiceBlocks false   server admins can turn it off for everyone

NOTES
  - Starts on your Windows default mic. Press M to pick another one; your
    choice is saved in config\voiceblocks\settings.properties.
  - Blocks are removed with no drops. Chest contents spill out.
  - Any word from a block name works and hits every block with that word:
    "diamond" = diamond block + both diamond ores, "oak" = every oak block,
    "stone" = stone, stone bricks, sandstone, blackstone... Say the full name
    ("oak planks") to only hit that block. Plurals work ("diamonds").
  - No cooldown and no limit on how many block types one sentence hits.
  - Source code is in src\. Rebuild with:  gradlew build
