# Matriz de pruebas – Hotel Price Comparator

**Alcance:** API REST `/api` (v1), caché Redis, observabilidad y frontend.
**Herramientas:** Postman/Newman (pruebas funcionales de caja negra contra el stack en Docker) y JUnit 5 + MockMvc + Testcontainers (pruebas de unidad e integración).
**Datos:** cada ejecución de la colección crea una ciudad única (`QA-City-<timestamp>`) con 3 tarifas USD, así que no depende de datos previos ni los altera:

| Temporada | Vigencia | Precio/noche |
|---|---|---|
| Alta | 2026-12-01 → 2027-01-15 | 250 |
| Media | 2027-03-01 → 2027-05-31 | 180 |
| Baja | 2027-06-01 → 2027-08-31 | 120 |
| Promoción (TC-R03) | 2027-02-01 → 2027-02-28 | 99 |

## Requisitos del enunciado → casos

| Req. | Requisito | Casos |
|---|---|---|
| R1 | GET tarifas más económicas | TC-C01…C07, TC-PG01…PG06 |
| R2 | POST tarifas por temporada | TC-P01…P12 |
| R3 | Base de datos relacional (Hotel / Tarifa) | TC-P01…P03, TC-G01 |
| R4 | Documentación OpenAPI / Swagger | TC-O03 |
| R5 | Respuestas JSON | Todos (Content-Type `application/hal+json` / `application/json`) |
| R6 | Versionamiento por Custom Request Header | TC-V01…V04 |
| R7 | HATEOAS | TC-P01, TC-G01, TC-PG01…PG03, TC-H01, TC-H02 |
| R8 | Códigos de estado HTTP | 200, 201, 400, 404 en todas las carpetas |
| R13 | Observabilidad (Prometheus / Grafana) | TC-O01, TC-O02 |
| R14 | Caché Redis + paginación | TC-R01…R04, TC-PG01…PG06 |

## Casos de prueba – Postman / Newman

Colección: [`postman/HotelRates.postman_collection.json`](postman/HotelRates.postman_collection.json). Todas las peticiones de `/api` envían `X-API-Version: 1`, salvo las de la carpeta 01, que prueban justamente lo contrario.

### 01 – Versionamiento (X-API-Version)
| ID | Caso | Entrada | Esperado |
|---|---|---|---|
| TC-V01 | GET sin header | `GET /api/hotels/cheapest` sin `X-API-Version` | 400, mensaje menciona `X-API-Version` |
| TC-V02 | Versión no soportada | `X-API-Version: 2` | 400 |
| TC-V03 | POST sin header | `POST /api/rates` sin header | 400, no crea registro |
| TC-V04 | Versión correcta | `X-API-Version: 1` | 200 |

### 02 – POST registrar tarifas
| ID | Caso | Entrada | Esperado |
|---|---|---|---|
| TC-P01 | Crear tarifa + hotel nuevo | hotelName, city, address, stars, temporada Alta | 201, header `Location`, campos persistidos, `_links.self` y `_links.cheapest` |
| TC-P02 | Crear con `hotelId` existente | `hotelId`, temporada Media, `currency: "usd"` | 201, mismo hotelId, moneda normalizada a `USD` |
| TC-P03 | No duplica hotel | mismo nombre + ciudad, temporada Baja | 201, mismo hotelId |
| TC-P04 | Obligatorios ausentes | sin seasonName/fechas/precio/moneda | 400, mensaje por campo |
| TC-P05 | Fechas invertidas | endDate < startDate | 400 |
| TC-P06 | Precio inválido | pricePerNight = 0 | 400 |
| TC-P07 | Moneda inválida | currency = `US` | 400 |
| TC-P08 | Estrellas fuera de rango | stars = 6 | 400 |
| TC-P09 | Hotel sin identificar | sin hotelId ni hotelName/city | 400 |
| TC-P10 | Hotel inexistente | hotelId = 999999999 | 404 |
| TC-P11 | JSON mal formado | cuerpo truncado | 400 |
| TC-P12 | Fecha mal formada | startDate = `01/12/2026` | 400 |

### 03 – GET tarifa por id
| ID | Caso | Entrada | Esperado |
|---|---|---|---|
| TC-G01 | Tarifa existente | `GET /api/rates/{id}` | 200, misma tarifa, `_links.self` |
| TC-G02 | Tarifa inexistente | `GET /api/rates/999999999` | 404 |
| TC-G03 | Id no numérico | `GET /api/rates/abc` | 400 |

