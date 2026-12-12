scoreboard players set @s df_clock 0
execute if score @s df_cool matches 1.. run scoreboard players remove @s df_cool 1
execute if score @s df_horror matches 1.. run scoreboard players remove @s df_horror 1
scoreboard players remove @s df_dop 1
execute if score @s df_addict matches 60.. run scoreboard players remove @s df_dop 1
execute if score @s df_walk matches 1000.. run function dfcraft:walk
execute if score @s df_dop matches ..0 run function dfcraft:empty
execute if score @s df_dop matches 1..15 run effect give @s minecraft:darkness 2 0 true
execute if score @s df_dop matches ..0 run scoreboard players set @s df_dop 0
execute if score @s df_dop matches 101.. run scoreboard players set @s df_dop 100
execute if score @s df_addict matches ..-1 run scoreboard players set @s df_addict 0
execute if score @s df_addict matches 101.. run scoreboard players set @s df_addict 100
title @s actionbar [{"text":"Дофамин: ","color":"aqua"},{"score":{"name":"@s","objective":"df_dop"}},{"text":" / 100  |  Зависимость: ","color":"light_purple"},{"score":{"name":"@s","objective":"df_addict"}},{"text":" / 100"}]
