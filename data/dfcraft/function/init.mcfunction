scoreboard players set @s df_init 1
scoreboard players set @s df_dop 60
scoreboard players set @s df_addict 0
scoreboard players set @s df_tiktok 0
scoreboard players set @s df_clock 0
scoreboard players set @s df_cool 0
scoreboard players set @s df_horror 0
function dfcraft:phone/give
tellraw @s {"text":"Вы получили телефон-книгу. Откройте её и нажимайте на приложения. Шкала — игровая условность, а не медицинская модель.","color":"aqua"}
