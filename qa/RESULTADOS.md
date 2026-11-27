# Resultados de pruebas – Hotel Price Comparator

**Fecha de ejecución:** 2026-11-27
**Entorno:** stack completo en Docker Compose (`demo/demo/compose.yaml`): app Spring Boot, PostgreSQL (Supabase), Redis 7.2, Prometheus, Grafana y frontend nginx.
**Cómo reproducir:** desde la raíz del repo, con el stack levantado:

```powershell
powershell -ExecutionPolicy Bypass -File qa/run-qa.ps1
```

## Resumen

| Suite | Casos | Aserciones | Fallidas | Resultado |
|---|---|---|---|---|
| Newman contra la API (`:8081`) | 42 | 96 | 0 | ✅ OK |
| Newman a través del frontend/nginx (`:8088`) | 42 | 96 | 0 | ✅ OK |
| Newman sobre un clon limpio del repo, sin `.env` (PostgreSQL local en Docker) | 42 | 96 | 0 | ✅ OK |
| JUnit (`mvn test`) | 14 | – | 0 | ✅ OK |

Tiempo medio de respuesta de la API: **~93 ms**, incluida la latencia hasta PostgreSQL en Supabase.

## Resultado por requisito

| Req. | Requisito | Evidencia | Estado |
|---|---|---|---|
| R1 | GET tarifas más económicas | TC-C01: orden 120 → 180 → 250; filtros por ciudad, fecha y moneda (TC-C02…C04) | ✅ |
| R2 | POST tarifas por temporada | TC-P01…P03: 201 + `Location`; 9 validaciones con 400/404 (TC-P04…P12) | ✅ |
| R3 | BD relacional, entidades Hotel y Tarifa | TC-P02/P03 reutilizan el hotel (relación 1:N) | ✅ |
| R4 | OpenAPI / Swagger | TC-O03; Swagger UI en `/swagger-ui.html` | ✅ |
| R5 | JSON | Respuestas `application/hal+json` y errores `application/json` | ✅ |
| R6 | Versionamiento por header | TC-V01…V03 → 400 sin header o con versión 2; TC-V04 → 200 | ✅ |
| R7 | HATEOAS | `_links.self`, `_links.cheapest`, `first/prev/next/last`; navegación siguiendo links (TC-PG02, TC-H01, TC-H02) | ✅ |
| R8 | Códigos HTTP | 200, 201, 400 y 404 verificados | ✅ |
| R13 | Observabilidad | `/actuator/health` UP; `/actuator/prometheus` con métricas HTTP, JVM y de caché (`cache_gets_total{result=hit/miss}`, `cache_puts_total`, `cache_removals_total`); target de Prometheus `app:8080` en estado `up`; dashboard de Grafana con paneles de HTTP, tiempo de respuesta, JVM y caché Redis | ✅ |
| R14 | Redis + paginación | Ver la sección siguiente; paginación en TC-PG01…PG06 | ✅ |

## Evidencia de caché Redis

| Paso | Caso | HTTP | Tiempo (API directa) | Tiempo (vía frontend) |
|---|---|---|---|---|
| 1ª consulta (miss, va a PostgreSQL) | TC-R01 | 200 | 151 ms | 151 ms |
| 2ª consulta idéntica (hit en Redis) | TC-R02 | 200 | **5 ms** | **5 ms** |
| POST tarifa más barata (invalida la caché) | TC-R03 | 201 | ~210 ms | ~210 ms |
| Consulta tras el POST (miss, datos frescos) | TC-R04 | 200 | ~145 ms | ~145 ms |

La respuesta servida desde caché es unas **30 veces más rápida** y con cuerpo idéntico. Los tiempos se registran en la consola de Newman y no se usan como aserción, para que la prueba no dependa de la latencia de la base de datos. Tras el POST, la consulta devuelve 4 tarifas en vez de 3 y la nueva (99 USD) queda primera, lo que prueba que `@CacheEvict` invalidó la caché.

Clave observada en Redis (`resultados/redis-evidencia.txt`):

```
cheapestHotels::QA-CITY-1795800881684:ALL:USD:0:7:UNSORTED  -> TTL 60 s
```

Formato de la clave: `ciudad:fecha:moneda:página:tamaño:orden`.

## Pruebas Java

| Clase | Tests | Resultado |
|---|---|---|
| `HotelRateServiceTest` | 5 | ✅ |
| `HotelRateControllerTest` | 6 | ✅ |
| `DemoApplicationTests` | 1 | ✅ |
| `HotelRateIntegrationTest` | 2 | ✅ (5/5 ejecuciones seguidas tras corregir DEF-01) |

## Defectos y observaciones

| ID | Severidad | Descripción | Estado |
|---|---|---|---|
| DEF-01 | Media | `HotelRateIntegrationTest.fullFlow…` fallaba de forma intermitente (4 de 5 ejecuciones): justo después del POST, el GET devolvía la tarifa anterior. **Causa:** en Spring Data Redis 4.2 el `clear()` de `@CacheEvict(allEntries = true)` es asíncrono, así que el POST respondía antes de que Redis borrara la caché (verificado: la clave seguía en Redis después de recibir el 201). Afectaba también a la app real ante un GET inmediato. **Corrección:** `RedisCacheWriter.create(..., immediateWrites())` en `CacheConfig`. | Corregido |
| DEF-02 | Media | Los paneles de Grafana usaban `uid: Prometheus`, pero el datasource provisionado no tenía `uid` fijo (Grafana generaba uno aleatorio) y la API de Grafana respondía "Data source not found". **Corrección:** `uid: Prometheus` en `datasource.yml`. | Corregido |
| OBS-03 | Baja | La caché no publicaba métricas en Prometheus. Se activaron las estadísticas del `RedisCacheManager` y se agregó la sección "Caché Redis" al dashboard de Grafana. | Corregido |
| OBS-01 | Baja | Al mover el `Dockerfile` a `demo/demo/` quedaron rutas rotas: `COPY demo/demo/...` en el Dockerfile (corregido en `8ddc151`) y `./infrastructure/...` en el compose (corregido junto con estas pruebas). | Corregido |
| OBS-02 | Info | El compose lee el `.env` de la raíz con `--env-file ../../.env`. | – |

## Archivos de evidencia (`qa/resultados/`)

| Archivo | Contenido |
|---|---|
| `newman-api.txt` / `newman-frontend-proxy.txt` | Salida completa de Newman (tabla de aserciones) |
| `newman-*.json` | Reporte detallado con peticiones y respuestas |
| `newman-*-junit.xml` | Reporte JUnit importable en CI |
| `redis-evidencia.txt` | Claves, TTL y estadísticas hits/misses de Redis |
| `maven-tests.txt` | Resumen de `mvn test` |

**Pendiente para el informe (Documentación):** capturas de pantalla del frontend (TC-F01…F06), Swagger UI, el target de Prometheus y el dashboard de Grafana.
