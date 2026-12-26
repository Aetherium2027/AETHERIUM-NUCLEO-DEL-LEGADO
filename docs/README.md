# AETHERIUM — Núcleo del Legado 1.1.2

Plugin independiente para Paper 1.21.4 y Java 21.

## Alcance inicial

- Monolitos oficiales colocados físicamente por administración.
- Destinos locales del mismo mundo del monolito; no sustituye AETHERIUM-WORLDS ni permite viajes entre mundos.
- Menú inicial con «Monolito / Núcleo del Legado» y «Legado del Jugador — Próximamente».
- Afinidades: celestial, dracónica, abismal, natural y ancestral.
- Aviso de proximidad, elevación configurable, categorías, favoritos, historial, confirmación, cooldown y protección contra viajes durante combate.
- Mantenimiento independiente por destino: puedes marcar varios destinos y solo esos quedan bloqueados; los demás permanecen disponibles. `off` quita el mantenimiento de todos los destinos del monolito.
- Protección del bloque central registrado frente a rotura no autorizada, fuego, explosiones y movimiento por pistones.\n- Bloqueo de viajes simultáneos por jugador, con cancelación segura si el jugador se desconecta o cambia su estado.\n- Elevación vertical alineada con la posición del jugador: valida la columna completa y la plataforma superior, cancela ante movimiento externo, vuelo, montura u obstáculos, y evita tareas duplicadas.
- Los aterrizajes rechazan superficies peligrosas como cactus, magma, fuego, hogueras, bayas dulces, rosas del wither, nieve en polvo y estalactitas.\n- Limpieza del estado temporal al apagar el plugin.
- La estructura física nunca se construye, elimina ni modifica por el plugin.

## Comandos

Todos los comandos de administración requieren `aetherium.legado.admin`. El comando `/legado monolito ayuda` muestra la guía en el juego. El autocompletado con TAB sugiere subcomandos, afinidades, categorías, monolitos y destinos registrados.

- `/legado monolito crear <id> <afinidad> <nombre...>` — registra el bloque que estás mirando; no construye ni modifica estructuras.
- `/legado monolito borrar <id>` o `eliminar <id>` — elimina únicamente el registro del monolito.
- `/legado monolito lista` — muestra los IDs registrados.
- `/legado monolito info <id>` — muestra afinidad, estado, ubicación, destinos, viajes y configuración básica.
- `/legado monolito destinos <id>` — lista destinos, categoría y estado.
- `/legado monolito estado <id> activar|desactivar` — habilita o suspende el monolito sin borrar sus datos.
- `/legado monolito reubicar <id>` — cambia el bloque central al bloque que estás mirando.
- `/legado monolito nombre <id> <nombre...>` — cambia el nombre visible.
- `/legado monolito destino <id> agregar <destino> <categoria> <nombre...>`
- `/legado monolito destino <id> activar|desactivar|borrar|eliminar <destino>`
- `/legado monolito coords <id> <destino>`
- `/legado monolito afinidad <id> <tipo>`
- `/legado monolito mensaje <id> <texto...>`
- `/legado monolito radio <id> <bloques>`
- `/legado monolito elevacion <id> <si/no> [altura]`
- `/legado monolito cooldown <id> <segundos>`
- `/legado monolito combate <id> <segundos>`
- `/legado monolito descripcion <id> <destino> <texto...>`
- `/legado monolito icono <id> <destino> <MATERIAL>`
- `/legado monolito requisito <id> <destino> <permiso|ninguno>`
- `/legado monolito peligro <id> <destino> <si/no>`
- `/legado monolito mantenimiento <id> <destino|off>`
- `/legado monolito verificar <id>` — revisa mundo, coordenadas, mismo mundo y aterrizaje seguro de cada destino.
- `/legado monolito stats <id>`
- `/legado monolito borrar <id>`

Categorías: Lobby, Mundos, Mazmorras, Eventos, Zonas_especiales.

## Compilación

Java 21, Gradle 8.10.2 y Paper API 1.21.4. La compilación CI no sustituye las pruebas reales en un servidor de prueba.

## Validación pendiente

Auditar comportamiento de elevación y colisiones, cancelación del viaje, destinos peligrosos, inventarios, permisos, zonas protegidas y compatibilidad con plugins externos de combate antes de instalar en producción.
