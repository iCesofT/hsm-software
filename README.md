# iCesofT Software HSM

Módulo de seguridad software (HSM) de iCesofT para criptografía de pagos y criptografía postcuántica.

> **Aviso:** es un HSM **software**. No tiene certificación FIPS 140-3 ni PCI PTS HSM, y no ofrece la protección física de un HSM hardware. Revisa las [limitaciones conocidas](#limitaciones-conocidas-y-siguientes-pasos) y la [política de seguridad](SECURITY.md) antes de usarlo con claves reales.

| | |
|---|---|
| Lenguaje | Java 25 |
| Framework | Spring Boot 4.2.0 |
| Arquitectura | DDD + hexagonal (puertos y adaptadores) |
| Persistencia | JPA + Liquibase (esquema portable), PostgreSQL 18 como implementación |
| Frontal | Angular 22 + Angular Material, servido por nginx |
| Despliegue | Docker Compose (un nodo) o Helm en Kubernetes (plano de control + plano de datos escalable) |
| Paquete base | `io.github.icesoft.hsm` |
| Licencia | [AGPL-3.0-or-later](LICENSE) |

## Índice

1. [Arranque rápido](#arranque-rápido)
2. [Primera puesta en marcha](#primera-puesta-en-marcha-ceremonia-de-la-clave-maestra)
3. [Arquitectura](#arquitectura)
4. [Modelo de dominio](#modelo-de-dominio)
5. [Modelo de seguridad](#modelo-de-seguridad)
6. [Capacidades criptográficas](#capacidades-criptográficas)
7. [Referencia del API REST](#referencia-del-api-rest)
8. [Consola web](#consola-web)
9. [Configuración](#configuración)
10. [Base de datos](#base-de-datos)
11. [Desarrollo y tests](#desarrollo-y-tests)
12. [Uso como librería](#uso-como-librería)
13. [Limitaciones conocidas y siguientes pasos](#limitaciones-conocidas-y-siguientes-pasos)
14. [Contribuir y seguridad](#contribuir-y-seguridad)
15. [Licencia](#licencia)

## Arranque rápido

Requisitos: Docker con Compose v2. Para compilar fuera de Docker también hacen falta JDK 25, Maven 3.9+ y Node 22.

```bash
cp .env.example .env        # cambia todas las contraseñas y el secreto JWT
docker compose up -d --build
```

| URL | Qué es |
|---|---|
| http://localhost:4200 | Consola web de iCesofT HSM |
| http://localhost:8080/swagger-ui.html | API REST (OpenAPI) |
| http://localhost:8080/actuator/health | Salud del servicio (liveness y readiness) |
| http://localhost:8080/actuator/health/operational | `UP` solo si el HSM está `OPERATIONAL`; `503` si está sellado o sin inicializar |

El usuario inicial es `HSM_ADMIN_USERNAME` / `HSM_ADMIN_PASSWORD`, tomados del `.env`. Solo se crea si la base de datos no tiene usuarios.

Servicios de Compose:

| Servicio | Imagen | Puerto | Función |
|---|---|---|---|
| `postgres` | `postgres:18-alpine` | interno | Persistencia (volumen `postgres-data`) |
| `hsm-service` | `icesoft/hsm-service` | 8080 | API REST del HSM |
| `hsm-web` | `icesoft/hsm-web` | 4200 | Consola Angular; reenvía `/api` al servicio |

## Primera puesta en marcha (ceremonia de la clave maestra)

```mermaid
stateDiagram-v2
    [*] --> UNINITIALIZED
    UNINITIALIZED --> UNINITIALIZED: el administrador inicia la ceremonia (N componentes)
    UNINITIALIZED --> OPERATIONAL: el último custodio aporta su componente
    OPERATIONAL --> SEALED: sellado manual o reinicio del servicio
    SEALED --> OPERATIONAL: N custodios aportan componentes con el KCV correcto
```

1. Entra como administrador y crea al menos un segundo usuario con el rol `KEY_CUSTODIAN`.
2. En «Módulo de seguridad», inicia la ceremonia indicando cuántos componentes hacen falta (entre 2 y 9).
3. Cada custodio, con **su propia sesión**, aporta un componente de 32 bytes (64 caracteres hex). Puede generarlo el propio HSM con «Generar aleatorio». **El custodio debe anotar el componente y su KCV**, porque no se vuelven a mostrar.
4. Con el último componente, la LMK queda establecida y el HSM pasa a `OPERATIONAL`. Solo se persiste el KCV.

Cada vez que el servicio se reinicia arranca `SEALED`: las operaciones devuelven `503` hasta que los custodios vuelvan a aportar sus componentes. Si los componentes combinados no producen el KCV registrado, se rechazan y la ceremonia vuelve a empezar.

> **Importante:** si se pierden los componentes, las claves almacenadas son irrecuperables por diseño.

Para desarrollo, `HSM_AUTO_UNSEAL_COMPONENTS` acepta los componentes separados por comas y desella el HSM al arrancar. **No lo uses en producción.**

## Arquitectura

```mermaid
flowchart LR
    subgraph Adaptadores de entrada
        WEB[Consola Angular] --> NGINX[nginx]
        NGINX --> REST[REST controllers]
        CLI[Clientes del API] --> REST
    end
    subgraph Núcleo
        REST --> APP[Casos de uso<br/>hsm-application]
        APP --> DOM[Dominio<br/>hsm-domain]
    end
    subgraph Adaptadores de salida
        APP -->|KeyCryptography<br/>CryptoOperations<br/>KeyMaterialProtection| JCA[hsm-crypto-jca]
        APP -->|Repositorios<br/>UnitOfWork| JPA[JPA + Liquibase]
        APP -->|AccessTokenIssuer<br/>PasswordHasher| SEC[JWT + BCrypt]
        JPA --> PG[(PostgreSQL)]
    end
```

| Módulo | Depende de | Contenido |
|---|---|---|
| `hsm-domain` | nada | Agregados, value objects, reglas de negocio e interfaces de repositorio |
| `hsm-application` | dominio | Casos de uso y puertos de salida (criptografía, transacciones, tokens) |
| `hsm-crypto-jca` | aplicación | Motor criptográfico sobre JCA, sin Spring |
| `hsm-infrastructure` | aplicación | Adaptadores JPA, REST, seguridad y configuración |
| `hsm-bootstrap` | todos | Raíz de composición Spring Boot, `application.yaml`, test de integración |
| `hsm-web` | API REST | Consola Angular |

Maven impone la dirección de las dependencias: si el dominio intentara usar Spring o JPA, no compilaría.

Las decisiones de arquitectura están en [`docs/adr`](docs/adr). La [ADR 0001](docs/adr/0001-lmk-unica-y-plano-de-datos-escalable.md) describe cómo mantener una única LMK con muchos nodos y qué fases quedan pendientes.

### Varios nodos

Varias instancias pueden compartir la misma base de datos:

- **Caché de claves:** cada nodo guarda en memoria las claves que usa, con el material aún cifrado bajo la LMK. Las operaciones criptográficas no abren transacción ni consultan la base de datos una vez la caché está caliente, y leen la LMK sin bloqueo.
- **Propagación de cambios:** la tabla `cluster_epoch` tiene dos contadores. Suspender, reactivar o destruir una clave incrementa `keys_epoch`; sellar incrementa `seal_epoch`. Cada nodo los consulta cada `HSM_CLUSTER_SYNC_INTERVAL`: vacía su caché si cambió `keys_epoch` y se sella si hubo un sellado posterior a su desellado.
- **Ventana de propagación:** el nodo que hace el cambio lo aplica de inmediato; los demás, en el siguiente ciclo (1 s por defecto).
- **Replicación de la LMK:** con `HSM_REPLICATION_ENABLED=true`, un nodo sellado pide la LMK a los demás nodos operativos. La recibe cifrada con ML-KEM-1024 tras demostrar su identidad con un token de ServiceAccount de Kubernetes (`TokenReview`). Los custodios solo desellan el primer nodo; el resto lo sigue. Detalles y riesgos en la ADR 0001.

### Perfiles de nodo

La misma imagen funciona en tres modos, según `SPRING_PROFILES_ACTIVE`:

| Perfil | Papel | Expone |
|---|---|---|
| (ninguno) | Todo en uno, como en Docker Compose | Todo el API |
| `control` | Plano de control: una sola réplica | Ceremonia, sellado, claves, usuarios, auditoría, login y estado |
| `crypto` | Plano de datos: tantas réplicas como haga falta | `/crypto/**`, login, estado y entrega de componentes para desellar |

En un nodo, los endpoints que no le corresponden devuelven `404`. La consola web envía `/api/v1/crypto/` a `HSM_CRYPTO_UPSTREAM` y el resto del API a `HSM_API_UPSTREAM`; en Compose las dos apuntan a `hsm-service:8080`.

### Despliegue en Kubernetes

```bash
kubectl create namespace payments
kubectl -n payments create secret generic hsm-secrets \
  --from-literal=jwt-secret="$(openssl rand -hex 32)" \
  --from-literal=database-password='…' \
  --from-literal=admin-password='…'
helm install hsm deploy/helm/icesoft-hsm -n payments \
  --set existingSecret=hsm-secrets \
  --set database.url=jdbc:postgresql://hsm-db-rw:5432/hsm
```

1. El nodo de control arranca `UNINITIALIZED`. Haz la ceremonia desde la consola (`hsm-icesoft-hsm-web`).
2. Los nodos `crypto` piden la LMK automáticamente y pasan a *ready* al recibirla.
3. Tras un sellado o un arranque en frío del clúster, los custodios desellan el nodo de control y el resto lo sigue.

Requisitos: Kubernetes 1.29 o superior y PostgreSQL externo (por ejemplo, CloudNativePG). En producción, el tráfico entre nodos debe ir cifrado con WireGuard en la CNI (Cilium o Calico; en k3s, `--flannel-backend=wireguard-native`). El nodo que entrega la LMK compara la IP de origen con la del pod del token, así que no debe haber un proxy entre los pods del HSM. Los clientes criptográficos necesitan la etiqueta `icesoft-hsm/client: "true"` o la regla que definas en `networkPolicy.cryptoClients`. Todos los valores del chart están en `deploy/helm/icesoft-hsm/values.yaml`.

Paquetes principales:

```
io.github.icesoft.hsm
├── domain          shared · key · securitymodule · payment · audit · identity
├── application     port · securitymodule · key · crypto · audit · identity · shared
├── crypto          motor JCA (AES-CMAC, MAC retail, PIN blocks, ML-KEM, ML-DSA)
├── infrastructure  persistence · rest · security · config
└── bootstrap       ApplicationConfiguration · StartupInitializer
```

## Modelo de dominio

### Bounded contexts

| Contexto | Agregado / objetos | Responsabilidad |
|---|---|---|
| Security module | `SecurityModule`, `ComponentCeremony`, `MasterKeyDescriptor` | Ceremonia de la LMK con control dual, sellado y desellado |
| Key management | `ManagedKey`, `KeyBinding`, `KeyAlgorithm`, `KeyUsage`, `CheckValue` | Ciclo de vida de claves, importación y exportación |
| Payment crypto | `Pan`, `Pin`, `PinBlockFormat`, `MacAlgorithm`, `MacPadding`, `CipherMode` | Vocabulario de las operaciones criptográficas |
| Audit | `AuditEvent`, `AuditRecord`, `AuditChainVerifier` | Registro encadenado a prueba de manipulación |
| Identity | `User`, `Username`, `Role`, `PasswordPolicy` | Usuarios, roles y autenticación |

### Ciclo de vida de una clave

```mermaid
stateDiagram-v2
    [*] --> ACTIVE: generada o importada
    ACTIVE --> SUSPENDED: suspender
    SUSPENDED --> ACTIVE: reactivar
    ACTIVE --> DESTROYED: destruir (se borra el material)
    SUSPENDED --> DESTROYED: destruir
    DESTROYED --> [*]
```

Reglas que impone el dominio:

- **Uso compatible con el algoritmo:** por ejemplo, `PIN_ENCRYPTION` solo admite TDES o AES, y `DIGITAL_SIGNATURE` solo ML-DSA.
- **Una clave, un uso:** una clave solo puede usarse con su `KeyUsage`, y únicamente si está `ACTIVE`.
- **Claves privadas dentro del módulo:** las asimétricas (ML-KEM, ML-DSA) no se exportan nunca y solo pueden generarse dentro del HSM.
- **Fuerza de la clave protectora:** una clave solo puede proteger a otra de fuerza igual o menor. Fuerzas en bits:

| Algoritmo | TDES_2KEY | TDES_3KEY | AES_128 | AES_192 | AES_256 | HMAC_SHA256 | ML_KEM_768 | ML_KEM_1024 |
|---|---|---|---|---|---|---|---|---|
| Fuerza | 80 | 112 | 128 | 192 | 256 | 256 | 192 | 256 |

## Modelo de seguridad

### Jerarquía de claves

```mermaid
flowchart TD
    C1[Componente custodio 1] --> X((XOR))
    C2[Componente custodio 2] --> X
    CN[Componente custodio N] --> X
    X --> LMK[LMK AES-256<br/>solo en memoria]
    LMK -->|AES-256-GCM<br/>AAD = id, algoritmo, uso| K[Claves de trabajo<br/>en la base de datos]
    K --> KEK[KEK / ML-KEM]
    K --> PEK[PEK]
    K --> MAK[MAC]
    K --> DEK[DEK]
    K --> SIG[ML-DSA]
```

- **LMK AES-256:** XOR de N componentes aportados por custodios distintos. Un mismo custodio no puede aportar dos componentes (control dual). Nunca se persiste: solo su KCV, calculado con AES-CMAC.
- **Claves en reposo:** cifradas con AES-256-GCM bajo la LMK, con un IV aleatorio por clave. El AAD es `icesoft-hsm|id|algoritmo|uso`, así que un registro manipulado, o copiado a otra identidad o a otro uso, deja de descifrarse (mismo propósito que un key block TR-31).
- **Higiene de memoria:** las claves en claro se borran tras cada operación (`ClearKey` es `AutoCloseable`).
- **Auditoría:** cada evento incluye el hash SHA3-256 del anterior, y un registro de cabecera bloqueado de forma pesimista serializa las escrituras. `GET /api/v1/audit-events/verification` detecta eventos alterados, insertados o borrados. Se registran ceremonias, sellado, ciclo de vida de claves, exportaciones, logins (válidos y fallidos) y gestión de usuarios, cada uno con resultado `SUCCESS` o `FAILURE`.
- **Autenticación propia, sin Keycloak:** el servicio emite JWT firmados con HS256 (30 minutos por defecto) con los roles en el claim `roles`. Las contraseñas se guardan con BCrypt y deben tener al menos 12 caracteres con letras y dígitos. Un login con usuario inexistente tarda lo mismo que uno con usuario real.
- **Cabeceras HTTP:** CSP restrictiva, `X-Frame-Options: DENY` y `nosniff` tanto en nginx como en Spring Security.

### Roles

| Rol | Puede |
|---|---|
| `ADMINISTRATOR` | Gestionar usuarios, iniciar o cancelar la ceremonia, sellar |
| `KEY_CUSTODIAN` | Aportar componentes de la LMK, importar claves por componentes |
| `KEY_MANAGER` | Generar, importar, exportar, suspender, reactivar y destruir claves |
| `CRYPTO_OPERATOR` | Cifrado, MAC, PIN y firmas |
| `AUDITOR` | Consultar y verificar la auditoría |

Un administrador no puede desactivarse a sí mismo ni quitarse su propio rol de administrador.

## Capacidades criptográficas

| Área | Algoritmos |
|---|---|
| Claves simétricas | TDES 2 y 3 claves (paridad impar), AES-128/192/256, HMAC-SHA256 |
| Postcuántico | ML-KEM-768/1024 (FIPS 203) y ML-DSA-65/87 (FIPS 204), nativos del JDK 25 |
| Cifrado de datos | AES-GCM (IV aleatorio, AAD opcional); AES y TDES en CBC (IV cero por defecto) y ECB, sin padding |
| MAC | ISO 9797-1 alg. 3 (retail / ANSI X9.19) con padding método 1 o 2, AES-CMAC (RFC 4493), HMAC-SHA256 |
| Verificación de MAC | Comparación en tiempo constante; admite MAC truncados de al menos 4 bytes |
| PIN | ISO 9564 formatos 0, 1 y 3 (TDES) y formato 4 (AES); traducción entre claves y formatos |
| KCV | TDES: cifrado de un bloque a cero. AES: CMAC de ceros. HMAC: HMAC de ceros. 3 bytes en todos los casos |
| Huella de clave postcuántica | 8 primeros bytes del SHA-256 de la clave pública |
| Importación | Por componentes (XOR), envuelta con KEK (TDES-ECB o AES-KWP RFC 5649), vía ML-KEM |
| Exportación | Envuelta con KEK o a una clave pública ML-KEM externa |
| Firmas | ML-DSA |

### Transporte postcuántico de claves entre dos HSM

```mermaid
sequenceDiagram
    participant R as HSM receptor
    participant E as HSM emisor
    R->>R: genera ML_KEM_1024 (KEY_ENCAPSULATION)
    R-->>E: clave pública X.509 (hex)
    E->>E: ML-KEM encapsulate → secreto compartido
    E->>E: HKDF-SHA256(secreto, info = algoritmo) → clave AES-256
    E->>E: AES-KWP(clave transportada)
    E-->>R: encapsulation + wrappedKey + KCV
    R->>R: decapsulate → HKDF → unwrap → guarda bajo su LMK
    R->>R: compara el KCV esperado
```

El algoritmo transportado forma parte del `info` de HKDF, así que un bloque no puede importarse como otro tipo de clave.

## Referencia del API REST

Base: `/api/v1`. Todos los valores binarios viajan en **hexadecimal**. Los errores siguen RFC 9457 (`application/problem+json`):

| Código | Significado |
|---|---|
| 400 | Petición mal formada o validación de campos fallida |
| 401 | Sin token o credenciales inválidas |
| 403 | El rol del usuario no permite la operación |
| 404 | Recurso inexistente |
| 409 | Conflicto (alias duplicado, modificación concurrente) |
| 422 | Regla de negocio o criptográfica violada |
| 503 | HSM sellado o sin inicializar |

### Autenticación

| Método | Ruta | Rol | Descripción |
|---|---|---|---|
| POST | `/auth/token` | público | Devuelve `accessToken`, `expiresAt` y `roles` |

```bash
TOKEN=$(curl -s localhost:8080/api/v1/auth/token -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"..."}' | jq -r .accessToken)
```

### Módulo de seguridad

| Método | Ruta | Rol | Descripción |
|---|---|---|---|
| GET | `/security-module` | autenticado | Estado, KCV de la LMK y progreso de la ceremonia |
| POST | `/security-module/initialization` | ADMINISTRATOR | `{"componentsRequired": 2}` |
| POST | `/security-module/components` | KEY_CUSTODIAN | `{"component": "<64 hex>"}` |
| POST | `/security-module/components/random` | KEY_CUSTODIAN | Genera un componente aleatorio y su KCV |
| DELETE | `/security-module/ceremony` | ADMINISTRATOR | Cancela la ceremonia en curso |
| POST | `/security-module/seal` | ADMINISTRATOR | Sella el HSM (y, con varios nodos, todo el clúster) |

Endpoint interno entre nodos, solo con replicación activada y nunca expuesto por la consola ni por el Ingress:

| Método | Ruta | Autenticación | Descripción |
|---|---|---|---|
| POST | `/internal/v1/master-key/transfers` | Token proyectado de ServiceAccount, verificado con `TokenReview` y presentado desde la IP del pod al que está ligado | `{"credential","publicKey"}` → `{"encapsulation","wrappedKey","sealEpoch"}`; `403` si la credencial no es válida, `503` si el nodo está sellado |

### Claves

| Método | Ruta | Rol | Descripción |
|---|---|---|---|
| GET | `/keys` | ADMINISTRATOR, KEY_MANAGER, CRYPTO_OPERATOR, AUDITOR | Lista de claves (nunca incluye material secreto) |
| GET | `/keys/{id}` | ídem | Detalle de una clave |
| POST | `/keys` | KEY_MANAGER | Generar: `{"alias","algorithm","usage"}` |
| POST | `/keys/imports/components` | KEY_CUSTODIAN | `{"key":{...},"components":["hex",...],"expectedCheckValue"}` |
| POST | `/keys/imports/wrapped` | KEY_MANAGER | `{"key":{...},"keyEncryptionKeyId","wrappedKey","expectedCheckValue"}` |
| POST | `/keys/imports/kem` | KEY_MANAGER | `{"key":{...},"kemKeyId","encapsulation","wrappedKey","expectedCheckValue"}` |
| POST | `/keys/{id}/exports/wrapped` | KEY_MANAGER | `{"keyEncryptionKeyId"}` |
| POST | `/keys/{id}/exports/kem` | KEY_MANAGER | `{"recipientPublicKey"}` |
| POST | `/keys/{id}/suspension` | KEY_MANAGER | Suspende |
| POST | `/keys/{id}/reactivation` | KEY_MANAGER | Reactiva |
| DELETE | `/keys/{id}` | KEY_MANAGER | Destruye (irreversible) |

Valores admitidos:

- `algorithm`: `TDES_2KEY`, `TDES_3KEY`, `AES_128`, `AES_192`, `AES_256`, `HMAC_SHA256`, `ML_KEM_768`, `ML_KEM_1024`, `ML_DSA_65`, `ML_DSA_87`.
- `usage`: `KEY_ENCRYPTION`, `PIN_ENCRYPTION`, `MAC`, `DATA_ENCRYPTION`, `KEY_ENCAPSULATION`, `DIGITAL_SIGNATURE`.

### Operaciones criptográficas (rol `CRYPTO_OPERATOR`)

| Método | Ruta | Cuerpo |
|---|---|---|
| POST | `/crypto/encrypt` | `{"keyId","mode":"GCM\|CBC\|ECB","data","iv?","aad?"}` → `{"data","iv"}` |
| POST | `/crypto/decrypt` | ídem |
| POST | `/crypto/mac` | `{"keyId","algorithm":"ISO9797_1_ALG3\|AES_CMAC\|HMAC_SHA256","padding?","data"}` |
| POST | `/crypto/mac/verification` | ídem + `"mac"` → `{"valid"}` |
| POST | `/crypto/pin-blocks` | `{"keyId","format":"ISO_0\|ISO_1\|ISO_3\|ISO_4","pin","pan?"}` |
| POST | `/crypto/pin-blocks/translation` | `{"sourceKeyId","sourceFormat","destinationKeyId","destinationFormat","pinBlock","pan?"}` |
| POST | `/crypto/signatures` | `{"keyId","data"}` → `{"signature"}` |
| POST | `/crypto/signatures/verification` | `{"keyId","data","signature"}` → `{"valid"}` |

Ejemplo: traducir un PIN block de ISO-0 (TDES) a ISO-4 (AES).

```bash
curl -s localhost:8080/api/v1/crypto/pin-blocks/translation \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"sourceKeyId":"…","sourceFormat":"ISO_0","destinationKeyId":"…",
       "destinationFormat":"ISO_4","pinBlock":"…","pan":"4111111111111111"}'
```

### Auditoría y usuarios

| Método | Ruta | Rol | Descripción |
|---|---|---|---|
| GET | `/audit-events?page=0&size=50` | AUDITOR | Eventos, del más reciente al más antiguo |
| GET | `/audit-events/verification` | AUDITOR | `{"intact","eventsVerified","firstBrokenSequence"}` |
| GET | `/users` | ADMINISTRATOR | Lista de usuarios |
| POST | `/users` | ADMINISTRATOR | `{"username","password","roles":[...]}` |
| PUT | `/users/{id}` | ADMINISTRATOR | `{"roles":[...],"enabled":true}` |
| POST | `/users/me/password` | autenticado | `{"currentPassword","newPassword"}` |

## Consola web

Angular 22 con componentes standalone, signals, detección de cambios sin zone.js y Angular Material 3. Las páginas se cargan bajo demanda y el menú se filtra según los roles del usuario.

| Página | Roles | Función |
|---|---|---|
| Módulo de seguridad | todos | Estado, ceremonia, desellado, sellado |
| Claves | ADMINISTRATOR, KEY_MANAGER, CRYPTO_OPERATOR, AUDITOR | Listado, generación, importación, exportación, ciclo de vida |
| Operaciones | CRYPTO_OPERATOR | Cifrado, MAC, PIN y firmas ML-DSA |
| Auditoría | AUDITOR | Eventos y verificación de la cadena |
| Usuarios | ADMINISTRATOR | Altas, roles, activación |
| Mi cuenta | todos | Cambio de contraseña |

Por qué Angular: tipado estricto, inyección de dependencias y formularios reactivos encajan con un equipo Java y con formularios de ceremonias y operaciones con mucha validación. El token vive en `sessionStorage` y se descarta al cerrar la pestaña o al recibir un `401`. Iconos y tipografía se sirven desde el propio contenedor, sin CDN externos, para cumplir la CSP.

## Configuración

Variables de entorno del servicio:

| Variable | Por defecto | Descripción |
|---|---|---|
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/hsm` | URL JDBC |
| `DATABASE_USERNAME` / `DATABASE_PASSWORD` | `hsm` / — | Credenciales de la base de datos |
| `HSM_JWT_SECRET` | **obligatoria** | Secreto HS256, mínimo 32 bytes |
| `HSM_TOKEN_TTL` | `PT30M` | Duración del token (ISO-8601) |
| `HSM_ADMIN_USERNAME` | `admin` | Administrador inicial |
| `HSM_ADMIN_PASSWORD` | — | Si está vacía, no se crea el administrador |
| `HSM_ADMIN_ROLES` | `ADMINISTRATOR` | Roles adicionales del administrador inicial, separados por comas |
| `HSM_AUTO_UNSEAL_COMPONENTS` | vacío | Solo desarrollo: componentes de la LMK separados por comas |
| `HSM_CLUSTER_SYNC_INTERVAL` | `PT1S` | Cada cuánto consulta el nodo los cambios de claves y sellado de los demás nodos |
| `SERVER_PORT` | `8080` | Puerto HTTP |
| `SPRING_PROFILES_ACTIVE` | vacío | Papel del nodo: vacío (todo en uno), `control` o `crypto` |
| `HSM_REPLICATION_ENABLED` | `false` | Activa la replicación de la LMK entre nodos y el endpoint interno |
| `HSM_REPLICATION_PEERS` | — | Nombre DNS del Service headless con los nodos HSM |
| `HSM_REPLICATION_ALLOWED_SERVICE_ACCOUNTS` | — | Cuentas autorizadas a recibir la LMK, separadas por comas (`system:serviceaccount:<ns>:<nombre>`) |
| `HSM_CLUSTER_REPLICATION_INTERVAL` | `PT5S` | Cada cuánto pide la LMK un nodo sellado |
| `HSM_CLUSTER_REPLICATION_AUDIENCE` | `icesoft-hsm` | Audiencia exigida al token proyectado |
| `HSM_CLUSTER_REPLICATION_PEERPORT` | `8080` | Puerto de los demás nodos |

La consola web acepta `HSM_API_UPSTREAM` y `HSM_CRYPTO_UPSTREAM` (por defecto, `hsm-service:8080`).

Variables solo de Compose: `POSTGRES_PASSWORD`, `HSM_API_PORT` (8080) y `HSM_WEB_PORT` (4200). En `.env.example` el administrador recibe todos los roles para facilitar las pruebas; en producción conviene repartirlos entre personas distintas.

## Base de datos

El esquema se gestiona con Liquibase (`hsm-infrastructure/src/main/resources/db/changelog`) usando tipos genéricos. Hibernate solo valida el esquema (`ddl-auto: validate`).

| Tabla | Contenido |
|---|---|
| `managed_key` | Metadatos, KCV, clave pública y material protegido bajo la LMK |
| `master_key_descriptor` | KCV de la LMK y número de componentes (fila única) |
| `app_user`, `app_user_role` | Usuarios y roles |
| `audit_event` | Eventos de auditoría encadenados |
| `audit_chain_head` | Último eslabón de la cadena (fila única, bloqueada al escribir) |
| `cluster_epoch` | Contadores de cambios de claves y de sellado para sincronizar nodos (fila única) |

Los binarios usan la propiedad `binary.type`, definida para PostgreSQL, Oracle, SQL Server, MySQL/MariaDB, H2 y DB2. Para cambiar de motor basta con añadir su driver en `hsm-bootstrap/pom.xml` y cambiar `DATABASE_URL`.

## Desarrollo y tests

### Ejecución local

```bash
docker compose up -d postgres
mvn install -DskipTests
DATABASE_PASSWORD=... HSM_JWT_SECRET=... HSM_ADMIN_PASSWORD=... \
  java -jar hsm-bootstrap/target/icesoft-hsm.jar
cd hsm-web && npm install && npx ng serve     # http://localhost:4200, con proxy al puerto 8080
```

### Tests

```bash
mvn verify
```

| Módulo | Qué cubre |
|---|---|
| `hsm-domain` | Ceremonia y control dual, ciclo de vida de claves, regla de fuerza, detección de manipulación en la auditoría |
| `hsm-crypto-jca` | Vectores RFC 4493 (CMAC) e ISO 9797-1 (MAC retail), vectores ANSI X9.19, PIN blocks 0/1/3/4, GCM, ML-KEM, ML-DSA, protección bajo LMK |
| `hsm-crypto-jca` (`HsmLibraryTest`) | El núcleo como librería: traducción ISO-0 ↔ ISO-4 y transporte ML-KEM entre dos HSM |
| `hsm-bootstrap` (`HsmApplicationIT`) | API completo contra PostgreSQL real con Testcontainers: login, ceremonia, roles, PIN, firmas, auditoría |
| `hsm-crypto-jca` (`ClusterSynchronizationTest`) | Varios nodos: propagación de cambios de claves y del sellado, LMK compartida |
| `hsm-bootstrap` (`ControlNodeIT`, `CryptoNodeIT`) | Endpoints que expone cada perfil de nodo |
| `hsm-web` (`npm test`) | Conversión hexadecimal UTF-8, restauración y caducidad de la sesión, token en las peticiones, cierre de sesión ante `401` y filtrado de rutas por rol |
| `hsm-crypto-jca` (`MasterKeyReplicationTest`) | Replicación de la LMK: entrega a nodos autenticados, rechazo auditado, sellado del clúster |
| `hsm-infrastructure` (`KubernetesTokenReviewTest`) | `TokenReview` contra un API de Kubernetes simulado: cuentas, audiencias, tokens reutilizados desde otra IP, pods recreados o borrados y tokens no ligados a un pod |
| `hsm-bootstrap` (`MasterKeyReplicationIT`) | Dos instancias reales (control y crypto): el nodo crypto obtiene la LMK por HTTP y sigue el sellado |

### Prueba de carga

```bash
k6 run -e CONTROL_URL=http://localhost:8080 -e USERNAME=admin -e PASSWORD=… -e RATE=1000 load/crypto-mac.js
```

El usuario necesita los roles `KEY_MANAGER` (para crear la clave de prueba, salvo que pases `KEY_ID`) y `CRYPTO_OPERATOR`. Con `CRYPTO_URL` se envían las operaciones a los nodos `crypto`. Resultados de referencia en la ADR 0001.

El test de integración necesita Docker. Con Rancher Desktop en macOS exporta antes:

```bash
export DOCKER_HOST=unix://$HOME/.rd/docker.sock
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
export TESTCONTAINERS_HOST_OVERRIDE=127.0.0.1
```

Convención del código: sin comentarios. La intención se expresa con nombres, estructura y tests, y el porqué de cada cambio va en los mensajes de commit.

## Uso como librería

`hsm-domain`, `hsm-application` y `hsm-crypto-jca` no dependen de Spring. Para integrarlos hay que implementar:

- `ManagedKeyRepository`, `MasterKeyDescriptorRepository`, `AuditEventRepository` (y `UserRepository` si se usa la gestión de identidades).
- `UnitOfWork` para delimitar las transacciones.
- `ClusterSignals` para publicar y leer las épocas del clúster. Con un solo proceso basta con contadores en memoria.

```java
var protection = new JcaKeyMaterialProtection();
var cryptography = new JcaKeyCryptography();
var securityModule = new SecurityModuleService(descriptors, protection, cryptography, auditTrail, cluster, clock);
var vault = new KeyVault(keys, securityModule, protection, cryptography, cluster, clock);
var keyManagement = new KeyManagementService(vault, keys, cryptography, auditTrail, unitOfWork, clock);
var crypto = new CryptoOperationService(vault, new JcaCryptoOperations());
var synchronizer = new ClusterSynchronizer(cluster, vault, securityModule);
```

`hsm-crypto-jca/src/test/.../InMemoryHsm.java` es una implementación completa en memoria que sirve de ejemplo.

## Limitaciones conocidas y siguientes pasos

- **Tráfico dentro del clúster:** viaja por HTTP. Un token de replicación interceptado no sirve desde otro pod (se comprueba la IP del pod), pero los JWT y los PIN y PAN de los clientes sí deben ir cifrados. La recomendación es el cifrado WireGuard de la CNI; ver la [ADR 0001](docs/adr/0001-lmk-unica-y-plano-de-datos-escalable.md).
- **Arranque en frío:** si se paran todos los nodos, los custodios deben desellar el nodo de control.
- **Importación por componentes:** recibe todos los componentes en una única petición; el control dual entre usuarios solo se aplica a la LMK.
- **Login:** sin limitación de intentos ni revocación de JWT. El secreto HS256 se comparte entre emisión y validación.
- **Operaciones no auditadas:** las operaciones criptográficas (cifrado, MAC, PIN, firma) no se auditan una a una; candidatas a métricas.
- **PIN en memoria:** el PIN en claro pasa por objetos `String` inmutables, que no se pueden borrar. Un HSM físico lo resuelve en hardware.
- **Pendiente:** key blocks TR-31 / ANSI X9.143, DUKPT (X9.24-3), verificación de PIN (IBM 3624, Visa PVV), CVV/CVC, y firmas híbridas clásico + PQC.

## Contribuir y seguridad

- Cómo compilar, probar y proponer cambios: [CONTRIBUTING.md](CONTRIBUTING.md).
- Las vulnerabilidades se comunican en privado, nunca en issues públicos: [SECURITY.md](SECURITY.md).
- Decisiones de arquitectura: [`docs/adr`](docs/adr).

## Licencia

iCesofT HSM se distribuye bajo la [GNU Affero General Public License v3.0 o posterior](LICENSE) (`AGPL-3.0-or-later`).

En la práctica:

- Puedes usarlo, estudiarlo, modificarlo y redistribuirlo, también con fines comerciales.
- Si distribuyes el software, modificado o no, debes hacerlo bajo la misma licencia y con su código fuente.
- Si ofreces una versión **modificada** como servicio en red (por ejemplo, un HSM accesible por su API), debes ofrecer su código fuente a los usuarios de ese servicio.
- Esto también se aplica a los módulos usados como librería (`hsm-domain`, `hsm-application`, `hsm-crypto-jca`): una aplicación que los incorpore y se distribuya, o que se modifique y se ofrezca en red, queda sujeta a la AGPL.
