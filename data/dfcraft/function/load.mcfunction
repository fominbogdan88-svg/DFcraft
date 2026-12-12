scoreboard objectives add df_init dummy
scoreboard objectives add df_dop dummy
scoreboard objectives add df_addict dummy
scoreboard objectives add df_tiktok dummy
scoreboard objectives add df_phone trigger
scoreboard objectives add df_chat trigger
scoreboard objectives add df_clock dummy
scoreboard objectives add df_cool dummy
scoreboard objectives add df_horror dummy
scoreboard objectives add df_walk minecraft.custom:minecraft.walk_one_cm
scoreboard objectives add df_temp dummy
scoreboard objectives add df_confirm dummy
bossbar add dfcraft:addiction {"text":"Зависимость на сервере (максимум)","color":"dark_purple"}
bossbar set dfcraft:addiction max 100
bossbar set dfcraft:addiction color purple
bossbar set dfcraft:addiction style notched_20
tellraw @a {"text":"DFcraft загружен. Откройте книгу-телефон или введите /trigger df_phone.","color":"light_purple"}
