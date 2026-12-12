scoreboard players add @s df_dop 8
scoreboard players add @s df_addict 2
scoreboard players add @s df_tiktok 1
scoreboard players set @s df_cool 4
tellraw @s {"text":"TikTok: ещё один ролик... +8 дофамина, +2 зависимости.","color":"light_purple"}
execute if score @s df_tiktok matches 40 run tellraw @s {"text":"Лента перестала работать. Проверьте Telegram: ОКТОПУС разблокирован.","color":"dark_aqua"}
