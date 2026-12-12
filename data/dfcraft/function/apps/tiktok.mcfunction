execute if score @s df_tiktok matches 40.. run tellraw @s {"text":"Лента TikTok больше не радует. В Telegram разблокирован ОКТОПУС.","color":"gray"}
execute if score @s df_tiktok matches ..39 if score @s df_cool matches 1.. run function dfcraft:cooldown
execute if score @s df_tiktok matches ..39 if score @s df_cool matches ..0 run function dfcraft:apps/tiktok_reward
