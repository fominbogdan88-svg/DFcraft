Как добавить свои песни внутрь JAR мода (Windows)

1. Скачай свежую успешную сборку DFcraft с GitHub Actions и распакуй JAR.
2. Положи JAR, DFcraft-music-private.zip и add-personal-music.ps1 в одну папку.
3. В адресной строке этой папки набери powershell и нажми Enter.
4. В открывшемся окне выполни команду, заменив имя JAR на своё:

powershell -NoProfile -ExecutionPolicy Bypass -File .\add-personal-music.ps1 -ModJar .\ИМЯ_МОДА.jar -MusicPack .\DFcraft-music-private.zip

Появится DFcraft-with-music.jar. Положи его в mods ВМЕСТО исходного DFcraft JAR, не вместе с ним. Ресурспак включать не нужно. Клиенту и серверу нужна совместимая версия мода; сами песни нужны на клиенте. Не распространяй музыку без разрешения правообладателей.
