# SquackSRooms — SquackS Studio

Duelos 1vs1 / 2vs2 / 3vs3 / 4vs4 para Bukkit, Spigot y Paper 1.20+.

## Compilar
```
mvn clean package
```
El jar queda en `target/SquackSRooms-1.0.0.jar`. Requiere Java 17.
**ProtocolLib 5.1+** (opcional pero necesario) para el brillo por equipo visible solo para companeros.
Sin ProtocolLib el plugin funciona, pero sin brillo.

## Configurar una room de equipos (ej. 2vs2)
1. `/sqrooms create arena1 2v2`
2. `/sqrooms wand`, marca la zona de combate (clic izq / der) y `/sqrooms setarena arena1`
3. Marca la jaula -> `/sqrooms setcage arena1`. Las **paredes y el techo se colocan en el borde de esa region**, asi que debe ser una caja MAS GRANDE que las zonas de equipo (deja 1 bloque de margen por los lados y por arriba) y con suelo propio.
4. Marca la mitad roja -> `/sqrooms setteamzone arena1 red`; la azul -> `... blue`.
   **Deja al menos 1 bloque de hueco entre ambas zonas**: ese hueco se rellena con la division.
5. Parate donde corresponda: `setspawn arena1 red`, `setspawn arena1 blue`, `setcenter arena1`, `setlobby arena1`, (opcional) `setexit arena1`
6. `/sqrooms save arena1` — indica si falta algo. Jugadores: `/sqrooms join arena1` o `/sqrooms join 2v2`.

## 1vs1
Crea una room `1v1` (arena, spawns red/blue, centro) y los jugadores usan `/retar <jugador>`.

## Archivos
config, messages, rooms, arenas, cages, teams, effects, sounds, potions (.yml). Panel: `/sqrooms gui`.
Respaldo de bloques de jaula en `plugins/SquackSRooms/backup/` (se restaura solo tras un reinicio).

## Notas
- Los spawns rojo/azul deben estar DENTRO de su zona de equipo.
- La jaula debe estar dentro de la zona de combate.
- Evita contenedores (cofres, etc.) en el borde de la jaula: se omiten para no perder su contenido.
- Sonidos: usa claves como `entity.player.levelup`. Particulas: nombres del enum de Bukkit (FLAME, CLOUD, END_ROD...).
