execute unless score @s df_confirm matches 1 run tellraw @s {"text":"Сначала откройте подтверждение в телефоне.","color":"gray"}
execute if score @s df_confirm matches 1 if score @s df_cool matches 1.. run function dfcraft:cooldown
execute if score @s df_confirm matches 1 if score @s df_cool matches ..0 run function dfcraft:apps/adult_reward
scoreboard players set @s df_confirm 0
