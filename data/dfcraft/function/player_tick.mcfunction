scoreboard players enable @s df_phone
scoreboard players enable @s df_chat
execute if score @s df_phone matches 1.. run function dfcraft:phone/dispatch
execute if score @s df_chat matches 1.. run function dfcraft:chat
scoreboard players add @s df_clock 1
execute if score @s df_clock matches 20.. run function dfcraft:second
