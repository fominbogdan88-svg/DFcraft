execute if score @s df_chat matches 1 run tellraw @s {"text":"Чат игроков: используйте обычный чат сервера (T). Его видят другие игроки.","color":"aqua"}
execute if score @s df_chat matches 2 if score @s df_tiktok matches ..39 run tellraw @s {"text":"◼ ОКТОПУС заблокирован, пока TikTok не перестанет приносить дофамин.","color":"dark_gray"}
execute if score @s df_chat matches 2 if score @s df_tiktok matches 40.. run function dfcraft:apps/octopus
scoreboard players set @s df_chat 0
