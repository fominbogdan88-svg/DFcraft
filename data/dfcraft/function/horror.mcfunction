scoreboard players set @s df_horror 90
summon minecraft:wither_skeleton ~3 ~ ~ {CustomName:'{"text":"Тень пустоты","color":"dark_gray"}',PersistenceRequired:0b,HandItems:[{},{}]}
playsound minecraft:entity.warden.ambient master @s ~ ~ ~ 1 0.6
tellraw @s {"text":"Из пустоты приходит Тень... Двигайтесь и сделайте перерыв от телефона.","color":"dark_gray"}
