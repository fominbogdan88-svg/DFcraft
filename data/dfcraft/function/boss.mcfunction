execute if score @s df_addict matches ..49 run tellraw @s {"text":"Назар появляется при зависимости не ниже 50.","color":"gray"}
execute if score @s df_addict matches 50.. at @s unless entity @e[type=minecraft:zombie,tag=df_nazar,distance=..64] run function dfcraft:spawn_boss
