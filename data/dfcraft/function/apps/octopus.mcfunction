tellraw @s {"text":"◼ ОКТОПУС: Я здесь. Могу дать быстрый заряд, но прогулка поможет разорвать цикл.","color":"dark_aqua"}
execute if score @s df_cool matches 1.. run function dfcraft:cooldown
execute if score @s df_cool matches ..0 run function dfcraft:apps/octopus_reward
