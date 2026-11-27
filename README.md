# Hotel Price Comparator – Equipo 6

API RESTful para un comparador de precios de hoteles. Permite **consultar las tarifas más económicas** y **registrar tarifas de un hotel según la temporada**. Incluye versionamiento por header, HATEOAS, paginación, caché Redis, observabilidad con Prometheus y Grafana, un frontend en Vue y todo desplegado con Docker.

## Stack

| Capa | Tecnología |
|---|---|
| Backend | Java 21, Spring Boot (Web MVC, Data JPA, HATEOAS, Validation, Cache, Actuator) |
| Base de datos | PostgreSQL 16 (local en Docker u opcionalmente Supabase) |
| Caché | Redis 7.2 |
| Documentación API | springdoc-openapi (Swagger UI) |
| Observabilidad | Micrometer + Prometheus + Grafana |
| Frontend | Vue 3 servido con nginx |
| Contenedores | Docker + Docker Compose |
| Pruebas | JUnit 5, MockMvc, Testcontainers, Postman/Newman |

## Estructura del repositorio

```
.
├── demo/demo/              Backend Spring Boot
│   ├── src/                Código y pruebas Java
│   ├── Dockerfile          Imagen de la API (build multi-stage)
│   └── compose.yaml        Orquestación de todos los servicios
├── frontend/               Frontend Vue 3 + nginx (proxy hacia la API)
├── infrastructure/
│   ├── prometheus/         Configuración de scraping
│   └── grafana/            Datasource y dashboard provisionados
├── qa/                     Matriz de pruebas, colección Postman, script y resultados
└── .env.example            Variables de entorno de ejemplo
```

## Ejecución

### Requisitos previos

- Docker Desktop (o Docker Engine 24+) con Docker Compose v2.
- Puertos libres en el host: `8080` (API), `8088` (frontend), `9090` (Prometheus) y `3000` (Grafana).

### 1. Levantar todos los servicios

El `compose.yaml` está en `demo/demo/`, así que los comandos se ejecutan desde esa carpeta:

```bash
cd demo/demo
docker compose up -d --build
```

Sin `.env` se usan los valores por defecto: PostgreSQL local en Docker y la API en el puerto `8080`.

### 2. (Opcional) Variables de entorno

Para cambiar credenciales o puertos, o para usar una base de datos externa (Supabase), copie el ejemplo en la raíz del repositorio y edítelo:

```bash
cp .env.example .env            # desde la raíz del repositorio
cd demo/demo
docker compose --env-file ../../.env up -d --build
```

| Variable | Por defecto | Uso |
|---|---|---|
| `APP_PORT` | `8080` | Puerto del host para la API (cámbielo si `8080` está ocupado) |
| `FRONTEND_PORT` | `8088` | Puerto del host para el frontend |
| `POSTGRES_DB` / `POSTGRES_USER` / `POSTGRES_PASSWORD` | `hotels` / `hotel_user` / `hotel_pass` | Base de datos local |
| `SPRING_DATASOURCE_URL` / `_USERNAME` / `_PASSWORD` | (vacías) | Si se definen, la API usa esa base de datos (por ejemplo Supabase) en lugar de la local |
| `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD` | `admin` / `admin` | Credenciales de Grafana |

### 3. Verificar

```bash
docker compose ps
```

Los seis contenedores deben quedar en estado `Up`, y `hotel-app`, `hotel-db`, `hotel-redis`, `hotel-prometheus` y `hotel-grafana` en `(healthy)`. La API tarda unos 30 segundos en arrancar.

```bash
docker compose logs -f app      # logs de la API
```

### 4. Detener

```bash
docker compose down             # detiene los servicios
docker compose down -v          # además borra los volúmenes (datos de PostgreSQL, Prometheus y Grafana)
```

## Servicios y URLs

| Servicio | Contenedor | URL |
|---|---|---|
| Frontend | `hotel-frontend` | http://localhost:8088 |
| API REST | `hotel-app` | http://localhost:8080 |
| Swagger UI | `hotel-app` | http://localhost:8080/swagger-ui.html |
| OpenAPI (JSON) | `hotel-app` | http://localhost:8080/v3/api-docs |
| Health | `hotel-app` | http://localhost:8080/actuator/health |
| Métricas | `hotel-app` | http://localhost:8080/actuator/prometheus |
| Prometheus | `hotel-prometheus` | http://localhost:9090 |
| Grafana | `hotel-grafana` | http://localhost:3000 (usuario `admin`, contraseña `admin`) |
| PostgreSQL | `hotel-db` | solo red interna (`db:5432`) |
| Redis | `hotel-redis` | solo red interna (`redis:6379`) |