### 04 – GET tarifas más económicas
| ID | Caso | Entrada | Esperado |
|---|---|---|---|
| TC-C01 | Orden por precio | `city=QA-City-…&currency=USD` | 200, `hal+json`, 3 tarifas en orden 120 → 180 → 250, todas de la ciudad y moneda |
| TC-C02 | Ciudad sin distinguir mayúsculas | ciudad en minúsculas | 200, 3 tarifas |
| TC-C03 | Filtro por fecha | `date=2027-04-10` | 200, solo la temporada Media |
| TC-C04 | Moneda sin datos | `currency=EUR` | 200, totalElements = 0 |
| TC-C05 | Moneda inválida | `currency=XX1` | 400 |
| TC-C06 | Ordenamiento no permitido | `sort=hotel.name` | 400, lista de propiedades permitidas |
| TC-C07 | Fecha mal formada | `date=10-04-2027` | 400 |

### 05 – Paginación
| ID | Caso | Entrada | Esperado |
|---|---|---|---|
| TC-PG01 | Primera página | `page=0&size=1` | `page {0,1,3,3}`, precio 120, links `self/first/next/last`, sin `prev` |
| TC-PG02 | Seguir `next` | href de `_links.next` | page 1, precio 180, con `prev` y `next` |
| TC-PG03 | Última página | `page=2&size=1` | precio 250, sin `next`, con `prev` |
| TC-PG04 | Fuera de rango | `page=50` | 200, sin elementos |
| TC-PG05 | Tamaño por defecto | sin `size` | `page.size = 10` |
| TC-PG06 | Orden descendente permitido | `sort=pricePerNight,desc` | 200, el primero es 250 |

### 06 – HATEOAS
| ID | Caso | Entrada | Esperado |
|---|---|---|---|
| TC-H01 | Navegar `self` | href de `_links.self` (TC-P01) | 200, misma tarifa |
| TC-H02 | Navegar `cheapest` | href de `_links.cheapest` (TC-P01) | 200, incluye la tarifa |

### 07 – Caché Redis
| ID | Caso | Entrada | Esperado |
|---|---|---|---|
| TC-R01 | Cache miss | consulta con clave nueva (`size=7`) | 200, consulta a PostgreSQL |
| TC-R02 | Cache hit | misma consulta | 200, cuerpo idéntico (el tiempo de respuesta se registra en consola) |
| TC-R03 | Invalidación | POST tarifa de 99 | 201 (`@CacheEvict` limpia `cheapestHotels`) |
| TC-R04 | Datos frescos | misma consulta | totalElements 3 → 4, la tarifa de 99 aparece primera |

Evidencia complementaria fuera de Postman: `redis-cli --scan --pattern "cheapestHotels*"` y `TTL` (60 s), en `resultados/redis-evidencia.txt`.

### 08 – Observabilidad y documentación
| ID | Caso | Entrada | Esperado |
|---|---|---|---|
| TC-O01 | Health | `GET /actuator/health` (sin header de versión) | 200, `UP` |
| TC-O02 | Métricas | `GET /actuator/prometheus` | 200, `http_server_requests_seconds` y `cache_gets_total` |
| TC-O03 | OpenAPI | `GET /v3/api-docs` | 200, documenta `/api/rates` y `/api/hotels/cheapest` |
| TC-O04 | Ruta inexistente | `GET /api/no-existe` | 404 |

## Pruebas Java (JUnit 5)

| Clase | Tipo | Qué cubre |
|---|---|---|
| `HotelRateServiceTest` (5) | Unidad (Mockito) | Fechas invertidas, creación de hotel, 404 por id, normalización de filtros, ordenamiento no permitido |
| `HotelRateControllerTest` (6) | Slice web (MockMvc) | Header de versión ausente o incorrecto → 400, POST 201 + `Location` + HATEOAS, 404, página HATEOAS, validación de longitud |
| `HotelRateIntegrationTest` (2) | Integración (Testcontainers PostgreSQL + Redis) | Flujo completo de persistencia, paginación, caché e invalidación; Actuator y OpenAPI sin header |
| `DemoApplicationTests` (1) | Humo | Carga del contexto |

## Pruebas manuales – Frontend (http://localhost:8088)

| ID | Caso | Esperado |
|---|---|---|
| TC-F01 | Cargar la página | Indicador "API UP"; lista inicial de tarifas USD |
| TC-F02 | Buscar por ciudad / fecha / moneda | Tabla ordenada por precio y la más barata resaltada |
| TC-F03 | Paginación | Los botones Primera/Anterior/Siguiente/Última se activan según los `_links` |
| TC-F04 | Registrar tarifa válida | Mensaje "201 Created" con enlaces a detalle y a tarifas de la ciudad |
| TC-F05 | Registrar tarifa inválida (fechas invertidas) | Mensaje de error 400 de la API |
| TC-F06 | Ver detalle | Modal con los datos y los `_links` del recurso |
