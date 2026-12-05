# MineStar SkyPvP Suite v2 — autor: n_2_

Paper 1.21.4, Java 21. Cztery wlasne pluginy (zero zewnetrznych):

| Plugin | Co robi |
|---|---|
| **MineStarCore** | statystyki, monety (ekonomia), wiadomosci, punkty swiata (wymagany przez reszte) |
| **MineStarEssentials** | gm, fly, heal, feed, god, vanish, speed, clear, repair, hat, invsee, ec, day/night, ping, homes (limity z permisji), warpy, tpa/tpahere/tpaccept/tpdeny, back, tp, msg/r, ignore, bc, kick/ban/mute (z czasem), unban/unmute, check, format czatu z rangami |
| **MineStarSkyPvP** | combat tag, killstreak, asysty, anty-farma, bounty, kity (PPM = podglad), sklep, /daily, /pay, /top, scoreboard + tab, ochrona spawnu, znikajace bloki na arenie, odnawiane skrzynki, pad wejscia na arene, jump pady |
| **MineStarMap** | generuje swiaty `minestar_spawn` (spawn) i `minestar_arena` (centralna wyspa + 8 wysp i mosty) |

## Budowanie
    mvn clean package
Jary: `core/target/MineStarCore.jar`, `essentials/target/MineStarEssentials.jar`,
`skypvp/target/MineStarSkyPvP.jar`, `map/target/MineStarMap.jar` -> wszystkie do `plugins/`.

## Start
1. Wrzuc 4 jary, uruchom serwer. MineStarMap sam zbuduje mape przy pierwszym starcie (kilkanascie sekund).
2. Wejdz na spawn: stan na zielonym bloku (EMERALD_BLOCK) -> teleport na arene. Slime = jump pad.
3. `/mapbuild all|spawn|arena` przebudowuje mape, `/mapgo spawn|arena` teleportuje (admin).
4. Rangi: `minestar.rank.owner|admin|mod|vip` (prefiksy w czacie), kity: `minestar.kit.wojownik|vip`.
5. Admin SkyPvP: `/ms reload|refill|givecoins|setcoins`, `/ms about`.

Uwaga: kod przeszedl przeglad reczny (srodowisko bez dostepu do Maven/Paper API, wiec bez kompilacji).
Jesli `mvn clean package` zglosi blad, wklej log.

## v2.1 - nowe pluginy
| Plugin | Co robi |
|---|---|
| **MineStarAC** | wlasny anticheat: speed, fly (hover), reach, killaura (kat + multi), autoclicker (CPS); VL z wygaszaniem, alerty `minestar.ac.alerts`, setback, kara z configu; `/ac alerts|vl|reset` |
| **MineStarGuard** | anty-lag (czyszczenie przedmiotow z ostrzezeniem, limit mobow na chunk, `/lag`, `/clearlag`), czat (anty-spam, anty-reklama, anty-caps), anty-bot (limit logowan) |

Budowanie: `./build.sh` (Linux/Mac) lub `build.bat` (Windows) -> jary w folderze `jars/`.
Bez Mavena: wrzuc folder na GitHub - akcja `build` zbuduje jary (zakladka Actions -> Artifacts).
| **MineStarClans** | klany: `/clan create|invite|join|leave|kick|disband|info|top|chat`, brak friendly-fire, ranking po zabojstwach |
| **MineStarCrates** | skrzynki z kluczami (klucze w statystykach), nagrody wazone (monety/przedmioty/komendy), `/crate keys|give|set|remove` |
| **MineStarCoinflip** | `/cf` - GUI z grami, `/cf stworz <kwota>`, `/cf anuluj`, podatek, animacja, zwrot przy wyjsciu/wylaczeniu |
| **MineStarUpgrades** | `/ulepszenia` - poziomy za monety; po kupnie poziomu automatycznie tworzy sie set MineStar (miecz+zbroja+jedzenie), ktory mozna odbierac w menu (cooldown w configu) |