Si cambió `APP_PORT`, reemplace `8080` por ese puerto. El frontend reenvía `/api`, `/swagger-ui.html` y `/actuator` hacia la API, así que también funcionan en `http://localhost:8088`.

## API

Todas las rutas bajo `/api` exigen el header de versión **`X-API-Version: 1`**. Sin él, o con otra versión, la API responde `400 Bad Request`. Las rutas de Swagger y Actuator no lo requieren.

| Método | Ruta | Descripción | Respuestas |
|---|---|---|---|
| `GET` | `/api/hotels/cheapest` | Tarifas ordenadas de la más barata a la más cara, paginadas | 200, 400 |
| `POST` | `/api/rates` | Registra una tarifa por temporada (crea el hotel si no existe) | 201, 400, 404 |
| `GET` | `/api/rates/{id}` | Consulta una tarifa | 200, 400, 404 |

### GET `/api/hotels/cheapest`

| Parámetro | Obligatorio | Descripción |
|---|---|---|
| `currency` | No (por defecto `USD`) | Código ISO de 3 letras |
| `city` | No | Filtra por ciudad (sin distinguir mayúsculas) |
| `date` | No | `yyyy-MM-dd`; solo tarifas vigentes en esa fecha |
| `page` / `size` | No (`0` / `10`) | Paginación |
| `sort` | No | `pricePerNight`, `startDate`, `endDate`, `seasonName` o `id` (por defecto `pricePerNight,asc`) |

```bash
curl -H "X-API-Version: 1" \
  "http://localhost:8080/api/hotels/cheapest?city=Cartagena&date=2026-12-20&currency=USD&page=0&size=5"
```

La respuesta es `application/hal+json`, con las tarifas en `_embedded.hotelRateResponseList`, los metadatos en `page` y los enlaces de navegación `self`, `first`, `prev`, `next` y `last` en `_links`.

### POST `/api/rates`

```bash
curl -X POST "http://localhost:8080/api/rates" \
  -H "X-API-Version: 1" -H "Content-Type: application/json" \
  -d '{
        "hotelName": "Hotel Caribe",
        "city": "Cartagena",
        "address": "Cra 1 #2-3",
        "stars": 4,
        "seasonName": "Alta",
        "startDate": "2026-12-15",
        "endDate": "2027-01-15",
        "pricePerNight": 180.00,
        "currency": "USD"
      }'
```

| Campo | Regla |
|---|---|
| `hotelId` | Opcional; si se envía, la tarifa se asocia a ese hotel (404 si no existe) |
| `hotelName`, `city` | Obligatorios si no se envía `hotelId` (máx. 150 y 100 caracteres) |
| `address`, `stars` | Opcionales (`stars` entre 1 y 5) |
| `seasonName` | Obligatorio (por ejemplo Alta, Media, Baja) |
| `startDate`, `endDate` | Obligatorios; `endDate` no puede ser anterior a `startDate` |
| `pricePerNight` | Obligatorio, mayor que 0 |
| `currency` | Obligatorio, código ISO de 3 letras |

Responde `201 Created` con el header `Location` y la tarifa con sus enlaces HATEOAS `self` y `cheapest`. Los errores devuelven JSON con `status`, `error`, `message` y `path`.

### Caché

Las consultas a `/api/hotels/cheapest` se guardan en Redis (caché `cheapestHotels`, TTL de 60 s). Cada POST invalida la caché para que la siguiente consulta devuelva datos actualizados.

## Observabilidad

- Prometheus recolecta `/actuator/prometheus` cada 5 s (job `hotel-price-comparator`).
- En Grafana, el dashboard **Hotel Price Comparator - Observabilidad** (carpeta *Observability*) se provisiona automáticamente con paneles de solicitudes HTTP, tiempo de respuesta, memoria JVM y caché Redis (aciertos, fallos e invalidaciones).

## Pruebas

```bash
# Pruebas Java (unidad, web e integración con Testcontainers; requiere Docker)
cd demo/demo
./mvnw test
```

```powershell
# Suite completa de QA (Postman/Newman + evidencia de Redis + pruebas Java), desde la raíz y con los servicios levantados
powershell -ExecutionPolicy Bypass -File qa/run-qa.ps1 -ApiUrl http://localhost:8080
```

La colección [qa/postman/HotelRates.postman_collection.json](qa/postman/HotelRates.postman_collection.json) también se puede importar en Postman; ajuste la variable `baseUrl` al puerto de la API. La matriz de pruebas está en [qa/MATRIZ_DE_PRUEBAS.md](qa/MATRIZ_DE_PRUEBAS.md) y los resultados en [qa/RESULTADOS.md](qa/RESULTADOS.md).
