# BankX - transactions-service en Quarkus

Migracion del servicio de movimientos y riesgo desde Spring Boot. Utiliza Quarkus REST,
MongoDB reactivo, Hibernate ORM/H2 para las reglas legadas y MicroProfile Fault Tolerance.
Requiere Java 21 y Maven 3.9.

## Ejecucion

Inicie MongoDB y ejecute:

```powershell
.\mvnw.cmd quarkus:dev
```

El servicio escucha por defecto en el puerto `8084`. Para empaquetar y ejecutar:

```powershell
.\mvnw.cmd package
java -jar target\quarkus-app\quarkus-run.jar
```

| Variable | Predeterminado | Uso |
|---|---|---|
| `SERVER_PORT` | `8084` | Puerto HTTP |
| `MONGODB_URI` | `mongodb://localhost:27017/bankx` | Conexion MongoDB y base de datos |
| `RISK_BASE_URL` | `http://localhost:8084/mock/risk` | URL base del servicio de riesgo |

Si se cambia el puerto y se usa el simulador local, configure tambien `RISK_BASE_URL`
con ese puerto. Al arrancar se crean los indices de transacciones y, si no existen,
las cuentas `001-0001` (PEN 2000) y `001-0002` (PEN 800). No se eliminan ni
restablecen cuentas existentes. Las reglas H2 son temporales y se reinician en
cada arranque: PEN 1500 y USD 500 por debito.

El `Dockerfile` de la raiz construye la aplicacion y la ejecuta en el puerto
`8085`. Los manifiestos de `k8s` conservan ese puerto y esperan una imagen en
`IMAGE_PLACEHOLDER` y el secreto `cosmos-mongo-secret` con la clave `mongo-uri`.
Los Dockerfiles generados en `src\main\docker` usan el puerto predeterminado
`8084`; ajuste sus ejemplos de mapeo de puertos en consecuencia.

## API

| Metodo | Ruta | Funcion |
|---|---|---|
| POST | `/api/transactions` | Crear movimiento: `accountNumber`, `type` (`DEBIT` o `CREDIT`), `amount` |
| GET | `/api/transactions?accountNumber=001-0001` | Listar movimientos por fecha descendente |
| GET | `/api/stream/transactions` | SSE en vivo, eventos `transaction` |
| GET | `/mock/risk/allow` | Simulador del servicio remoto |
| GET | `/actuator/health`, `/actuator/health/readiness`, `/actuator/health/liveness` | Salud y probes; tambien disponibles bajo `/q/health` |

Los errores de negocio y validacion devuelven HTTP 400 con `error` igual a
`account_not_found`, `risk_rejected`, `insufficient_funds` o `validation_error`.
Los errores internos devuelven HTTP 500 con `internal_error`. `X-Correlation-Id`
se devuelve en la respuesta y se incluye en el MDC de los logs JSON; si falta se
genera uno. La respuesta de una transaccion incluye `riskSource`: `REMOTE` o
`LEGACY_FALLBACK`.

El cliente de riesgo aplica timeout de un segundo, hasta dos reintentos y un
circuit breaker; si el remoto falla utiliza las reglas H2. Para pruebas,
`X-Risk-Fail: true` fuerza un fallo y `X-Risk-DelayMs: 1500` provoca latencia
en el simulador.

La API de metricas de Spring Actuator (`/actuator/metrics`) no esta migrada.
La implementacion del circuit breaker es MicroProfile Fault Tolerance, por lo
que sus ventanas y transiciones no son identicas a las de Resilience4j.

```powershell
curl.exe -X POST http://localhost:8084/api/transactions -H "Content-Type: application/json" -H "X-Correlation-Id: ejemplo-123" -d '{\"accountNumber\":\"001-0001\",\"type\":\"DEBIT\",\"amount\":100}'
curl.exe http://localhost:8084/api/transactions?accountNumber=001-0001
curl.exe -N http://localhost:8084/api/stream/transactions
```

## Pruebas

```powershell
.\mvnw.cmd test
```

Las pruebas usan un servidor compatible con el protocolo MongoDB en memoria; no
requieren Docker. Para validar despliegue y compatibilidad con el servidor real,
ejecute tambien pruebas de integracion contra la version de MongoDB de destino.

La actualizacion del saldo y la insercion del movimiento son operaciones separadas,
como en el servicio original: no proporcionan atomicidad entre ambas ni proteccion
frente a actualizaciones concurrentes. Para uso financiero en produccion es
necesario abordar ambos aspectos con una estrategia transaccional apropiada.
