execute as @a unless score @s df_init matches 1 run function dfcraft:init
scoreboard players set #max df_temp 0
execute as @a if score @s df_addict > #max df_temp run scoreboard players operation #max df_temp = @s df_addict
execute store result bossbar dfcraft:addiction value run scoreboard players get #max df_temp
bossbar set dfcraft:addiction players @a
execute as @a run function dfcraft:player_tick
