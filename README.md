# Hotel Price Comparator - Guía de Ejecución de Infraestructura

Este documento proporciona las instrucciones para levantar toda la infraestructura del proyecto mediante Docker Compose.

## Requisitos Previos

- Docker Engine (v24.0+ o Docker Desktop)
- Docker Compose v2+

## Servicios Incluidos

| Servicio | Contenedor | Puerto Interno | Puerto Host | Descripción |
|---|---|---|---|---|
| **app** | `hotel-app` | 8080 | 8080 | Backend Spring Boot (API REST) |
| **db** | `hotel-db` | 5432 | - (interno) | Base de datos PostgreSQL (`hotels`) |
| **redis** | `hotel-redis` | 6379 | - (interno) | Caché en memoria |
| **prometheus** | `hotel-prometheus` | 9090 | 9090 | Recolección de métricas de Spring Actuator |
| **grafana** | `hotel-grafana` | 3000 | 3000 | Dashboards de observabilidad provisionados |

---

## Instrucciones de Ejecución

### 1. Variables de entorno

Copie el archivo `.env.example` a `.env` (si no existe):

```bash
cp .env.example .env
```

### 2. Iniciar todos los servicios

Ejecute en la raíz del repositorio:

```bash
docker compose up --build -d
```

### 3. Verificar el estado de los contenedores

```bash
docker compose ps
```

Todos los servicios deben mostrar el estado `Up (healthy)`.

### 4. Consultar logs de la aplicación

```bash
docker compose logs -f app
```

### 5. URLs de Acceso

- **API REST (Spring Boot):** [http://localhost:8080](http://localhost:8080)
- **Documentación Swagger / OpenAPI:** [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)
- **Actuator Health:** [http://localhost:8080/actuator/health](http://localhost:8080/actuator/health)
- **Métricas Prometheus:** [http://localhost:8080/actuator/prometheus](http://localhost:8080/actuator/prometheus)
- **Consola Prometheus:** [http://localhost:9090](http://localhost:9090)
- **Grafana:** [http://localhost:3000](http://localhost:3000)
  - Usuario: `admin`
  - Contraseña: `admin` (o la configurada en `.env`)
  - Dashboard: *Hotel Price Comparator - Observabilidad* (en la carpeta `Observability`)

### 6. Detener los servicios

```bash
docker compose down
```

Para detener eliminando volúmenes persistentes:

```bash
docker compose down -v
```
