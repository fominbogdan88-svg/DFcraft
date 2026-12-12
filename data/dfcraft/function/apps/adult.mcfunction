scoreboard players set @s df_confirm 1
tellraw @s [{"text":"Pornhub: продолжить? Контент не показывается. ","color":"gold"},{"text":"[Да]","color":"green","clickEvent":{"action":"run_command","value":"/trigger df_phone set 10"}},{"text":"  "},{"text":"[Нет]","color":"red","clickEvent":{"action":"run_command","value":"/trigger df_phone set 11"}}]
